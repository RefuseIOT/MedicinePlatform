package com.medicine.platform.prescription.domain;

/**
 * 一条机器预审结论：规则码 + 级别 + 给人看的一句话依据。
 *
 * <p>规则码稳定、可被前端或统计使用；message 面向药师，必须写清「哪个药、多少、超过多少」，
 * 不能只写「剂量异常」。</p>
 */
public record PrescriptionRisk(String code, RiskLevel level, String message) {
}
