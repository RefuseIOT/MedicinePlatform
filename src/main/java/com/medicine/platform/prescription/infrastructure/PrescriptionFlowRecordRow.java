package com.medicine.platform.prescription.infrastructure;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

import com.medicine.platform.prescription.domain.PrescriptionAction;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecord;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

/**
 * prescription_flow_record 的可变行对象。领域 record 的 final 字段无法被 MyBatis
 * 反射回填自增主键，故读写都经由此行对象中转，再转换为领域 record。
 */
@Getter
@Setter
public class PrescriptionFlowRecordRow {

    private Long id;
    private Long prescriptionId;
    private PrescriptionAction action;
    private PrescriptionStatus fromStatus;
    private PrescriptionStatus toStatus;
    private Long operatorId;
    private String reason;
    private LocalDateTime createdAt;

    /**
     * 由领域 record 构建行对象。
     */
    public static PrescriptionFlowRecordRow from(PrescriptionFlowRecord record) {
        PrescriptionFlowRecordRow row = new PrescriptionFlowRecordRow();
        row.id = record.id();
        row.prescriptionId = record.prescriptionId();
        row.action = record.action();
        row.fromStatus = record.fromStatus();
        row.toStatus = record.toStatus();
        row.operatorId = record.operatorId();
        row.reason = record.reason();
        row.createdAt = record.createdAt();
        return row;
    }

    /**
     * 转回领域 record。
     */
    public PrescriptionFlowRecord toRecord() {
        return new PrescriptionFlowRecord(id, prescriptionId, action, fromStatus, toStatus,
                operatorId, reason, createdAt);
    }
}
