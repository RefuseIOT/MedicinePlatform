package com.medicine.platform.consultation.interfaces.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 患者取消订单请求体。reason 可空（最长 255 字），version 为订单版本号。
 */
public record CancelOrderRequest(
        @Size(max = 255, message = "取消原因不能超过 255 字") String reason,
        @NotNull(message = "版本号不能为空") Integer version) {
}
