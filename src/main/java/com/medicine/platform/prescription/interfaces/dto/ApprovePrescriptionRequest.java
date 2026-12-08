package com.medicine.platform.prescription.interfaces.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 药师审核通过请求体。version 为处方版本号（乐观锁）。
 */
public record ApprovePrescriptionRequest(
        @NotNull(message = "版本号不能为空") Integer version) {
}
