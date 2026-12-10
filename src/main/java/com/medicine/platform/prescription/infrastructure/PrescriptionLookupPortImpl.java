package com.medicine.platform.prescription.infrastructure;

import org.springframework.stereotype.Repository;

import com.medicine.platform.consultation.application.PrescriptionLookupPort;

/**
 * 处方可用性查询端口实现：委托 Mapper 判断订单是否已有待核销/已核销处方。
 */
@Repository
public class PrescriptionLookupPortImpl implements PrescriptionLookupPort {

    private final PrescriptionLookupMapper prescriptionLookupMapper;

    public PrescriptionLookupPortImpl(PrescriptionLookupMapper prescriptionLookupMapper) {
        this.prescriptionLookupMapper = prescriptionLookupMapper;
    }

    @Override
    public boolean hasPrescriptionForFinish(Long orderId) {
        return prescriptionLookupMapper.countUsableByOrderId(orderId) > 0;
    }

    @Override
    public boolean hasUnresolvedPrescription(Long orderId) {
        return prescriptionLookupMapper.countUnresolvedByOrderId(orderId) > 0;
    }
}
