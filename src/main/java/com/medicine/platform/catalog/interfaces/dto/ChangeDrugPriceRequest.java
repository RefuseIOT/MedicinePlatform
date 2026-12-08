package com.medicine.platform.catalog.interfaces.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;

/**
 * 调整药品单价请求体。version 为药品版本号（乐观锁）。
 */
public record ChangeDrugPriceRequest(
        @NotNull(message = "药品单价不能为空") BigDecimal unitPrice,
        @NotNull(message = "版本号不能为空") Integer version) {
}
