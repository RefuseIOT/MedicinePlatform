package com.medicine.platform.prescription.interfaces.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 药师审核驳回请求体。version 为处方版本号（乐观锁），reason 至少 10 字。
 */
public record RejectPrescriptionRequest(
        @NotNull(message = "版本号不能为空") Integer version,
        @NotBlank(message = "驳回理由不能为空") String reason) {
}
