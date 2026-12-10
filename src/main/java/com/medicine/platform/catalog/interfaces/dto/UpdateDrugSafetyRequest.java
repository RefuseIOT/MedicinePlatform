package com.medicine.platform.catalog.interfaces.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 维护药品安全参数的请求体（机器预审用）。
 *
 * <p>除分级外都可以留空：留空表示该药品不参与对应规则，避免历史数据全部变红。</p>
 */
public record UpdateDrugSafetyRequest(
        @NotNull(message = "版本号不能为空") Integer version,
        @DecimalMin(value = "0.001", message = "单次含量必须大于 0")
        @Digits(integer = 7, fraction = 3, message = "单次含量最多 3 位小数") BigDecimal strength,
        @Size(max = 10, message = "单位最多 10 个字符") String doseUnit,
        @DecimalMin(value = "0.001", message = "每日上限必须大于 0")
        @Digits(integer = 7, fraction = 3, message = "每日上限最多 3 位小数") BigDecimal maxDailyDose,
        @Min(value = 1, message = "疗程至少 1 天")
        @Max(value = 365, message = "疗程最多 365 天") Integer maxDays,
        @Size(max = 32, message = "成分标记最多 32 个字符") String allergen,
        @Pattern(regexp = "NONE|RESTRICTED|SPECIAL|^$",
                message = "抗菌药分级只能是 NONE / RESTRICTED / SPECIAL") String antibioticLevel) {
}
