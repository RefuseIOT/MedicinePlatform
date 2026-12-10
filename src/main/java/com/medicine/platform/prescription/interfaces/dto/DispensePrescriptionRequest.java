package com.medicine.platform.prescription.interfaces.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 药师核销请求体。
 *
 * @param version   处方版本号（乐观锁）
 * @param voucherNo 药房发药单号（核销凭证），写入审计日志便于事后追溯
 */
public record DispensePrescriptionRequest(
        @NotNull(message = "版本号不能为空") Integer version,
        @Size(max = 64, message = "核销凭证号最多 64 个字符") String voucherNo) {
}
