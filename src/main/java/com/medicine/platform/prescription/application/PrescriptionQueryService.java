package com.medicine.platform.prescription.application;

import org.springframework.stereotype.Service;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.prescription.domain.Prescription;
import com.medicine.platform.prescription.domain.PrescriptionRepository;

/**
 * 处方查询应用服务：按角色决定可见性，越权或不存在统一返回 40401。
 */
@Service
public class PrescriptionQueryService {

    private final PrescriptionRepository prescriptionRepository;

    public PrescriptionQueryService(PrescriptionRepository prescriptionRepository) {
        this.prescriptionRepository = prescriptionRepository;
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
}
