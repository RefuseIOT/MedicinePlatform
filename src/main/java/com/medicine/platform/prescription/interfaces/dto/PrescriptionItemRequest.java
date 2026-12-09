package com.medicine.platform.prescription.interfaces.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 处方明细请求项。药品名称/规格/单价由服务端按药品 ID 解析并做快照。
 *
 * <p>结构化剂量三项可选；填了就能让机器预审精确算每日剂量，不填则按总量估算。</p>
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
        @Max(value = 30, message = "用药天数最多 30 天") Integer days,
        @DecimalMin(value = "0.001", message = "单次剂量必须大于 0")
        @Digits(integer = 7, fraction = 3, message = "单次剂量最多 3 位小数") BigDecimal singleDose,
        @Size(max = 10, message = "剂量单位最多 10 个字符") String doseUnit,
        @Min(value = 1, message = "每日次数至少 1 次")
        @Max(value = 6, message = "每日次数最多 6 次") Integer frequencyPerDay) {

    /**
     * 兼容只传文本框的旧调用方。
     */
    public PrescriptionItemRequest(Long drugId, Integer quantity, String dosage, Integer days) {
        this(drugId, quantity, dosage, days, null, null, null);
    }
}

