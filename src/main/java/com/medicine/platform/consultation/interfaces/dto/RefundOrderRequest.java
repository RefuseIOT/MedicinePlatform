package com.medicine.platform.consultation.interfaces.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 管理员退款登记请求体。
 *
 * <p>仅用于「拒诊 / 超时取消后已进入待退款」的订单，version 为订单版本号（乐观锁）。</p>
 */
public record RefundOrderRequest(
        @NotNull(message = "版本号不能为空") Integer version) {
}
