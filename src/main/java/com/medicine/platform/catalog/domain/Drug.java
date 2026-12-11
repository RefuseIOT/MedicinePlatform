package com.medicine.platform.catalog.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.domain.DomainAssert;
import com.medicine.platform.common.exception.BizException;

import lombok.Getter;

/**
 * 药品目录实体。药品不扣库存；停用只影响“能否开入新处方”，不影响历史处方。
 */
@Getter
public class Drug {

    private Long id;
    private String code;
    private String name;
    private String specification;
    private BigDecimal unitPrice;
    private boolean prescriptionRequired;
    private DrugStatus status;
    private int version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** 每个最小单位（粒/片/袋）的含量，与 doseUnit 同单位；由 S4 安全参数维护，可空。 */
    private BigDecimal strength;
    /** 计量单位：g / mg / ml；可空。 */
    private String doseUnit;

    private Drug() {
    }

    public static Drug create(String code, String name, String specification, BigDecimal unitPrice,
                              boolean prescriptionRequired, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        Drug drug = new Drug();
        drug.code = DomainAssert.text(code, "药品编码", 1, 50);
        drug.name = DomainAssert.text(name, "药品名称", 1, 100);
        drug.specification = DomainAssert.text(specification, "药品规格", 1, 100);
        drug.unitPrice = DomainAssert.money(unitPrice, "药品单价");
        drug.prescriptionRequired = prescriptionRequired;
        drug.status = DrugStatus.ENABLED;
        drug.version = 0;
        drug.createdAt = now;
        drug.updatedAt = now;
        return drug;
    }

    public static Drug reconstitute(Long id, String code, String name, String specification,
                                    BigDecimal unitPrice, boolean prescriptionRequired,
                                    DrugStatus status, int version, LocalDateTime createdAt,
                                    LocalDateTime updatedAt) {
        return reconstitute(id, code, name, specification, unitPrice, prescriptionRequired, status,
                version, createdAt, updatedAt, null, null);
    }

    /**
     * 从数据库重建聚合，并带上 S4 安全参数里的含量与计量单位。
     */
    public static Drug reconstitute(Long id, String code, String name, String specification,
                                    BigDecimal unitPrice, boolean prescriptionRequired,
                                    DrugStatus status, int version, LocalDateTime createdAt,
                                    LocalDateTime updatedAt, BigDecimal strength, String doseUnit) {
        Drug drug = new Drug();
        drug.id = id;
        drug.code = code;
        drug.name = name;
        drug.specification = specification;
        drug.unitPrice = unitPrice;
        drug.prescriptionRequired = prescriptionRequired;
        drug.status = status;
        drug.version = version;
        drug.createdAt = createdAt;
        drug.updatedAt = updatedAt;
        drug.strength = strength;
        drug.doseUnit = doseUnit;
        return drug;
    }

    public boolean isEnabled() {
        return status == DrugStatus.ENABLED;
    }

    /**
     * 开方前校验：停用药品不能加入新处方。
     */
    public void assertEnabled() {
        if (!isEnabled()) {
            throw DomainAssert.invalid("药品「" + name + "」已停用，不能开入新处方");
        }
    }

    /**
     * 调价：历史处方保存的是单价快照，不受影响。
     */
    public void changePrice(BigDecimal newPrice, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertVersion(expectedVersion);
        this.unitPrice = DomainAssert.money(newPrice, "药品单价");
        touch(now);
    }

    public void updateCatalog(String name, String specification, boolean prescriptionRequired,
                              int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertVersion(expectedVersion);
        // 先校验再赋值，避免名称已改、规格校验失败时留下半更新。
        String normalizedName = DomainAssert.text(name, "药品名称", 1, 100);
        String normalizedSpecification = DomainAssert.text(specification, "药品规格", 1, 100);

        this.name = normalizedName;
        this.specification = normalizedSpecification;
        this.prescriptionRequired = prescriptionRequired;
        touch(now);
    }

    public void changeStatus(DrugStatus newStatus, int expectedVersion, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        assertVersion(expectedVersion);
        this.status = Objects.requireNonNull(newStatus, "newStatus");
        touch(now);
    }

    private void touch(LocalDateTime now) {
        this.updatedAt = Objects.requireNonNull(now, "now");
        this.version++;
    }

    private void assertVersion(int expectedVersion) {
        if (version != expectedVersion) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("currentVersion", version);
            data.put("expectedVersion", expectedVersion);
            throw new BizException(ErrorCode.VERSION_CONFLICT.getCode(),
                    "药品信息已被修改，请刷新后重试", data);
        }
    }
}
