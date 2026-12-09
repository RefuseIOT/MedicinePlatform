package com.medicine.platform.review.infrastructure;

import java.math.BigDecimal;

import lombok.Getter;
import lombok.Setter;

/**
 * 医生评分聚合查询行。
 */
@Getter
@Setter
public class RatingSummaryRow {

    private Long doctorId;
    private BigDecimal average;
    private long reviewCount;
}
