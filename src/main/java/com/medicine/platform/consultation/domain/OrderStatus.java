package com.medicine.platform.consultation.domain;

/**
 * 问诊订单状态。与需求附录 A.5 一致：5 个状态，状态迁移由 {@link ConsultationOrder} 的方法守卫。
 */
public enum OrderStatus {

    PENDING_PAYMENT("待支付"),
    PENDING_ACCEPT("待接诊"),
    IN_CONSULTATION("问诊中"),
    COMPLETED("已完成"),
    CANCELLED("已取消");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 是否为终态。终态订单不允许再发生任何状态迁移。
     */
    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED;
    }
}
