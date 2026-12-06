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

    private Long id;
    private Long drugId;
    private String drugNameSnapshot;
    private String specificationSnapshot;
    private BigDecimal unitPriceSnapshot;
    private int quantity;
    private String dosage;
    private int days;
    private int sortNo;

    private PrescriptionItem() {
    }

    public static PrescriptionItem create(Long drugId, String drugNameSnapshot,
                                          String specificationSnapshot, BigDecimal unitPriceSnapshot,
                                          int quantity, String dosage, int days, int sortNo) {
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
        return item;
    }

    public static PrescriptionItem reconstitute(Long id, Long drugId, String drugNameSnapshot,
                                                String specificationSnapshot, BigDecimal unitPriceSnapshot,
                                                int quantity, String dosage, int days, int sortNo) {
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
        return item;
    }

    /**
     * 小计 = 单价快照 × 数量，四舍五入到分。
     */
    public BigDecimal subtotal() {
        return unitPriceSnapshot.multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);
    }
}
