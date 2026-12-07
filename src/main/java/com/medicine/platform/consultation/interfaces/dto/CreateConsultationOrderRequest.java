package com.medicine.platform.consultation.interfaces.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 患者下单请求体。只传医生与病情描述；患者身份与问诊费由服务端从上下文/医生档案确定。
 */
public record CreateConsultationOrderRequest(
        @NotNull(message = "医生不能为空") Long doctorId,
        @NotNull(message = "病情描述不能为空")
        @Size(min = 10, max = 500, message = "病情描述长度需在 10～500 字之间") String illnessDescription) {
}
