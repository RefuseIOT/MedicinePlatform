package com.medicine.platform.consultation.application;

import java.time.LocalDateTime;
import java.util.List;

/** 同一订单的可用处方与全部未决处方，供工作台和结束问诊共用。 */
public record PrescriptionCompletionStatus(
        PrescriptionSummary usablePrescription,
        List<PrescriptionSummary> blockingPrescriptions) {

    public record PrescriptionSummary(String id, String status, String rejectReason, LocalDateTime dispensedAt) {
    }
}
