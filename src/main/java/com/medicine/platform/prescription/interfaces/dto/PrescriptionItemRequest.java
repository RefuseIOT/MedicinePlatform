package com.medicine.platform.prescription.interfaces.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 处方明细请求项。药品名称/规格/单价由服务端按药品 ID 解析并做快照。
 */
public record PrescriptionItemRequest(
        @NotNull(message = "药品 ID 不能为空") Long drugId,
        @NotNull(message = "数量不能为空")
        @Min(value = 1, message = "数量至少为 1")
        @Max(value = 999, message = "数量最多 999") Integer quantity,
        @NotBlank(message = "用法用量不能为空")
        @Size(max = 255, message = "用法用量最多 255 字") String dosage,
        @NotNull(message = "用药天数不能为空")
        @Min(value = 1, message = "用药天数至少 1 天")
        @Max(value = 30, message = "用药天数最多 30 天") Integer days) {
}
