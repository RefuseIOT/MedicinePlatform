package com.medicine.platform.prescription.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.medicine.platform.common.exception.BizException;

/**
 * 处方明细的边界值与小计测试。
 */
class PrescriptionItemTest {

    private static final BigDecimal PRICE = new BigDecimal("18.50");

    @Test
    void subtotalMultipliesPriceByQuantity() {
        PrescriptionItem item = PrescriptionItem.create(1L, "阿莫西林胶囊", "0.25g×24粒",
                PRICE, 3, "每日 3 次，每次 1 粒", 3, 1);
        assertThat(item.subtotal()).isEqualByComparingTo("55.50");
    }

    @Test
    void quantityMustBeWithinRange() {
        assertCode(catchThrowableOfType(() -> item(0, 3, "每日 3 次"), BizException.class), 40002);
        assertCode(catchThrowableOfType(() -> item(1000, 3, "每日 3 次"), BizException.class), 40002);
    }

    @Test
    void daysMustBeWithinRange() {
        assertCode(catchThrowableOfType(() -> item(1, 0, "每日 3 次"), BizException.class), 40002);
        assertCode(catchThrowableOfType(() -> item(1, 31, "每日 3 次"), BizException.class), 40002);
    }

    @Test
    void dosageMustNotBeBlank() {
        assertCode(catchThrowableOfType(() -> item(1, 3, "  "), BizException.class), 40002);
    }

    @Test
    void priceMustBeNonNegativeAndAtMostTwoDecimals() {
        assertCode(catchThrowableOfType(() -> PrescriptionItem.create(1L, "药", "规格",
                new BigDecimal("-1.00"), 1, "每日 1 次", 1, 1), BizException.class), 40002);
        assertCode(catchThrowableOfType(() -> PrescriptionItem.create(1L, "药", "规格",
                new BigDecimal("1.234"), 1, "每日 1 次", 1, 1), BizException.class), 40002);
    }

    @Test
    void sortNoMustBePositive() {
        assertCode(catchThrowableOfType(() -> PrescriptionItem.create(1L, "药", "规格",
                PRICE, 1, "每日 1 次", 1, 0), BizException.class), 40002);
    }

    private PrescriptionItem item(int quantity, int days, String dosage) {
        return PrescriptionItem.create(1L, "阿莫西林胶囊", "0.25g×24粒",
                PRICE, quantity, dosage, days, 1);
    }

    private void assertCode(Throwable throwable, int code) {
        assertThat(throwable).isInstanceOf(BizException.class);
        assertThat(((BizException) throwable).getCode()).isEqualTo(code);
    }
}
