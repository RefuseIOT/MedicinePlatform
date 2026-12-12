package com.medicine.platform.review.interfaces.dto;

import java.math.BigDecimal;

import com.medicine.platform.review.domain.RatingSummary;

/**
 * 医生评分汇总视图对象。average 由全局 Jackson 配置序列化为字符串。
 */
public record DoctorRatingVO(Long doctorId, BigDecimal average, long count) {

    public static DoctorRatingVO from(Long doctorId, RatingSummary summary) {
        return new DoctorRatingVO(doctorId, summary.average(), summary.count());
    }
}
