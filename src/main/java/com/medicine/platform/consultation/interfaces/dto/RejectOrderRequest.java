package com.medicine.platform.consultation.interfaces.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 医生拒诊请求体。version 为订单版本号，reason 为拒诊理由。
 */
public record RejectOrderRequest(
        @NotNull(message = "版本号不能为空") Integer version,
        @NotBlank(message = "拒诊理由不能为空")
        @Size(min = 5, max = 255, message = "拒诊理由长度需在 5～255 字之间") String reason) {
}
