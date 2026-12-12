package com.medicine.platform.prescription.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 机器预审规则：在药师看处方之前先跑一遍，把可疑点列出来。
 *
 * <p>纯函数，只依赖处方明细与药品安全属性，不碰 Spring 与数据库，便于逐条单测。
 * 规则只做「提示与阻断」，不做自动通过——最终结论永远由药师给出。</p>
 *
 * <p>当前五条规则：</p>
 * <ul>
 *   <li>日剂量超限：总量按天数分摊后超过药品每日上限 → 红线</li>
 *   <li>疗程超限：用药天数超过建议疗程 → 提示</li>
 *   <li>重复用药：两种药同属一个成分/类别标记 → 提示</li>
 *   <li>抗菌药分级：特殊级禁止线上开具（红线），限制级提示核对指征</li>
 *   <li>品种数：达到单张处方上限 5 种时提示</li>
 * </ul>
 */
public final class PrescriptionRiskChecker {

    public static final String RULE_DOSE_DAILY = "DOSE_DAILY_EXCEEDED";
    public static final String RULE_DAYS = "DAYS_EXCEEDED";
    public static final String RULE_DUPLICATE = "DUPLICATE_COMPONENT";
    public static final String RULE_ANTIBIOTIC = "ANTIBIOTIC_LEVEL";
    public static final String RULE_VARIETY = "VARIETY_LIMIT";
    public static final String RULE_ONLINE_FORBIDDEN = "ONLINE_FORBIDDEN";
    public static final String RULE_ABNORMAL_QUANTITY = "ABNORMAL_QUANTITY";
    public static final String RULE_ABNORMAL_FREQUENCY = "ABNORMAL_FREQUENCY";

    private PrescriptionRiskChecker() {
    }

    /**
     * @param items 处方明细
     * @param drugs 药品安全属性，key 为 drugId；缺失的药品跳过校验（兼容历史数据）
     */
    public static List<PrescriptionRisk> check(List<PrescriptionItem> items,
                                               Map<Long, DrugSafety> drugs) {
        List<PrescriptionRisk> risks = new ArrayList<>();
        if (items == null || items.isEmpty()) {
            return risks;
        }
        for (PrescriptionItem item : items) {
            checkAbnormalUsage(item, risks);
            DrugSafety drug = drugs == null ? null : drugs.get(item.getDrugId());
            if (drug == null) {
                continue;
            }
            checkDailyDose(item, drug, risks);
            checkCourse(item, drug, risks);
            checkAntibioticLevel(drug, risks);
        }
        checkDuplicateComponent(items, drugs, risks);
        checkVariety(items, risks);
        return risks;
    }

    public static boolean hasRed(List<PrescriptionRisk> risks) {
        return risks != null && risks.stream().anyMatch(risk -> risk.level() == RiskLevel.RED);
    }

    /**
     * 通用异常用量提示：不按单个药品设规则，只拦截明显像“多输一个 0”的数字。
     * 992 个最小单位、每天 99 次这类值即使没有超过 999/数据库上限，也应该让医生核对。
     */
    private static void checkAbnormalUsage(PrescriptionItem item, List<PrescriptionRisk> risks) {
        if (item.getQuantity() > 99) {
            risks.add(new PrescriptionRisk(RULE_ABNORMAL_QUANTITY, RiskLevel.AMBER,
                    item.getDrugNameSnapshot() + " 数量 " + item.getQuantity()
                            + "，疑似多输一个 0（单张处方常规不超过 99 个最小单位）"));
        }
        if (item.getFrequencyPerDay() != null && item.getFrequencyPerDay() > 6) {
            risks.add(new PrescriptionRisk(RULE_ABNORMAL_FREQUENCY, RiskLevel.AMBER,
                    item.getDrugNameSnapshot() + " 每日 " + item.getFrequencyPerDay()
                            + " 次，超出常规频率（通常不超过 6 次）"));
        }
    }

    private static void checkDailyDose(PrescriptionItem item, DrugSafety drug,
                                       List<PrescriptionRisk> risks) {
        if (drug.strength() == null || drug.maxDailyDose() == null || item.getDays() <= 0) {
            return;
        }
        // 结构化剂量优先（单位必须与药品一致），否则退回「总量 ÷ 天数」估算
        BigDecimal daily = null;
        if (item.getSingleDose() != null && item.getFrequencyPerDay() != null
                && item.getDoseUnit() != null && drug.doseUnit() != null
                && item.getDoseUnit().equalsIgnoreCase(drug.doseUnit())) {
            daily = item.dailyDose();
        }
        boolean structured = daily != null;
        if (!structured) {
            BigDecimal total = drug.strength().multiply(BigDecimal.valueOf(item.getQuantity()));
            daily = total.divide(BigDecimal.valueOf(item.getDays()), 3, RoundingMode.HALF_UP);
        }
        if (daily.compareTo(drug.maxDailyDose()) > 0) {
            String basis = structured
                    ? "按每次剂量 × 每日次数为每日 "
                    : "共 " + item.getQuantity() + " 个最小单位、按 " + item.getDays() + " 天分摊为每日 ";
            risks.add(new PrescriptionRisk(RULE_DOSE_DAILY, RiskLevel.RED,
                    drug.drugName() + " " + basis + trim(daily) + unit(drug) + "，超过上限 "
                            + trim(drug.maxDailyDose()) + unit(drug)));
        }
    }

    private static void checkCourse(PrescriptionItem item, DrugSafety drug,
                                    List<PrescriptionRisk> risks) {
        if (drug.maxDays() == null || item.getDays() <= drug.maxDays()) {
            return;
        }
        risks.add(new PrescriptionRisk(RULE_DAYS, RiskLevel.AMBER,
                drug.drugName() + " 开 " + item.getDays() + " 天，超过建议疗程 " + drug.maxDays() + " 天"));
    }

    private static void checkAntibioticLevel(DrugSafety drug, List<PrescriptionRisk> risks) {
        String level = drug.antibioticLevel();
        if (level == null) {
            return;
        }
        if ("SPECIAL".equalsIgnoreCase(level)) {
            risks.add(new PrescriptionRisk(RULE_ONLINE_FORBIDDEN, RiskLevel.RED,
                    drug.drugName() + " 属于特殊使用级抗菌药，不允许线上开具"));
        } else if ("RESTRICTED".equalsIgnoreCase(level)) {
            risks.add(new PrescriptionRisk(RULE_ANTIBIOTIC, RiskLevel.AMBER,
                    drug.drugName() + " 属于限制使用级抗菌药，请核对使用指征"));
        }
    }

    private static void checkDuplicateComponent(List<PrescriptionItem> items,
                                                Map<Long, DrugSafety> drugs,
                                                List<PrescriptionRisk> risks) {
        if (drugs == null) {
            return;
        }
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        for (PrescriptionItem item : items) {
            DrugSafety drug = drugs.get(item.getDrugId());
            if (drug == null || drug.allergen() == null || drug.allergen().isBlank()) {
                continue;
            }
            grouped.computeIfAbsent(drug.allergen(), key -> new ArrayList<>()).add(drug.drugName());
        }
        grouped.forEach((allergen, names) -> {
            if (names.size() > 1) {
                risks.add(new PrescriptionRisk(RULE_DUPLICATE, RiskLevel.AMBER,
                        "重复用药：同属 " + allergen + " 的 " + String.join("、", names) + " 同时开入"));
            }
        });
    }

    private static void checkVariety(List<PrescriptionItem> items, List<PrescriptionRisk> risks) {
        if (items.size() >= Prescription.MAX_ITEMS) {
            risks.add(new PrescriptionRisk(RULE_VARIETY, RiskLevel.AMBER,
                    "已达单张处方品种上限 " + Prescription.MAX_ITEMS + " 种，请确认无遗漏或多余"));
        }
    }

    private static String trim(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String unit(DrugSafety drug) {
        return drug.doseUnit() == null ? "" : drug.doseUnit();
    }
}
