package com.medicine.platform.catalog.interfaces.dto;

import com.medicine.platform.catalog.domain.DrugStatus;

import jakarta.validation.constraints.NotNull;

/**
 * 启停药品请求体。status 取 ENABLED / DISABLED，version 为药品版本号（乐观锁）。
 */
public record ChangeDrugStatusRequest(
        @NotNull(message = "药品状态不能为空") DrugStatus status,
        @NotNull(message = "版本号不能为空") Integer version) {
}
