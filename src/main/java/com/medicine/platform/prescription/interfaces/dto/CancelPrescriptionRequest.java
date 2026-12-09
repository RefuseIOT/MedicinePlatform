package com.medicine.platform.prescription.interfaces.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 作废处方请求体：T7 作废草稿 / T6 废弃已驳回处方。
 *
 * <p>version 为处方版本号（乐观锁），reason 2～255 字，写入 {@code cancel_reason}。</p>
 */
public record CancelPrescriptionRequest(
        @NotNull(message = "版本号不能为空") Integer version,
        @NotBlank(message = "作废理由不能为空")
        @Size(min = 2, max = 255, message = "作废理由需为 2～255 字") String reason) {
}
