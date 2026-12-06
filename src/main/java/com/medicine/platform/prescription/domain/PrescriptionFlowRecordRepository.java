package com.medicine.platform.prescription.domain;

import java.util.List;

/**
 * 处方流转记录仓储端口。只追加，不提供更新/删除方法。
 */
public interface PrescriptionFlowRecordRepository {

    Long append(PrescriptionFlowRecord record);

    /**
     * 按处方查询时间线，按 created_at 升序。
     */
    List<PrescriptionFlowRecord> listByPrescriptionId(Long prescriptionId);
}
