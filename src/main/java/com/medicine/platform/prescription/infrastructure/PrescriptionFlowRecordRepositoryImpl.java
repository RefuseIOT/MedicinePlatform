package com.medicine.platform.prescription.infrastructure;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.medicine.platform.prescription.domain.PrescriptionFlowRecord;
import com.medicine.platform.prescription.domain.PrescriptionFlowRecordRepository;

/**
 * 处方流转记录仓储实现：只追加，不提供更新/删除。
 */
@Repository
public class PrescriptionFlowRecordRepositoryImpl implements PrescriptionFlowRecordRepository {

    private final PrescriptionFlowRecordMapper prescriptionFlowRecordMapper;

    public PrescriptionFlowRecordRepositoryImpl(PrescriptionFlowRecordMapper prescriptionFlowRecordMapper) {
        this.prescriptionFlowRecordMapper = prescriptionFlowRecordMapper;
    }

    @Override
    public Long append(PrescriptionFlowRecord record) {
        PrescriptionFlowRecordRow row = PrescriptionFlowRecordRow.from(record);
        prescriptionFlowRecordMapper.append(row);
        return row.getId();
    }

    @Override
    public List<PrescriptionFlowRecord> listByPrescriptionId(Long prescriptionId) {
        return prescriptionFlowRecordMapper.listByPrescriptionId(prescriptionId).stream()
                .map(PrescriptionFlowRecordRow::toRecord)
                .toList();
    }
}
