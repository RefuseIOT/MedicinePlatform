package com.medicine.platform.prescription.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.domain.DomainAssert;
import com.medicine.platform.common.exception.BizException;

import lombok.Getter;

/**
 * 处方聚合根。
 *
 * <p>聚合内包含 1～5 条 {@link PrescriptionItem}；状态迁移只允许经过
 * {@link PrescriptionStateMachine} 的白名单。每个迁移方法都返回一条
 * {@link PrescriptionFlowRecord}，由 application 层在同一事务内追加，保证
 * “状态变了就一定有流转记录”。</p>
 *
 * <p>版本协议：调用迁移方法前，application 层从聚合读取 {@code version} 作为
 * {@code expectedVersion}；方法校验通过后把聚合的 version 加 1；仓储执行
 * {@code UPDATE ... WHERE id=? AND status=? AND version=?}，影响行数为 0 时
 * 由 application 层转换为 40902。</p>
 */
@Getter
public class Prescription {

    public static final int MAX_ITEMS = 5;
    public static final int MIN_SUBMIT_ITEMS = 1;
    public static final int REJECT_REASON_MIN_LENGTH = 10;
    public static final int REJECT_REASON_MAX_LENGTH = 500;
    public static final int CANCEL_REASON_MAX_LENGTH = 255;
    public static final int DIAGNOSIS_MAX_LENGTH = 500;
    public static final int VALID_DAYS = 3;

    private Long id;
    private String prescriptionNo;
    private Long orderId;
    private Long doctorId;
    private Long patientId;
    /** 仅供读模型展示，由 Mapper 子查询回填，不参与状态迁移。 */
    private String patientName;
    private String patientPhoneSuffix;

    public void attachPatientPhoneSuffix(String suffix) {
        this.patientPhoneSuffix = suffix;
    }

    private String doctorName;
    private String diagnosis;
    private PrescriptionStatus status;
    private String rejectReason;
    private String cancelReason;
    private LocalDateTime submittedAt;
    private LocalDateTime validUntil;
    private LocalDateTime dispensedAt;
    private int version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private final List<PrescriptionItem> items = new ArrayList<>();

    private Prescription() {
    }

    /**
     * 创建处方草稿（待提交）。草稿允许 0 条明细、诊断可为空，便于医生分步编辑；
     * 真正提交审核时再执行 T1 的完整性校验。
     *
     * <p><b>应用层不变式：</b>{@code doctorId}/{@code patientId} 必须与 {@code orderId}
     * 对应订单的医生/患者一致。领域层只持有 ID，无法跨聚合校验，须由 application
     * 在创建前查询订单并拒绝不一致的请求。</p>
     */
    public static Prescription createDraft(String prescriptionNo, Long orderId, Long doctorId,
                                           Long patientId, String diagnosis,
                                           List<PrescriptionItem> items, LocalDateTime now) {
        DomainAssert.positive(orderId, "订单");
        DomainAssert.positive(doctorId, "医生");
        DomainAssert.positive(patientId, "患者");
        Objects.requireNonNull(now, "now");
        if (doctorId.equals(patientId)) {
            throw DomainAssert.invalid("开方医生与患者不能为同一人");
        }

        Prescription prescription = new Prescription();
        prescription.prescriptionNo = DomainAssert.text(prescriptionNo, "处方号", 1, 32);
        prescription.orderId = orderId;
        prescription.doctorId = doctorId;
        prescription.patientId = patientId;
        prescription.diagnosis = normalizeDiagnosis(diagnosis);
        prescription.status = PrescriptionStatus.DRAFT;
        prescription.version = 0;
        prescription.createdAt = now;
        prescription.updatedAt = now;
        prescription.replaceItems(items, false);
        return prescription;
    }

    /**
     * 为读模型补患者/医生展示名，不参与业务规则、不落库。
     */
    public void attachDisplayNames(String patientName, String doctorName) {
        this.patientName = patientName;
        this.doctorName = doctorName;
    }

    /**
     * 从数据库重建聚合。仅供 infrastructure 仓储使用。
     */
    public static Prescription reconstitute(Long id, String prescriptionNo, Long orderId, Long doctorId,
                                            Long patientId, String diagnosis, PrescriptionStatus status,
                                            String rejectReason, String cancelReason,
                                            LocalDateTime submittedAt, LocalDateTime validUntil,
                                            LocalDateTime dispensedAt, int version,
                                            LocalDateTime createdAt, LocalDateTime updatedAt,
                                            List<PrescriptionItem> items) {
        Prescription prescription = new Prescription();
        prescription.id = id;
        prescription.prescriptionNo = prescriptionNo;
        prescription.orderId = orderId;
        prescription.doctorId = doctorId;
        prescription.patientId = patientId;
        prescription.diagnosis = diagnosis;
        prescription.status = Objects.requireNonNull(status, "status");
        prescription.rejectReason = rejectReason;
        prescription.cancelReason = cancelReason;
        prescription.submittedAt = submittedAt;
        prescription.validUntil = validUntil;
        prescription.dispensedAt = dispensedAt;
        prescription.version = version;
        prescription.createdAt = createdAt;
        prescription.updatedAt = updatedAt;
        prescription.items.addAll(items == null ? List.of() : items);
        return prescription;
    }

    /**
     * 编辑草稿/驳回后的处方：只允许待提交、已驳回状态。
     */
    public void updateDraft(Long doctorId, String diagnosis, List<PrescriptionItem> newItems,
                            int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertOwnerDoctor(doctorId);
        requireStatus(PrescriptionStatus.DRAFT, PrescriptionStatus.REJECTED);
        assertVersion(expectedVersion);
        if (newItems == null) {
            throw DomainAssert.invalid("处方明细不能为空；如需清空请传空列表");
        }
        // 先完成全部校验再写入，避免「诊断已改、明细校验失败」的半更新。
        String normalizedDiagnosis = normalizeDiagnosis(diagnosis);
        validateItems(newItems, false);

        this.diagnosis = normalizedDiagnosis;
        this.items.clear();
        this.items.addAll(newItems);
        touch(now);
    }

    /**
     * 提交审核：DRAFT --T1--> PENDING_REVIEW，或 REJECTED --T5--> PENDING_REVIEW。
     *
     * @param enabledDrugIds catalog 端口批量查询出的“当前启用”药品 ID 集合；
     *                       聚合逐条核对明细，避免只信任调用方传入的布尔值
     */
    public PrescriptionFlowRecord submit(Long doctorId, Set<Long> enabledDrugIds, int expectedVersion,
                                         LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertOwnerDoctor(doctorId);
        requireStatus(PrescriptionStatus.DRAFT, PrescriptionStatus.REJECTED);
        assertVersion(expectedVersion);
        validateForSubmit(enabledDrugIds);

        PrescriptionStatus from = status;
        PrescriptionAction action = from == PrescriptionStatus.DRAFT
                ? PrescriptionAction.SUBMIT : PrescriptionAction.RESUBMIT;
        PrescriptionStatus to = PrescriptionStateMachine.next(from, action);

        this.status = to;
        this.submittedAt = now;
        this.rejectReason = null;
        touch(now);
        return flow(from, action, to, doctorId, null, now);
    }

    /**
     * 撤回：PENDING_REVIEW --T2--> DRAFT。药师处理前医生可撤回。
     */
    public PrescriptionFlowRecord withdraw(Long doctorId, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertOwnerDoctor(doctorId);
        requireStatus(PrescriptionStatus.PENDING_REVIEW);
        assertVersion(expectedVersion);

        PrescriptionStatus from = status;
        PrescriptionStatus to = PrescriptionStateMachine.next(from, PrescriptionAction.WITHDRAW);
        this.status = to;
        this.submittedAt = null;
        touch(now);
        return flow(from, PrescriptionAction.WITHDRAW, to, doctorId, null, now);
    }

    /**
     * 审核通过：PENDING_REVIEW --T3--> PENDING_DISPENSING，有效期 = 审核时间 + 3 天。
     */
    public PrescriptionFlowRecord approve(Long pharmacistId, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        DomainAssert.positive(pharmacistId, "药师");
        requireStatus(PrescriptionStatus.PENDING_REVIEW);
        assertVersion(expectedVersion);

        PrescriptionStatus from = status;
        PrescriptionStatus to = PrescriptionStateMachine.next(from, PrescriptionAction.APPROVE);
        this.status = to;
        this.validUntil = now.plusDays(VALID_DAYS);
        this.rejectReason = null;
        touch(now);
        return flow(from, PrescriptionAction.APPROVE, to, pharmacistId, null, now);
    }

    /**
     * 审核驳回：PENDING_REVIEW --T4--> REJECTED，理由至少 10 字。
     */
    public PrescriptionFlowRecord reject(Long pharmacistId, String reason, int expectedVersion,
                                         LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        DomainAssert.positive(pharmacistId, "药师");
        requireStatus(PrescriptionStatus.PENDING_REVIEW);
        assertVersion(expectedVersion);
        String normalizedReason = DomainAssert.text(reason, "驳回理由",
                REJECT_REASON_MIN_LENGTH, REJECT_REASON_MAX_LENGTH);

        PrescriptionStatus from = status;
        PrescriptionStatus to = PrescriptionStateMachine.next(from, PrescriptionAction.REJECT);
        this.status = to;
        this.rejectReason = normalizedReason;
        touch(now);
        return flow(from, PrescriptionAction.REJECT, to, pharmacistId, normalizedReason, now);
    }

    /**
     * 核销：PENDING_DISPENSING --T8--> DISPENSED，必须未超过有效期。
     */
    public PrescriptionFlowRecord dispense(Long pharmacistId, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        DomainAssert.positive(pharmacistId, "药师");
        requireStatus(PrescriptionStatus.PENDING_DISPENSING);
        assertVersion(expectedVersion);
        if (validUntil == null) {
            throw conflict("处方缺少有效期，不能核销");
        }
        if (now.isAfter(validUntil)) {
            throw conflict("处方已超过有效期，不能核销");
        }

        PrescriptionStatus from = status;
        PrescriptionStatus to = PrescriptionStateMachine.next(from, PrescriptionAction.DISPENSE);
        this.status = to;
        this.dispensedAt = now;
        touch(now);
        return flow(from, PrescriptionAction.DISPENSE, to, pharmacistId, null, now);
    }

    /**
     * 作废草稿：DRAFT --T7--> CANCELLED。
     */
    public PrescriptionFlowRecord discard(Long doctorId, String reason, int expectedVersion,
                                          LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertOwnerDoctor(doctorId);
        requireStatus(PrescriptionStatus.DRAFT);
        assertVersion(expectedVersion);
        String normalizedReason = DomainAssert.text(reason, "作废原因", 2, CANCEL_REASON_MAX_LENGTH);

        PrescriptionStatus from = status;
        PrescriptionStatus to = PrescriptionStateMachine.next(from, PrescriptionAction.DISCARD);
        this.status = to;
        this.cancelReason = "DRAFT_DISCARD";
        touch(now);
        return flow(from, PrescriptionAction.DISCARD, to, doctorId, normalizedReason, now);
    }

    /**
     * 驳回后废弃：REJECTED --T6--> CANCELLED。
     */
    public PrescriptionFlowRecord abandon(Long doctorId, String reason, int expectedVersion,
                                          LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertOwnerDoctor(doctorId);
        requireStatus(PrescriptionStatus.REJECTED);
        assertVersion(expectedVersion);
        String normalizedReason = DomainAssert.text(reason, "废弃原因", 2, CANCEL_REASON_MAX_LENGTH);

        PrescriptionStatus from = status;
        PrescriptionStatus to = PrescriptionStateMachine.next(from, PrescriptionAction.ABANDON);
        this.status = to;
        this.cancelReason = "REJECTED_ABANDON";
        touch(now);
        return flow(from, PrescriptionAction.ABANDON, to, doctorId, normalizedReason, now);
    }

    /**
     * 过期作废：PENDING_DISPENSING --T9--> CANCELLED，由定时任务调用，操作人为系统。
     */
    public PrescriptionFlowRecord expire(int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        requireStatus(PrescriptionStatus.PENDING_DISPENSING);
        assertVersion(expectedVersion);
        if (validUntil == null || !now.isAfter(validUntil)) {
            throw conflict("处方尚未超过有效期，不能过期作废");
        }

        PrescriptionStatus from = status;
        PrescriptionStatus to = PrescriptionStateMachine.next(from, PrescriptionAction.EXPIRE);
        this.status = to;
        this.cancelReason = "EXPIRED";
        touch(now);
        return flow(from, PrescriptionAction.EXPIRE, to, null, "EXPIRED", now);
    }

    /**
     * 处方总金额 = 各明细小计之和。
     */
    public BigDecimal totalAmount() {
        return items.stream()
                .map(PrescriptionItem::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 返回不可变明细列表，避免外部绕过聚合修改。
     */
    public List<PrescriptionItem> getItems() {
        return List.copyOf(items);
    }

    /**
     * 当前状态是否允许医生编辑。
     */
    public boolean isEditable() {
        return status != null && status.isEditable();
    }

    private void replaceItems(List<PrescriptionItem> newItems, boolean forSubmit) {
        List<PrescriptionItem> safeItems = newItems == null ? List.of() : newItems;
        validateItems(safeItems, forSubmit);
        items.clear();
        items.addAll(safeItems);
    }

    private void validateForSubmit(Set<Long> enabledDrugIds) {
        if (diagnosis == null || diagnosis.isBlank()) {
            throw DomainAssert.invalid("提交审核前必须填写诊断");
        }
        validateItems(items, true);
        if (enabledDrugIds == null || enabledDrugIds.isEmpty()) {
            throw DomainAssert.invalid("处方中包含已停用或不存在的药品，请调整后再提交");
        }
        for (PrescriptionItem item : items) {
            if (!enabledDrugIds.contains(item.getDrugId())) {
                throw DomainAssert.invalid("处方中包含已停用或不存在的药品，请调整后再提交");
            }
        }
    }

    private static void validateItems(List<PrescriptionItem> values, boolean forSubmit) {
        if (values == null) {
            throw DomainAssert.invalid("处方明细不能为空");
        }
        int min = forSubmit ? MIN_SUBMIT_ITEMS : 0;
        if (values.size() < min) {
            throw DomainAssert.invalid("提交审核前至少需要 1 条药品明细");
        }
        if (values.size() > MAX_ITEMS) {
            throw DomainAssert.invalid("处方明细最多 " + MAX_ITEMS + " 条");
        }

        Set<Long> drugIds = new HashSet<>();
        Set<Integer> sortNos = new HashSet<>();
        for (PrescriptionItem item : values) {
            if (item == null) {
                throw DomainAssert.invalid("处方明细不能包含空项");
            }
            if (!drugIds.add(item.getDrugId())) {
                throw DomainAssert.invalid("同一处方不能重复开列同一药品");
            }
            if (!sortNos.add(item.getSortNo())) {
                throw DomainAssert.invalid("明细排序号不能重复");
            }
        }
    }

    private static String normalizeDiagnosis(String diagnosis) {
        String normalized = DomainAssert.optionalText(diagnosis, "诊断", DIAGNOSIS_MAX_LENGTH);
        return normalized == null ? "" : normalized;
    }

    private void touch(LocalDateTime now) {
        this.updatedAt = Objects.requireNonNull(now, "now");
        this.version++;
    }

    private void assertVersion(int expectedVersion) {
        if (version != expectedVersion) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("currentStatus", status.name());
            data.put("currentVersion", version);
            data.put("expectedVersion", expectedVersion);
            throw new BizException(ErrorCode.VERSION_CONFLICT.getCode(),
                    "处方已被其他操作修改，请刷新后重试", data);
        }
    }

    private void assertOwnerDoctor(Long doctorId) {
        if (!Objects.equals(this.doctorId, doctorId)) {
            throw DomainAssert.forbidden("只能操作自己开具的处方");
        }
    }

    private void requireStatus(PrescriptionStatus... allowed) {
        for (PrescriptionStatus expected : allowed) {
            if (status == expected) {
                return;
            }
        }
        throw conflict("当前处方状态为「" + status.getLabel() + "」，不能执行该操作");
    }

    private BizException conflict(String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("currentStatus", status.name());
        data.put("currentVersion", version);
        return new BizException(ErrorCode.CONFLICT.getCode(), message, data);
    }

    private PrescriptionFlowRecord flow(PrescriptionStatus from, PrescriptionAction action,
                                        PrescriptionStatus to, Long operatorId, String reason,
                                        LocalDateTime now) {
        return new PrescriptionFlowRecord(null, id, action, from, to, operatorId, reason, now);
    }
}
