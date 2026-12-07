package com.medicine.platform.consultation.interfaces.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 医生接诊请求体。version 为订单版本号（乐观锁）。
 */
public record AcceptOrderRequest(
        @NotNull(message = "版本号不能为空") Integer version) {
}
