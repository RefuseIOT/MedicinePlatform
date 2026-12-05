package com.medicine.platform.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.medicine.platform.common.exception.BizException;

/**
 * 药品实体的价格、启停与版本测试。
 */
class DrugTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 10, 0);

    @Test
    void createStartsEnabledWithVersionZero() {
        Drug drug = drug();
        assertThat(drug.getStatus()).isEqualTo(DrugStatus.ENABLED);
        assertThat(drug.isEnabled()).isTrue();
        assertThat(drug.getVersion()).isZero();
    }

    @Test
    void changePriceRejectsNegativeValue() {
        Drug drug = drug();
        BizException exception = catchThrowableOfType(
                () -> drug.changePrice(new BigDecimal("-0.01"), 0, NOW), BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void changePriceIncrementsVersion() {
        Drug drug = drug();
        drug.changePrice(new BigDecimal("12.34"), 0, NOW.plusMinutes(1));
        assertThat(drug.getUnitPrice()).isEqualByComparingTo("12.34");
        assertThat(drug.getVersion()).isEqualTo(1);
    }

    @Test
    void updateCatalogWithBlankSpecificationDoesNotMutateAggregate() {
        Drug drug = drug();

        BizException exception = catchThrowableOfType(
                () -> drug.updateCatalog("新名称", " ", true, 0, NOW.plusMinutes(1)),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40002);
        assertThat(drug.getName()).isEqualTo("阿莫西林胶囊");
        assertThat(drug.getSpecification()).isEqualTo("0.25g×24粒");
        assertThat(drug.getVersion()).isZero();
        assertThat(drug.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void updateCatalogIncrementsVersion() {
        Drug drug = drug();

        drug.updateCatalog("阿莫西林分散片", "0.25g×12片", false, 0, NOW.plusMinutes(1));

        assertThat(drug.getName()).isEqualTo("阿莫西林分散片");
        assertThat(drug.getSpecification()).isEqualTo("0.25g×12片");
        assertThat(drug.isPrescriptionRequired()).isFalse();
        assertThat(drug.getVersion()).isEqualTo(1);
    }

    @Test
    void disabledDrugCannotBePrescribed() {
        Drug drug = drug();
        drug.changeStatus(DrugStatus.DISABLED, 0, NOW.plusMinutes(1));
        BizException exception = catchThrowableOfType(drug::assertEnabled, BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void staleVersionIsRejected() {
        Drug drug = drug();
        BizException exception = catchThrowableOfType(
                () -> drug.changePrice(new BigDecimal("12.00"), 1, NOW), BizException.class);
        assertThat(exception.getCode()).isEqualTo(40902);
    }

    private Drug drug() {
        return Drug.create("DRUG001", "阿莫西林胶囊", "0.25g×24粒",
                new BigDecimal("18.50"), true, NOW);
    }
}
