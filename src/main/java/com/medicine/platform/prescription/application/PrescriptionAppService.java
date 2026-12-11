package com.medicine.platform.prescription.application;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medicine.platform.catalog.domain.Drug;
import com.medicine.platform.catalog.domain.DrugRepository;
import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.audit.OperationResult;
import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.prescription.domain.DoseCalculator;
import com.medicine.platform.prescription.domain.DrugSafety;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecord;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecordRepository;
import com.medicine.platform.prescription.domain.PrescriptionItem;
import com.medicine.platform.prescription.domain.PrescriptionRepository;
import com.medicine.platform.prescription.domain.PrescriptionRisk;
import com.medicine.platform.prescription.domain.PrescriptionRiskChecker;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * 处方应用服务：编排草稿创建、编辑与提交审核，状态迁移与版本由领域聚合维护。
 */
@Service
public class PrescriptionAppService {

    private static final DateTimeFormatter PRESCRIPTION_NO_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int MIN_ITEMS = 1;

    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionFlowRecordRepository flowRecordRepository;
    private final OrderRepository orderRepository;
    private final DrugRepository drugRepository;
    private final AuditPort auditPort;
    private final PrescriptionRiskService prescriptionRiskService;
    private final DrugSafetyPort drugSafetyPort;

    public PrescriptionAppService(PrescriptionRepository prescriptionRepository,
                                  PrescriptionFlowRecordRepository flowRecordRepository,
                                  OrderRepository orderRepository,
                                  DrugRepository drugRepository,
                                  AuditPort auditPort,
                                  PrescriptionRiskService prescriptionRiskService,
                                  DrugSafetyPort drugSafetyPort) {
        this.prescriptionRepository = prescriptionRepository;
        this.flowRecordRepository = flowRecordRepository;
        this.orderRepository = orderRepository;
        this.drugRepository = drugRepository;
        this.auditPort = auditPort;
        this.prescriptionRiskService = prescriptionRiskService;
        this.drugSafetyPort = drugSafetyPort;
    }

    /**
     * 创建处方草稿：订单必须属于当前医生且处于问诊中，明细 1～5 条且药品均启用。
     */
    @Transactional
    public Prescription createDraft(CurrentUser currentUser, Long orderId, String diagnosis,
                                    List<PrescriptionItemCommand> items) {
        Long doctorId = requireDoctor(currentUser);
        ConsultationOrder order = orderRepository.findByIdAndDoctorId(orderId, doctorId)
                .orElseThrow(BizException::accessDenied);
        if (order.getStatus() != OrderStatus.IN_CONSULTATION) {
            throw new BizException(ErrorCode.CONFLICT);
        }
        List<PrescriptionItem> prescriptionItems = buildItems(items);
        LocalDateTime now = LocalDateTime.now();
        Prescription prescription = Prescription.createDraft(generatePrescriptionNo(now), orderId,
                doctorId, order.getPatientId(), diagnosis, prescriptionItems, now);
        prescription.attachDisplayNames(order.getPatientName(), currentUser.name());
        prescriptionRepository.insert(prescription);
        return prescription;
    }

    /**
     * 编辑草稿：仅本人且 DRAFT/REJECTED 状态可改，版本不符或并发更新失败返回 40902。
     */
    @Transactional
    public Prescription updateDraft(CurrentUser currentUser, Long id, String diagnosis,
                                    List<PrescriptionItemCommand> items, int version) {
        Long doctorId = requireDoctor(currentUser);
        Prescription prescription = prescriptionRepository.findAggregateByIdAndDoctorId(id, doctorId)
                .orElseThrow(BizException::accessDenied);
        requireEditable(prescription);
        PrescriptionStatus oldStatus = prescription.getStatus();
        List<PrescriptionItem> newItems = buildItems(items);
        prescription.updateDraft(doctorId, diagnosis, newItems, version, LocalDateTime.now());
        if (!prescriptionRepository.updateWithVersion(prescription, oldStatus, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        return prescription;
    }

    /**
     * 提交审核：DRAFT/REJECTED 迁移到 PENDING_REVIEW，提交前按当前启用药品集合再校验一次。
     */
    @Transactional
    public Prescription submit(CurrentUser currentUser, Long id, int version) {
        Long doctorId = requireDoctor(currentUser);
        Prescription prescription = prescriptionRepository.findAggregateByIdAndDoctorId(id, doctorId)
                .orElseThrow(BizException::accessDenied);
        requireEditable(prescription);
        Set<Long> enabledDrugIds = resolveEnabledDrugIds(prescription);
        PrescriptionStatus expectedStatus = prescription.getStatus();
        PrescriptionFlowRecord record = prescription.submit(doctorId, enabledDrugIds, version,
                LocalDateTime.now());
        if (!prescriptionRepository.updateWithVersion(prescription, expectedStatus, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        flowRecordRepository.append(record);
        recordPrescriptionAudit("PRESCRIPTION_SUBMIT", currentUser, id, expectedStatus,
                prescription.getStatus());
        return prescription;
    }

    /**
     * 撤回已提交处方（T2）：PENDING_REVIEW 迁移回 DRAFT，药师处理前开方医生可撤回。
     */
    @Transactional
    public Prescription withdraw(CurrentUser currentUser, Long id, int version) {
        Long doctorId = requireDoctor(currentUser);
        Prescription prescription = prescriptionRepository.findAggregateByIdAndDoctorId(id, doctorId)
                .orElseThrow(BizException::accessDenied);
        PrescriptionStatus expectedStatus = prescription.getStatus();
        PrescriptionFlowRecord record = prescription.withdraw(doctorId, version, LocalDateTime.now());
        if (!prescriptionRepository.updateWithVersion(prescription, expectedStatus, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        flowRecordRepository.append(record);
        recordPrescriptionAudit("PRESCRIPTION_WITHDRAW", currentUser, id, expectedStatus,
                prescription.getStatus());
        return prescription;
    }

    /**
     * 作废处方：DRAFT 走 T7 作废草稿，REJECTED 走 T6 废弃处方；其它状态返回 409。
     */
    @Transactional
    public Prescription cancel(CurrentUser currentUser, Long id, int version, String reason) {
        Long doctorId = requireDoctor(currentUser);
        Prescription prescription = prescriptionRepository.findAggregateByIdAndDoctorId(id, doctorId)
                .orElseThrow(BizException::accessDenied);
        PrescriptionStatus expectedStatus = prescription.getStatus();
        PrescriptionFlowRecord record = switch (expectedStatus) {
            case DRAFT -> prescription.discard(doctorId, reason, version, LocalDateTime.now());
            case REJECTED -> prescription.abandon(doctorId, reason, version, LocalDateTime.now());
            default -> throw new BizException(ErrorCode.CONFLICT.getCode(),
                    "处方当前状态「" + expectedStatus.getLabel() + "」不能作废");
        };
        if (!prescriptionRepository.updateWithVersion(prescription, expectedStatus, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        flowRecordRepository.append(record);
        recordPrescriptionAudit("PRESCRIPTION_CANCEL", currentUser, id, expectedStatus,
                prescription.getStatus());
        return prescription;
    }

    /**
     * 药师审核通过：PENDING_REVIEW 迁移到 PENDING_DISPENSING，有效期 = 审核时间 + 3 天。
     *
     * <p>审核前先跑机器预审：命中 RED 项时必须填写放行理由（≥5 字），
     * 规则码与理由一起写进审计，做到「提示可查、放行留痕」。</p>
     */
    @Transactional
    public Prescription approve(CurrentUser currentUser, Long id, int version, String comment) {
        Long pharmacistId = requirePharmacist(currentUser);
        Prescription prescription = prescriptionRepository.findAggregateById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
        // 先判状态再跑风险规则：草稿/已通过的处方被误调审核时，应提示状态不允许，而不是提示补放行理由
        if (prescription.getStatus() != PrescriptionStatus.PENDING_REVIEW) {
            throw new BizException(ErrorCode.CONFLICT.getCode(),
                    "处方当前状态为「" + prescription.getStatus().getLabel() + "」，不能审核");
        }
        List<PrescriptionRisk> risks = prescriptionRiskService.analyze(prescription);
        boolean hasRedRisk = PrescriptionRiskChecker.hasRed(risks);
        if (hasRedRisk && (comment == null || comment.trim().length() < 5)) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(),
                    "机器预审命中高风险项，请在审核意见中说明放行依据（不少于 5 字）");
        }
        PrescriptionStatus expectedStatus = prescription.getStatus();
        PrescriptionFlowRecord record = prescription.approve(pharmacistId, version, LocalDateTime.now());
        if (!prescriptionRepository.updateWithVersion(prescription, expectedStatus, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        flowRecordRepository.append(record);
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("riskCount", risks.size());
        extra.put("riskCodes", risks.stream().map(PrescriptionRisk::code).toList());
        extra.put("comment", comment == null ? "" : comment.trim());
        recordPrescriptionAudit("PRESCRIPTION_APPROVE", currentUser, id, expectedStatus,
                prescription.getStatus(), extra);
        return prescription;
    }

    /**
     * 药师审核驳回：PENDING_REVIEW 迁移到 REJECTED，理由至少 10 字。
     */
    @Transactional
    public Prescription reject(CurrentUser currentUser, Long id, int version, String reason) {
        Long pharmacistId = requirePharmacist(currentUser);
        validateRejectReason(reason);
        Prescription prescription = prescriptionRepository.findAggregateById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
        PrescriptionStatus expectedStatus = prescription.getStatus();
        PrescriptionFlowRecord record = prescription.reject(pharmacistId, reason, version,
                LocalDateTime.now());
        if (!prescriptionRepository.updateWithVersion(prescription, expectedStatus, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        flowRecordRepository.append(record);
        recordPrescriptionAudit("PRESCRIPTION_REJECT", currentUser, id, expectedStatus,
                prescription.getStatus());
        return prescription;
    }

    /**
     * 药师核销：PENDING_DISPENSING 迁移到 DISPENSED，未过期校验由领域方法负责。
     *
     * <p>幂等：处方已经是 DISPENSED 时直接返回首次结果，不重复写库也不报错
     * （见核心不变量「核销只能成功一次，重复请求返回同一结果」）。
     * 核销凭证号写入审计日志的 detail，便于对账。</p>
     */
    @Transactional
    public Prescription dispense(CurrentUser currentUser, Long id, int version, String voucherNo) {
        Long pharmacistId = requirePharmacist(currentUser);
        Prescription prescription = prescriptionRepository.findAggregateById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
        if (prescription.getStatus() == PrescriptionStatus.DISPENSED) {
            return prescription;
        }
        PrescriptionStatus expectedStatus = prescription.getStatus();
        PrescriptionFlowRecord record = prescription.dispense(pharmacistId, version,
                LocalDateTime.now());
        if (!prescriptionRepository.updateWithVersion(prescription, expectedStatus, version)) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        flowRecordRepository.append(record);
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("voucherNo", voucherNo == null ? "" : voucherNo.trim());
        extra.put("pharmacistId", pharmacistId);
        recordPrescriptionAudit("PRESCRIPTION_DISPENSE", currentUser, id, expectedStatus,
                prescription.getStatus(), extra);
        return prescription;
    }

    private Long requireDoctor(CurrentUser currentUser) {
        if (currentUser.role() != Role.DOCTOR) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅医生可开具处方");
        }
        return currentUser.userId();
    }

    private void requireEditable(Prescription prescription) {
        if (prescription.getStatus() != PrescriptionStatus.DRAFT
                && prescription.getStatus() != PrescriptionStatus.REJECTED) {
            throw new BizException(ErrorCode.CONFLICT);
        }
    }

    private Long requirePharmacist(CurrentUser currentUser) {
        if (currentUser.role() != Role.PHARMACIST) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅药师可审核处方");
        }
        return currentUser.userId();
    }

    private void validateRejectReason(String reason) {
        int length = reason == null ? 0 : reason.trim().length();
        if (length < Prescription.REJECT_REASON_MIN_LENGTH
                || length > Prescription.REJECT_REASON_MAX_LENGTH) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "驳回理由需为 "
                    + Prescription.REJECT_REASON_MIN_LENGTH + "～"
                    + Prescription.REJECT_REASON_MAX_LENGTH + " 字");
        }
    }

    private void recordPrescriptionAudit(String action, CurrentUser currentUser, Long prescriptionId,
                                         PrescriptionStatus from, PrescriptionStatus to) {
        recordPrescriptionAudit(action, currentUser, prescriptionId, from, to, Map.of());
    }

    private void recordPrescriptionAudit(String action, CurrentUser currentUser, Long prescriptionId,
                                         PrescriptionStatus from, PrescriptionStatus to,
                                         Map<String, Object> extra) {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("from", from.name());
        detail.put("to", to.name());
        detail.putAll(extra);
        auditPort.record(new OperationLog(null, null, currentUser.userId(), currentUser.role().name(),
                action, "PRESCRIPTION", prescriptionId, OperationResult.SUCCESS, null, null, detail,
                LocalDateTime.now()));
    }

    private List<PrescriptionItem> buildItems(List<PrescriptionItemCommand> commands) {
        if (commands == null || commands.size() < MIN_ITEMS || commands.size() > Prescription.MAX_ITEMS) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(),
                    "处方明细需为 " + MIN_ITEMS + "～" + Prescription.MAX_ITEMS + " 条");
        }
        List<PrescriptionItem> items = new ArrayList<>();
        int sortNo = 1;
        for (PrescriptionItemCommand command : commands) {
            Drug drug = drugRepository.findById(command.drugId())
                    .orElseThrow(() -> new BizException(ErrorCode.BAD_REQUEST.getCode(), "药品不存在"));
            if (!drug.isEnabled()) {
                throw new BizException(ErrorCode.BAD_REQUEST.getCode(),
                        "药品「" + drug.getName() + "」已停用，不能开入新处方");
            }
            int quantity = resolveQuantity(command, drug);
            items.add(PrescriptionItem.create(drug.getId(), drug.getName(), drug.getSpecification(),
                    drug.getUnitPrice(), quantity, command.dosage(), command.days(), sortNo,
                    command.singleDose(), command.doseUnit(), command.frequencyPerDay()));
            sortNo++;
        }
        return items;
    }

    /**
     * 计算明细总量（最小单位数）。
     *
     * <p>结构化剂量齐全时以服务端换算为准：把单次剂量按药品含量折算成最小单位数，
     * 再乘每日次数与天数。这样前端把「单位」从克切到毫克时，金额不会因为数量放大
     * 1000 倍而算错；等价剂量（0.5 g / 500 mg / 2 粒）也会得到相同的总量。
     * 结构化剂量不完整时沿用调用方传入的数量，兼容历史数据与手工调量。</p>
     */
    private int resolveQuantity(PrescriptionItemCommand command, Drug drug) {
        if (command.singleDose() == null || command.frequencyPerDay() == null
                || command.doseUnit() == null || command.doseUnit().isBlank()) {
            return command.quantity();
        }
        DrugSafety safety = drugSafetyPort.find(drug.getId()).orElse(null);
        var unitsPerDose = DoseCalculator.unitsPerDose(command.singleDose(), command.doseUnit(),
                safety == null ? null : safety.strength(),
                safety == null ? null : safety.doseUnit());
        if (unitsPerDose == null) {
            return command.quantity();
        }
        int computed = DoseCalculator.quantity(unitsPerDose, command.frequencyPerDay(),
                command.days());
        if (computed == 0) {
            return command.quantity();
        }
        if (computed > PrescriptionItem.MAX_QUANTITY) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(),
                    "按当前剂量折算后总量超过 " + PrescriptionItem.MAX_QUANTITY
                            + " 个最小单位，请减少天数或核对剂量单位");
        }
        return computed;
    }

    private Set<Long> resolveEnabledDrugIds(Prescription prescription) {
        List<Long> drugIds = prescription.getItems().stream()
                .map(PrescriptionItem::getDrugId)
                .toList();
        return drugRepository.findEnabledByIds(drugIds).stream()
                .map(Drug::getId)
                .collect(Collectors.toSet());
    }

    private String generatePrescriptionNo(LocalDateTime now) {
        String timestamp = now.format(PRESCRIPTION_NO_TIME);
        int suffix = ThreadLocalRandom.current().nextInt(10000);
        return "RX" + timestamp + String.format("%04d", suffix);
    }
}
