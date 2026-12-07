package com.medicine.platform.consultation.interfaces.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 医生结束问诊请求体。noPrescription 是否无需处方，version 为订单版本号。
 */
public record EndOrderRequest(
        @NotNull(message = "是否无需处方不能为空") Boolean noPrescription,
        @NotNull(message = "版本号不能为空") Integer version) {
}
