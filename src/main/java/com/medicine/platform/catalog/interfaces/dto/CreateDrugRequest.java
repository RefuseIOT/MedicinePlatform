package com.medicine.platform.catalog.interfaces.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 新增药品请求体。状态由服务端固定为 ENABLED，请求体不接收。
 */
public record CreateDrugRequest(
        @Size(max = 50, message = "药品编码最多 50 个字符") String code,
        @NotBlank(message = "药品名称不能为空") String name,
        @NotBlank(message = "药品规格不能为空") String specification,
        @NotNull(message = "药品单价不能为空") BigDecimal unitPrice,
        @NotNull(message = "是否处方药不能为空") Boolean prescriptionRequired) {
}
