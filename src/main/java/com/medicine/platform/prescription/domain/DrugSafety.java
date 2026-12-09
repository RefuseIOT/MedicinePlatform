package com.medicine.platform.prescription.domain;

import java.math.BigDecimal;

/**
 * 药品安全属性（药品表的只读投影），供机器预审使用。
 *
 * <p>不从 {@code Drug} 聚合读取，是为了避免为一个「只读校验」去改聚合的
 * {@code reconstitute} 签名；这是典型的 CQRS 读模型用法。</p>
 *
 * @param strength        每个最小单位的含量，与 {@code doseUnit} 同单位
 * @param maxDailyDose    每日最大剂量，与 {@code doseUnit} 同单位
 * @param maxDays         单张处方建议最长疗程（天）
 * @param allergen        成分/类别标记，用于重复用药校验
 * @param antibioticLevel 抗菌药分级：NONE / RESTRICTED / SPECIAL
 */
public record DrugSafety(Long drugId, String drugName, BigDecimal strength, String doseUnit,
                         BigDecimal maxDailyDose, Integer maxDays, String allergen,
                         String antibioticLevel) {
}
