package com.medicine.platform.prescription.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.medicine.platform.common.domain.DomainAssert;

import lombok.Getter;

/**
 * 处方明细（处方聚合内的实体）。
 *
 * <p>保存药品名称、规格、单价的<b>快照</b>：药品后续调价或停用，不影响历史处方的展示与金额。
 * 明细一旦随处方提交，就不允许直接修改；需要改方时由医生整单编辑后重新提交。</p>
 *
 * <p>用法用量有两套表达：{@code dosage} 是给人看的自由文本（历史数据与展示都用它），
 * {@code singleDose + doseUnit + frequencyPerDay} 是结构化剂量，机器预审优先用它算每日剂量，
 * 缺失时回退到「总量 ÷ 天数」的估算。两者都在时以结构化字段为准。</p>
 */
@Getter
public class PrescriptionItem {

    public static final int MIN_QUANTITY = 1;
    public static final int MAX_QUANTITY = 999;
    public static final int MIN_DAYS = 1;
    public static final int MAX_DAYS = 30;
    public static final int MAX_DOSAGE_LENGTH = 255;
    public static final int MAX_NAME_LENGTH = 100;
    public static final int MAX_SPECIFICATION_LENGTH = 100;
    public static final int MIN_FREQUENCY = 1;
    public static final int MAX_FREQUENCY = 6;
    public static final int MAX_DOSE_UNIT_LENGTH = 10;

    private Long id;
    private Long drugId;
    private String drugNameSnapshot;
    private String specificationSnapshot;
    private BigDecimal unitPriceSnapshot;
    private int quantity;
    private String dosage;
    private int days;
    private int sortNo;

    /** 单次剂量（与 doseUnit 同单位），可空。 */
    private BigDecimal singleDose;
    /** 剂量单位：g / mg / ml，可空。 */
    private String doseUnit;
    /** 每日给药次数，可空。 */
    private Integer frequencyPerDay;

    private PrescriptionItem() {
    }

    public static PrescriptionItem create(Long drugId, String drugNameSnapshot,
                                          String specificationSnapshot, BigDecimal unitPriceSnapshot,
                                          int quantity, String dosage, int days, int sortNo) {
        return create(drugId, drugNameSnapshot, specificationSnapshot, unitPriceSnapshot,
                quantity, dosage, days, sortNo, null, null, null);
    }

    public static PrescriptionItem create(Long drugId, String drugNameSnapshot,
                                          String specificationSnapshot, BigDecimal unitPriceSnapshot,
                                          int quantity, String dosage, int days, int sortNo,
                                          BigDecimal singleDose, String doseUnit, Integer frequencyPerDay) {
        DomainAssert.positive(drugId, "药品");
        DomainAssert.range(quantity, MIN_QUANTITY, MAX_QUANTITY, "数量");
        DomainAssert.range(days, MIN_DAYS, MAX_DAYS, "用药天数");
        DomainAssert.isTrue(sortNo >= 1, "明细排序号必须大于等于 1");

        PrescriptionItem item = new PrescriptionItem();
        item.drugId = drugId;
        item.drugNameSnapshot = DomainAssert.text(drugNameSnapshot, "药品名称", 1, MAX_NAME_LENGTH);
        item.specificationSnapshot = DomainAssert.text(specificationSnapshot, "药品规格", 1,
                MAX_SPECIFICATION_LENGTH);
        item.unitPriceSnapshot = DomainAssert.money(unitPriceSnapshot, "药品单价");
        item.quantity = quantity;
        item.dosage = DomainAssert.text(dosage, "用法用量", 1, MAX_DOSAGE_LENGTH);
        item.days = days;
        item.sortNo = sortNo;
        item.singleDose = normalizeDose(singleDose);
        item.doseUnit = normalizeUnit(doseUnit);
        item.frequencyPerDay = normalizeFrequency(frequencyPerDay);
        return item;
    }

    public static PrescriptionItem reconstitute(Long id, Long drugId, String drugNameSnapshot,
                                                String specificationSnapshot, BigDecimal unitPriceSnapshot,
                                                int quantity, String dosage, int days, int sortNo) {
        return reconstitute(id, drugId, drugNameSnapshot, specificationSnapshot, unitPriceSnapshot,
                quantity, dosage, days, sortNo, null, null, null);
    }

    public static PrescriptionItem reconstitute(Long id, Long drugId, String drugNameSnapshot,
                                                String specificationSnapshot, BigDecimal unitPriceSnapshot,
                                                int quantity, String dosage, int days, int sortNo,
                                                BigDecimal singleDose, String doseUnit,
                                                Integer frequencyPerDay) {
        PrescriptionItem item = new PrescriptionItem();
        item.id = id;
        item.drugId = drugId;
        item.drugNameSnapshot = drugNameSnapshot;
        item.specificationSnapshot = specificationSnapshot;
        item.unitPriceSnapshot = unitPriceSnapshot;
        item.quantity = quantity;
        item.dosage = dosage;
        item.days = days;
        item.sortNo = sortNo;
        item.singleDose = singleDose;
        item.doseUnit = doseUnit;
        item.frequencyPerDay = frequencyPerDay;
        return item;
    }

    /**
     * 结构化剂量下的每日剂量；缺字段时返回 {@code null}，由预审回退到估算。
     */
    public BigDecimal dailyDose() {
        if (singleDose == null || frequencyPerDay == null) {
            return null;
        }
        return singleDose.multiply(BigDecimal.valueOf(frequencyPerDay));
    }

    /**
     * 小计 = 单价快照 × 数量，四舍五入到分。
     */
    public BigDecimal subtotal() {
        return unitPriceSnapshot.multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal normalizeDose(BigDecimal singleDose) {
        if (singleDose == null) {
            return null;
        }
        DomainAssert.isTrue(singleDose.signum() > 0, "单次剂量必须大于 0");
        DomainAssert.isTrue(singleDose.scale() <= 3 || singleDose.stripTrailingZeros().scale() <= 3,
                "单次剂量最多保留 3 位小数");
        return singleDose;
    }

    private static String normalizeUnit(String doseUnit) {
        if (doseUnit == null || doseUnit.isBlank()) {
            return null;
        }
        return DomainAssert.text(doseUnit, "剂量单位", 1, MAX_DOSE_UNIT_LENGTH);
    }

    private static Integer normalizeFrequency(Integer frequencyPerDay) {
        if (frequencyPerDay == null) {
            return null;
        }
        DomainAssert.range(frequencyPerDay, MIN_FREQUENCY, MAX_FREQUENCY, "每日次数");
        return frequencyPerDay;
    }
}
