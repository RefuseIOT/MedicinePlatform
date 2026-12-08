package com.medicine.platform.prescription.interfaces.dto;

import java.time.LocalDateTime;

import com.medicine.platform.prescription.domain.PrescriptionAction;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecord;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * 处方流转记录视图对象。
 */
public record PrescriptionFlowRecordVO(PrescriptionAction action, PrescriptionStatus fromStatus,
                                       PrescriptionStatus toStatus, Long operatorId, String reason,
                                       LocalDateTime createdAt) {

    /**
     * 由领域流转记录构建视图对象。
     */
    public static PrescriptionFlowRecordVO from(PrescriptionFlowRecord record) {
        return new PrescriptionFlowRecordVO(record.action(), record.fromStatus(), record.toStatus(),
                record.operatorId(), record.reason(), record.createdAt());
    }
}
