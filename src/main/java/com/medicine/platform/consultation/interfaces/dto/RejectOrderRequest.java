package com.medicine.platform.consultation.interfaces.dto;

import com.medicine.platform.consultation.domain.ConsultationOrder;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 医生拒诊请求体。version 为订单版本号，reason 为拒诊理由。
 */
public record RejectOrderRequest(
        @NotNull(message = "版本号不能为空") Integer version,
        @NotBlank(message = "拒诊理由不能为空")
        @Size(min = ConsultationOrder.REJECT_REASON_MIN_LENGTH, max = ConsultationOrder.REJECT_REASON_MAX_LENGTH,
                message = "拒诊理由长度需在 {min}～{max} 字之间") String reason) {

    public RejectOrderRequest {
        reason = reason == null ? null : reason.trim();
    }
}
