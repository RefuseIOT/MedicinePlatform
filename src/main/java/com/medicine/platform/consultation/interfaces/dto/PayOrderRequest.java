package com.medicine.platform.consultation.interfaces.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 患者支付请求体。password 为登录密码确认，version 为订单版本号（乐观锁）。
 */
public record PayOrderRequest(
        @NotBlank(message = "密码不能为空") String password,
        @NotNull(message = "版本号不能为空") Integer version) {
}
