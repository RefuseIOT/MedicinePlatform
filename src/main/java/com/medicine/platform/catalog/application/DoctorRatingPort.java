package com.medicine.platform.catalog.application;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/**
 * 医生评分查询端口（catalog 依赖倒置）。
 *
 * <p>医生目录只负责展示，不拥有评价表；由 review 模块的 infrastructure 实现并注入。</p>
 */
public interface DoctorRatingPort {

    /**
     * 批量查询医生评分，避免医生目录 N+1。
     */
    Map<Long, DoctorRating> summarize(Collection<Long> doctorIds);

    /**
     * 单个医生的评分摘要。
     */
    record DoctorRating(BigDecimal average, long count) {

        public static DoctorRating empty() {
            return new DoctorRating(new BigDecimal("0.00"), 0);
        }
    }
}
