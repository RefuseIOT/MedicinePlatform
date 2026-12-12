package com.medicine.platform.review.infrastructure;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import com.medicine.platform.catalog.application.DoctorRatingPort;
import com.medicine.platform.review.domain.DoctorReviewRepository;
import com.medicine.platform.review.domain.RatingSummary;

import org.springframework.stereotype.Repository;

/**
 * 医生评分端口实现：把 review 模块的评分汇总提供给 catalog 目录展示。
 */
@Repository
public class DoctorRatingPortImpl implements DoctorRatingPort {

    private final DoctorReviewRepository reviewRepository;

    public DoctorRatingPortImpl(DoctorReviewRepository reviewRepository) {
        this.reviewRepository = reviewRepository;
    }

    @Override
    public Map<Long, DoctorRating> summarize(Collection<Long> doctorIds) {
        Map<Long, DoctorRating> result = new LinkedHashMap<>();
        reviewRepository.summarizeAll(doctorIds).forEach((doctorId, summary) ->
                result.put(doctorId, toRating(summary)));
        return result;
    }

    private DoctorRating toRating(RatingSummary summary) {
        return new DoctorRating(summary.average(), summary.count());
    }
}
