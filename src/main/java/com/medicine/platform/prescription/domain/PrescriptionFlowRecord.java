package com.medicine.platform.prescription.domain;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 处方流转记录（只追加）。每次状态迁移写一条，支撑 UC-16 的处方状态时间线。
 *
 * <p>本记录不提供修改/删除方法；数据库层也只授予 INSERT/SELECT。</p>
 */
public record PrescriptionFlowRecord(
        Long id,
        Long prescriptionId,
        PrescriptionAction action,
        PrescriptionStatus fromStatus,
        PrescriptionStatus toStatus,
        Long operatorId,
        String reason,
        LocalDateTime createdAt) {

    public PrescriptionFlowRecord {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(fromStatus, "fromStatus");
        Objects.requireNonNull(toStatus, "toStatus");
        Objects.requireNonNull(createdAt, "createdAt");
    }

    public PrescriptionFlowRecord withPrescriptionId(Long prescriptionId) {
        return new PrescriptionFlowRecord(id, prescriptionId, action, fromStatus, toStatus,
                operatorId, reason, createdAt);
    }
}
