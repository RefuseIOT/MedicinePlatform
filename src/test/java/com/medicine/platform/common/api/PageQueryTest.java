package com.medicine.platform.common.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 分页参数钳制测试：负数/零/超大值都不应产生非法 SQL。
 */
class PageQueryTest {

    @Test
    void keepsValidValues() {
        PageQuery query = PageQuery.of(2, 20);

        assertThat(query.page()).isEqualTo(2);
        assertThat(query.size()).isEqualTo(20);
        assertThat(query.offset()).isEqualTo(20L);
    }

    @Test
    void clampsNonPositivePageToOne() {
        assertThat(PageQuery.of(0, 20).page()).isEqualTo(1);
        assertThat(PageQuery.of(-5, 20).page()).isEqualTo(1);
        assertThat(PageQuery.of(0, 20).offset()).isZero();
    }

    @Test
    void clampsSizeIntoRange() {
        assertThat(PageQuery.of(1, 0).size()).isEqualTo(1);
        assertThat(PageQuery.of(1, -1).size()).isEqualTo(1);
        assertThat(PageQuery.of(1, 1000).size()).isEqualTo(PageQuery.MAX_SIZE);
    }

    @Test
    void offsetNeverOverflowsToNegative() {
        PageQuery query = PageQuery.of(Integer.MAX_VALUE, PageQuery.MAX_SIZE);

        assertThat(query.offset()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void totalIsCappedInsteadOfOverflowing() {
        PageQuery query = PageQuery.of(1, 20);

        assertThat(query.total(5L)).isEqualTo(5);
        assertThat(query.total(Long.MAX_VALUE)).isEqualTo(Integer.MAX_VALUE);
    }
}
