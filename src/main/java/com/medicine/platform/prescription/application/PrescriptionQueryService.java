package com.medicine.platform.prescription.application;

import java.util.List;

import org.springframework.stereotype.Service;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecord;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecordRepository;
import com.medicine.platform.prescription.domain.PrescriptionRepository;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * 处方查询应用服务：按角色决定可见性。
 *
 * <p>医生/患者按归属条件查询，查不到即 403/40301，不泄露处方是否存在；
 * 药师与管理员本来就有队列/全量可见性，查不到才是真的不存在，返回 404/40401。见 ADR-012。</p>
 */
@Service
public class PrescriptionQueryService {

    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionQueuePort prescriptionQueuePort;
    private final PrescriptionFlowRecordRepository flowRecordRepository;

    public PrescriptionQueryService(PrescriptionRepository prescriptionRepository,
                                    PrescriptionQueuePort prescriptionQueuePort,
                                    PrescriptionFlowRecordRepository flowRecordRepository) {
        this.prescriptionRepository = prescriptionRepository;
        this.prescriptionQueuePort = prescriptionQueuePort;
        this.flowRecordRepository = flowRecordRepository;
    }

    /**
     * 查询处方详情：开方医生、订单患者按归属条件查询，查不到即 403/40301；
     * 药师、管理员可看全量，查不到返回 404/40401。
     */
    public Prescription getPrescription(CurrentUser currentUser, Long id) {
        return switch (currentUser.role()) {
            case DOCTOR -> prescriptionRepository.findAggregateByIdAndDoctorId(id, currentUser.userId())
                    .orElseThrow(BizException::accessDenied);
            case PATIENT -> prescriptionRepository.findAggregateByIdAndPatientId(id, currentUser.userId())
                    .orElseThrow(BizException::accessDenied);
            case PHARMACIST, ADMIN -> prescriptionRepository.findAggregateById(id)
                    .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
        };
    }

    /**
     * 按订单查最近一张处方：医生按 doctor_id、患者按 patient_id 过滤，查不到即 403。
     * 用于问诊结束后查看电子处方。
     */
    public Prescription getByOrderId(CurrentUser currentUser, Long orderId) {
        return switch (currentUser.role()) {
            case DOCTOR -> prescriptionRepository.findAggregateByOrderIdAndDoctorId(orderId, currentUser.userId())
                    .orElseThrow(BizException::accessDenied);
            case PATIENT -> {
                Prescription prescription = prescriptionRepository
                        .findAggregateByOrderIdAndPatientId(orderId, currentUser.userId())
                        .orElseThrow(BizException::accessDenied);
                // 患者只能看审核通过的电子处方；草稿/待审核/已驳回不得暴露。
                if (!patientVisible(prescription)) {
                    throw BizException.accessDenied();
                }
                yield prescription;
            }
            default -> throw BizException.accessDenied();
        };
    }

    /**
     * 医生本人的处方列表：支持按患者姓名、状态、订单筛选。
     *
     * <p>解决「医生保存草稿后必须记住处方 ID 才能再打开」的问题：列表天然带患者姓名，
     * 医生用姓名就能找回草稿、驳回单和待审核处方；归属条件固定为当前登录医生。</p>
     */
    public PageResponse<Prescription> listMine(CurrentUser currentUser, String status,
                                               String patientName, Long orderId, int page, int size) {
        if (currentUser.role() != Role.DOCTOR) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        PrescriptionStatus parsed = parseDoctorStatus(status);
        String keyword = patientName == null || patientName.isBlank() ? null : patientName.trim();
        PageQuery paging = PageQuery.of(page, size);
        long total = prescriptionRepository.countByDoctorId(currentUser.userId(), parsed, keyword,
                orderId);
        List<Prescription> items = prescriptionRepository.findByDoctorId(currentUser.userId(),
                parsed, keyword, orderId, paging.size(), (int) paging.offset());
        return PageResponse.of(items, paging.page(), paging.size(), paging.total(total));
    }

    /**
     * 药师审方队列：仅药师与管理员可看，状态缺省为待审核，按提交时间升序。
     *
     * <p>药师只能在「待审核 / 待核销 / 已驳回」三个工作队列里看；管理员做处方监管，
     * 可以按任意状态检索。</p>
     */
    public PageResponse<Prescription> listReviewQueue(CurrentUser currentUser, String status,
                                                      int page, int size) {
        if (currentUser.role() != Role.PHARMACIST && currentUser.role() != Role.ADMIN) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        boolean regulator = currentUser.role() == Role.ADMIN;
        return prescriptionQueuePort.listQueue(parseQueueStatus(status, regulator), page, size);
    }

    /**
     * 处方流转时间线：开方医生、订单患者、药师、管理员可看，按发生时间升序。
     */
    public List<PrescriptionFlowRecord> getTimeline(CurrentUser currentUser, Long id) {
        getPrescription(currentUser, id);
        return flowRecordRepository.listByPrescriptionId(id);
    }

    /**
     * 患者可见处方：待核销、已核销；过期作废的终态处方也保留给患者查看原因。
     * 草稿/待审核/已驳回属于医疗过程信息，只对医生、药师和管理员可见。
     */
    private boolean patientVisible(Prescription prescription) {
        PrescriptionStatus status = prescription.getStatus();
        if (status == PrescriptionStatus.PENDING_DISPENSING
                || status == PrescriptionStatus.DISPENSED) {
            return true;
        }
        return status == PrescriptionStatus.CANCELLED
                && "EXPIRED".equals(prescription.getCancelReason());
    }

    /**
     * 医生列表的状态筛选：空值表示全部，非法枚举值返回 400，避免静默返回空列表。
     */
    private PrescriptionStatus parseDoctorStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return PrescriptionStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "无效的处方状态");
        }
    }

    private PrescriptionStatus parseQueueStatus(String status, boolean regulator) {
        if (status == null || status.isBlank()) {
            return PrescriptionStatus.PENDING_REVIEW;
        }
        PrescriptionStatus parsed;
        try {
            parsed = PrescriptionStatus.valueOf(status);
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "无效的处方状态");
        }
        if (!regulator
                && parsed != PrescriptionStatus.PENDING_REVIEW
                && parsed != PrescriptionStatus.PENDING_DISPENSING
                && parsed != PrescriptionStatus.REJECTED) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "无效的处方状态");
        }
        return parsed;
    }
}
