package com.medicine.platform.prescription.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 结构化剂量换算：把「单次剂量 + 剂量单位」折算成药品最小单位数（粒/片/袋/支），
 * 再乘以每日次数与天数得到处方总量。
 *
 * <p>为什么需要这层换算：处方的 {@code quantity} 与金额都以「药品最小单位」计价，
 * 而医生可以按克、毫克或粒填写单次剂量。如果直接把 500 mg 当成 500 个最小单位，
 * 总量与金额会放大 1000 倍；单位切换后金额就“对不上”了。这里统一折算到最小单位，
 * 保证 0.5 g、500 mg、2 粒（0.25 g/粒）得到同一个总量和同一笔金额。</p>
 *
 * <p>药品没有维护含量（strength）时无法做质量↔最小单位换算，退化为按数值 1:1 处理，
 * 保持历史行为；医生仍可手工调整数量。</p>
 */
public final class DoseCalculator {

    /** 质量单位 → 克 的换算系数。 */
    private static final Map<String, BigDecimal> MASS_TO_GRAM = Map.of(
            "g", BigDecimal.ONE,
            "mg", new BigDecimal("0.001"),
            "ug", new BigDecimal("0.000001"));

    /** 按“个”计的最小单位；与质量单位互斥。 */
    private static final Set<String> COUNT_UNITS = Set.of("粒", "片", "袋", "支", "丸", "滴", "贴", "瓶");

    private DoseCalculator() {
    }

    /**
     * 单位归一化：兼容中英文与常见写法（克/g、毫克/mg、微克/μg/ug/mcg、毫升/ml）。
     *
     * @return 归一化后的单位；空值返回 {@code null}，未知单位原样返回
     */
    public static String normalizeUnit(String unit) {
        if (unit == null || unit.isBlank()) {
            return null;
        }
        String value = unit.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "克", "g", "gram" -> "g";
            case "毫克", "mg" -> "mg";
            case "微克", "μg", "ug", "mcg" -> "ug";
            case "毫升", "ml" -> "ml";
            default -> unit.trim();
        };
    }

    public static boolean isMassUnit(String unit) {
        String normalized = normalizeUnit(unit);
        return normalized != null && MASS_TO_GRAM.containsKey(normalized);
    }

    public static boolean isCountUnit(String unit) {
        return unit != null && COUNT_UNITS.contains(unit.trim());
    }

    /**
     * 单次剂量折算为「药品最小单位数」。
     *
     * @param singleDose   单次剂量，必须大于 0
     * @param doseUnit     医生选择的剂量单位
     * @param strength     每个最小单位的含量（可为空；与 strengthUnit 同单位）
     * @param strengthUnit 药品含量的计量单位（drug.dose_unit）
     * @return 每次相当于多少个最小单位；无法判断时返回 {@code null}
     */
    public static BigDecimal unitsPerDose(BigDecimal singleDose, String doseUnit,
                                          BigDecimal strength, String strengthUnit) {
        if (singleDose == null || singleDose.signum() <= 0) {
            return null;
        }
        String unit = normalizeUnit(doseUnit);
        if (unit == null) {
            return null;
        }
        if (isCountUnit(unit)) {
            // 医生直接按最小单位填写（每次 2 粒）
            return singleDose;
        }
        if (isMassUnit(unit)) {
            BigDecimal doseGram = singleDose.multiply(MASS_TO_GRAM.get(unit));
            BigDecimal strengthGram = toGram(strength, strengthUnit);
            if (strengthGram != null && strengthGram.signum() > 0) {
                return doseGram.divide(strengthGram, 6, RoundingMode.HALF_UP);
            }
            // 没有含量：只能把克数当成最小单位数，保持历史行为
            return doseGram;
        }
        if ("ml".equals(unit)) {
            BigDecimal volumePerUnit = "ml".equals(normalizeUnit(strengthUnit)) ? strength : null;
            if (volumePerUnit != null && volumePerUnit.signum() > 0) {
                return singleDose.divide(volumePerUnit, 6, RoundingMode.HALF_UP);
            }
            return singleDose;
        }
        // 未知单位：按 1:1 处理，交由人工核对
        return singleDose;
    }

    /**
     * 按单次用量 × 每日次数 × 天数计算总量，向上取整到最小单位。
     *
     * @return 总量；参数不完整时返回 0（调用方应回退到手工填写的数量）
     */
    public static int quantity(BigDecimal unitsPerDose, int frequencyPerDay, int days) {
        if (unitsPerDose == null || unitsPerDose.signum() <= 0
                || frequencyPerDay <= 0 || days <= 0) {
            return 0;
        }
        BigDecimal total = unitsPerDose
                .multiply(BigDecimal.valueOf(frequencyPerDay))
                .multiply(BigDecimal.valueOf(days))
                .setScale(0, RoundingMode.CEILING);
        if (total.compareTo(BigDecimal.valueOf(PrescriptionItem.MAX_QUANTITY)) > 0) {
            return PrescriptionItem.MAX_QUANTITY + 1;
        }
        return Math.max(PrescriptionItem.MIN_QUANTITY, total.intValue());
    }

    private static BigDecimal toGram(BigDecimal value, String unit) {
        String normalized = normalizeUnit(unit);
        if (value == null || normalized == null) {
            return null;
        }
        BigDecimal factor = MASS_TO_GRAM.get(normalized);
        return factor == null ? null : value.multiply(factor);
    }
}
