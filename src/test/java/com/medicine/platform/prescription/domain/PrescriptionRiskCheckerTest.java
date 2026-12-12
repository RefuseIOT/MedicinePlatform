package com.medicine.platform.prescription.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 机器预审规则单测：每条规则一组正反例，避免「改了阈值没人发现」。
 */
class PrescriptionRiskCheckerTest {

    private static DrugSafety amoxicillin(BigDecimal maxDaily, Integer maxDays, String level) {
        return new DrugSafety(1L, "阿莫西林胶囊", new BigDecimal("0.25"), "g", maxDaily, maxDays,
                "PENICILLIN", level);
    }

    private static PrescriptionItem item(long drugId, int quantity, int days) {
        return PrescriptionItem.reconstitute(null, drugId, "阿莫西林胶囊", "0.25g×24粒",
                new BigDecimal("18.50"), quantity, "每日 3 次，每次 1 粒", days, 1);
    }

    @Test
    @DisplayName("每日分摊剂量超过上限 → 红线")
    void flagsDailyDoseExceeded() {
        DrugSafety drug = amoxicillin(new BigDecimal("1.500"), 7, "NONE");
        // 21 粒 / 3 天 = 每日 1.75 g，超过 1.5 g
        List<PrescriptionRisk> risks = PrescriptionRiskChecker.check(
                List.of(item(1L, 21, 3)), Map.of(1L, drug));

        assertThat(risks).anyMatch(risk -> risk.code().equals(PrescriptionRiskChecker.RULE_DOSE_DAILY)
                && risk.level() == RiskLevel.RED);
        assertThat(risks.get(0).message()).contains("1.75").contains("1.5");
    }

    @Test
    @DisplayName("结构化剂量优先：每次 0.5g × 每日 4 次 = 2g，超过上限 1.5g")
    void usesStructuredDoseWhenPresent() {
        DrugSafety drug = amoxicillin(new BigDecimal("1.500"), 7, "NONE");
        PrescriptionItem structured = PrescriptionItem.reconstitute(null, 1L, "阿莫西林胶囊",
                "0.25g×24粒", new BigDecimal("18.50"), 24, "每次 2 粒，每日 4 次", 3, 1,
                new BigDecimal("0.500"), "g", 4);

        List<PrescriptionRisk> risks = PrescriptionRiskChecker.check(
                List.of(structured), Map.of(1L, drug));

        assertThat(risks).anyMatch(risk -> risk.code().equals(PrescriptionRiskChecker.RULE_DOSE_DAILY));
        assertThat(risks).anyMatch(risk -> risk.message().contains("每次剂量"));
    }

    @Test
    @DisplayName("剂量单位与药品不一致时回退到总量估算，不误判")
    void fallsBackWhenUnitMismatch() {
        DrugSafety drug = amoxicillin(new BigDecimal("1.500"), 7, "NONE");
        PrescriptionItem mgItem = PrescriptionItem.reconstitute(null, 1L, "阿莫西林胶囊",
                "0.25g×24粒", new BigDecimal("18.50"), 3, "每次 500mg，每日 3 次", 3, 1,
                new BigDecimal("500"), "mg", 3);

        // 3 粒 / 3 天 × 0.25g = 0.25g/日，不超限；结构化字段因单位不一致被忽略
        assertThat(PrescriptionRiskChecker.check(List.of(mgItem), Map.of(1L, drug))).isEmpty();
    }

    @Test
    @DisplayName("数量 992 即使没有药品安全参数也提示疑似多输 0")
    void flagsAbnormalQuantityWithoutDrugSafety() {
        List<PrescriptionRisk> risks = PrescriptionRiskChecker.check(
                List.of(item(1L, 992, 1)), Map.of());

        assertThat(risks).anyMatch(risk -> risk.code().equals(PrescriptionRiskChecker.RULE_ABNORMAL_QUANTITY)
                && risk.level() == RiskLevel.AMBER);
        assertThat(risks.get(0).message()).contains("992").contains("99");
    }

    @Test
    @DisplayName("剂量在限内不报")
    void passesWhenDoseWithinLimit() {
        DrugSafety drug = amoxicillin(new BigDecimal("1.500"), 7, "NONE");

        assertThat(PrescriptionRiskChecker.check(List.of(item(1L, 9, 3)), Map.of(1L, drug)))
                .isEmpty();
    }

    @Test
    @DisplayName("用药天数超过建议疗程 → 提示")
    void flagsCourseExceeded() {
        DrugSafety drug = amoxicillin(new BigDecimal("1.500"), 7, "NONE");

        List<PrescriptionRisk> risks = PrescriptionRiskChecker.check(
                List.of(item(1L, 9, 10)), Map.of(1L, drug));

        assertThat(risks).anyMatch(risk -> risk.code().equals(PrescriptionRiskChecker.RULE_DAYS)
                && risk.level() == RiskLevel.AMBER);
    }

    @Test
    @DisplayName("同成分两种药同时开入 → 重复用药提示")
    void flagsDuplicateComponent() {
        DrugSafety a = amoxicillin(new BigDecimal("1.500"), 7, "NONE");
        DrugSafety b = new DrugSafety(2L, "阿莫西林克拉维酸钾片", new BigDecimal("0.457"), "g",
                new BigDecimal("1.500"), 7, "PENICILLIN", "NONE");

        List<PrescriptionRisk> risks = PrescriptionRiskChecker.check(
                List.of(item(1L, 3, 3), item(2L, 3, 3)), Map.of(1L, a, 2L, b));

        assertThat(risks).anyMatch(risk -> risk.code().equals(PrescriptionRiskChecker.RULE_DUPLICATE));
    }

    @Test
    @DisplayName("特殊使用级抗菌药禁止线上开具 → 红线")
    void flagsSpecialAntibiotic() {
        DrugSafety drug = amoxicillin(new BigDecimal("1.500"), 7, "SPECIAL");

        List<PrescriptionRisk> risks = PrescriptionRiskChecker.check(
                List.of(item(1L, 3, 3)), Map.of(1L, drug));

        assertThat(risks).anyMatch(risk -> risk.code().equals(PrescriptionRiskChecker.RULE_ONLINE_FORBIDDEN)
                && risk.level() == RiskLevel.RED);
        assertThat(PrescriptionRiskChecker.hasRed(risks)).isTrue();
    }

    @Test
    @DisplayName("限制使用级抗菌药只提示，不阻断")
    void restrictedAntibioticOnlyWarns() {
        DrugSafety drug = amoxicillin(new BigDecimal("1.500"), 7, "RESTRICTED");

        List<PrescriptionRisk> risks = PrescriptionRiskChecker.check(
                List.of(item(1L, 3, 3)), Map.of(1L, drug));

        assertThat(risks).anyMatch(risk -> risk.code().equals(PrescriptionRiskChecker.RULE_ANTIBIOTIC)
                && risk.level() == RiskLevel.AMBER);
        assertThat(PrescriptionRiskChecker.hasRed(risks)).isFalse();
    }

    @Test
    @DisplayName("药品没有安全字段时跳过校验，不产生假风险")
    void skipsWhenDrugSafetyMissing() {
        assertThat(PrescriptionRiskChecker.check(List.of(item(1L, 21, 3)), Map.of())).isEmpty();
    }
}
