package com.medicine.platform.prescription.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 结构化剂量换算：单位切换不能改变等价的剂量，金额随最小单位数稳定。
 */
class DoseCalculatorTest {

    @Test
    @DisplayName("克剂量按药品含量折算成最小单位数")
    void gramDoseConvertsToMinimumUnits() {
        BigDecimal perDose = DoseCalculator.unitsPerDose(new BigDecimal("0.5"), "g",
                new BigDecimal("0.25"), "g");

        assertThat(perDose).isEqualByComparingTo("2");
        assertThat(DoseCalculator.quantity(perDose, 3, 3)).isEqualTo(18);
    }

    @Test
    @DisplayName("毫克与克表达同一剂量时得到相同的总量")
    void milligramAndGramProduceSameQuantity() {
        BigDecimal fromGram = DoseCalculator.unitsPerDose(new BigDecimal("0.5"), "g",
                new BigDecimal("0.25"), "g");
        BigDecimal fromMilligram = DoseCalculator.unitsPerDose(new BigDecimal("500"), "mg",
                new BigDecimal("0.25"), "g");

        assertThat(DoseCalculator.quantity(fromMilligram, 3, 3))
                .isEqualTo(DoseCalculator.quantity(fromGram, 3, 3));
    }

    @Test
    @DisplayName("按粒填写时直接作为最小单位数")
    void countUnitIsUsedAsIs() {
        BigDecimal perDose = DoseCalculator.unitsPerDose(new BigDecimal("2"), "粒",
                new BigDecimal("0.25"), "g");

        assertThat(perDose).isEqualByComparingTo("2");
        assertThat(DoseCalculator.quantity(perDose, 3, 3)).isEqualTo(18);
    }

    @Test
    @DisplayName("缺含量时无法换算，由应用层保留手填量")
    void missingStrengthLeavesQuantityToCaller() {
        BigDecimal perDose = DoseCalculator.unitsPerDose(new BigDecimal("0.5"), "g", null, null);

        assertThat(perDose).isNull();
        assertThat(DoseCalculator.unitsPerDose(new BigDecimal("500"), "mg", null, null)).isNull();
        assertThat(DoseCalculator.unitsPerDose(BigDecimal.ONE, "ml", null, null)).isNull();
    }

    @Test
    @DisplayName("总量超过 999 个最小单位时返回哨兵值，由应用层提示调整")
    void quantityAboveLimitIsReported() {
        assertThat(DoseCalculator.quantity(new BigDecimal("20"), 3, 30))
                .isEqualTo(PrescriptionItem.MAX_QUANTITY + 1);
    }

    @Test
    @DisplayName("单位归一化兼容中英文写法")
    void unitAliasesAreNormalized() {
        assertThat(DoseCalculator.normalizeUnit("克")).isEqualTo("g");
        assertThat(DoseCalculator.normalizeUnit("mg")).isEqualTo("mg");
        assertThat(DoseCalculator.normalizeUnit("μg")).isEqualTo("ug");
        assertThat(DoseCalculator.normalizeUnit("ug")).isEqualTo("ug");
        assertThat(DoseCalculator.normalizeUnit("毫升")).isEqualTo("ml");
        assertThat(DoseCalculator.normalizeUnit("粒")).isEqualTo("粒");
    }
}
