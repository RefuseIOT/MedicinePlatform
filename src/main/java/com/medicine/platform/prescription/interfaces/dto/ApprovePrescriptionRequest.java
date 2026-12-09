package com.medicine.platform.prescription.interfaces.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 药师审核通过请求体。
 *
 * @param version 处方版本号（乐观锁）
 * @param comment 审核意见；机器预审命中高风险项时必填，作为放行理由写入审计
 */
public record ApprovePrescriptionRequest(
        @NotNull(message = "版本号不能为空") Integer version,
        @Size(max = 255, message = "审核意见最多 255 个字符") String comment) {
}
