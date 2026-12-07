package com.medicine.platform.consultation.domain;

/**
 * 问诊费退款状态。本期支付为教学模拟，拒诊/超时只记录“待退款”，不接真实支付通道；
 * “已退款”由管理员在退款登记完成后通过 {@code ConsultationOrder.markRefunded} 写入。
 */
public enum RefundStatus {

    NONE("无需退款"),
    PENDING("待退款"),
    REFUNDED("已退款");

    private final String label;

    RefundStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
