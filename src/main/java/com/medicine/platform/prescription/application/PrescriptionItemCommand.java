package com.medicine.platform.prescription.application;

import java.math.BigDecimal;

/**
 * 处方明细用例输入。药品名称/规格/单价快照由应用层从 catalog 解析，请求体不传。
 *
 * <p>{@code singleDose + doseUnit + frequencyPerDay} 是结构化剂量，可空；
 * 为空时机器预审回退到「总量 ÷ 天数」估算。</p>
 */
public record PrescriptionItemCommand(Long drugId, int quantity, String dosage, int days,
                                      BigDecimal singleDose, String doseUnit,
                                      Integer frequencyPerDay) {

    /**
     * 兼容只提供文本用法用量的调用方。
     */
    public PrescriptionItemCommand(Long drugId, int quantity, String dosage, int days) {
        this(drugId, quantity, dosage, days, null, null, null);
    }
}
