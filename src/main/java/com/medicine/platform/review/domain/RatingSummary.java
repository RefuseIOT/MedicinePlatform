package com.medicine.platform.review.domain;

import java.math.BigDecimal;

/**
 * 医生评价汇总：平均分与可见评价数。
 *
 * @param average 平均分，保留两位小数；无评价时为 0.00
 * @param count   可见评价数
 */
public record RatingSummary(BigDecimal average, long count) {

    public static RatingSummary empty() {
        return new RatingSummary(new BigDecimal("0.00"), 0);
    }
}
