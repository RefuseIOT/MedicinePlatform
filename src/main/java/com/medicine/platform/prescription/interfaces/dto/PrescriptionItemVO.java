package com.medicine.platform.prescription.interfaces.dto;

import java.math.BigDecimal;

import com.medicine.platform.prescription.domain.PrescriptionItem;

/**
 * 处方明细视图对象。BigDecimal 由全局 Jackson 配置序列化为字符串。
 */
public record PrescriptionItemVO(Long drugId, String drugNameSnapshot, String specificationSnapshot,
                                 BigDecimal unitPriceSnapshot, int quantity, String dosage, int days,
                                 int sortNo, BigDecimal subtotal,
                                 BigDecimal singleDose, String doseUnit, Integer frequencyPerDay) {

    /**
     * 兼容只读文本用法用量的旧调用。
     */
    public PrescriptionItemVO(Long drugId, String drugNameSnapshot, String specificationSnapshot,
                              BigDecimal unitPriceSnapshot, int quantity, String dosage, int days,
                              int sortNo, BigDecimal subtotal) {
        this(drugId, drugNameSnapshot, specificationSnapshot, unitPriceSnapshot, quantity, dosage,
                days, sortNo, subtotal, null, null, null);
    }

    /**
     * 由处方明细构建视图对象。
     */
    public static PrescriptionItemVO from(PrescriptionItem item) {
        return new PrescriptionItemVO(
                item.getDrugId(),
                item.getDrugNameSnapshot(),
                item.getSpecificationSnapshot(),
                item.getUnitPriceSnapshot(),
                item.getQuantity(),
                item.getDosage(),
                item.getDays(),
                item.getSortNo(),
                item.subtotal(),
                item.getSingleDose(),
                item.getDoseUnit(),
                item.getFrequencyPerDay());
    }
}
