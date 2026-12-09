package com.medicine.platform.catalog.application;

import java.math.BigDecimal;

/**
 * 药品安全参数维护命令（机器预审用）。
 *
 * @param strength       每个最小单位的含量，与 doseUnit 同单位
 * @param doseUnit       g / mg / ml
 * @param maxDailyDose   每日最大剂量
 * @param maxDays        建议最长疗程（天）
 * @param allergen       成分/类别标记，用于重复用药校验
 * @param antibioticLevel NONE / RESTRICTED / SPECIAL
 */
public record DrugSafetyCommand(Integer version, BigDecimal strength, String doseUnit,
                                BigDecimal maxDailyDose, Integer maxDays, String allergen,
                                String antibioticLevel) {
}
