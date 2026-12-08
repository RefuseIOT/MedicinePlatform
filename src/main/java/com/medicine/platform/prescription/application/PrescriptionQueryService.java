package com.medicine.platform.prescription.application;

import java.util.List;

import org.springframework.stereotype.Service;

import com.medicine.platform.common.api.ErrorCode;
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
 * 处方查询应用服务：按角色决定可见性，越权或不存在统一返回 40401。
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
     * 查询处方详情：开方医生、订单患者、药师、管理员可见，其他返回 40401。
     */
    public Prescription getPrescription(CurrentUser currentUser, Long id) {
        return switch (currentUser.role()) {
            case DOCTOR -> prescriptionRepository.findAggregateByIdAndDoctorId(id, currentUser.userId())
                    .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
            case PATIENT -> prescriptionRepository.findAggregateByIdAndPatientId(id, currentUser.userId())
                    .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
            case PHARMACIST, ADMIN -> prescriptionRepository.findAggregateById(id)
                    .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
        };
    }

    /**
     * 药师审方队列：仅药师与管理员可看，状态缺省为待审核，按提交时间升序。
     */
    public PageResponse<Prescription> listReviewQueue(CurrentUser currentUser, String status,
                                                      int page, int size) {
        if (currentUser.role() != Role.PHARMACIST && currentUser.role() != Role.ADMIN) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        return prescriptionQueuePort.listQueue(parseQueueStatus(status), page, size);
    }

    /**
     * 处方流转时间线：开方医生、订单患者、药师、管理员可看，按发生时间升序。
     */
    public List<PrescriptionFlowRecord> getTimeline(CurrentUser currentUser, Long id) {
        getPrescription(currentUser, id);
        return flowRecordRepository.listByPrescriptionId(id);
    }

    private PrescriptionStatus parseQueueStatus(String status) {
        if (status == null || status.isBlank()) {
            return PrescriptionStatus.PENDING_REVIEW;
        }
        PrescriptionStatus parsed;
        try {
            parsed = PrescriptionStatus.valueOf(status);
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "无效的处方状态");
        }
        if (parsed != PrescriptionStatus.PENDING_REVIEW
                && parsed != PrescriptionStatus.PENDING_DISPENSING
                && parsed != PrescriptionStatus.REJECTED) {
            throw new BizException(ErrorCode.BAD_REQUEST.getCode(), "无效的处方状态");
        }
        return parsed;
    }
}
