package com.medicine.platform.prescription.interfaces.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 修改处方草稿请求体。version 为处方版本号（乐观锁）。
 */
public record UpdatePrescriptionRequest(
        @Size(max = 500, message = "诊断最多 500 字") String diagnosis,
        @NotNull(message = "版本号不能为空") Integer version,
        @NotNull(message = "处方明细不能为空")
        @Size(min = 1, max = 5, message = "处方明细需为 1～5 条")
        @Valid List<PrescriptionItemRequest> items) {
}
