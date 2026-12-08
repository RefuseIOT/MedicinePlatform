package com.medicine.platform.catalog.interfaces.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 修改药品目录请求体。编码不可改；version 为药品版本号（乐观锁）。
 */
public record UpdateDrugRequest(
        @NotBlank(message = "药品名称不能为空") String name,
        @NotBlank(message = "药品规格不能为空") String specification,
        @NotNull(message = "是否处方药不能为空") Boolean prescriptionRequired,
        @NotNull(message = "版本号不能为空") Integer version) {
}
