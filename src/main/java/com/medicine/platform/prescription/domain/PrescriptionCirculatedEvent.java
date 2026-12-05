package com.medicine.platform.prescription.domain;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 处方审核通过并进入待核销后发布的进程内事件。
 *
 * <p>用于通知问诊模块/审计等非关键副作用；状态一致性仍由同一事务内的
 * {@code prescription} + {@code prescription_flow_record} 写入保证。</p>
 */
public record PrescriptionCirculatedEvent(
        Long prescriptionId,
        Long orderId,
        Long patientId,
        Long doctorId,
        LocalDateTime occurredAt) {

    public PrescriptionCirculatedEvent {
        Objects.requireNonNull(prescriptionId, "prescriptionId");
        Objects.requireNonNull(orderId, "orderId");
        Objects.requireNonNull(patientId, "patientId");
        Objects.requireNonNull(doctorId, "doctorId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
