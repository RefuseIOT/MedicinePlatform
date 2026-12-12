package com.medicine.platform.review.interfaces.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.medicine.platform.review.domain.DoctorReview;
import com.medicine.platform.review.domain.ReviewStatus;

/**
 * 医生评价视图对象。不返回患者姓名/手机号；anonymous 只影响展示文案。
 */
public record DoctorReviewVO(Long id, Long orderId, Long doctorId, int rating,
                             Map<String, Integer> dimensions, List<String> tags,
                             String comment, boolean anonymous, ReviewStatus status,
                             LocalDateTime createdAt) {

    public static DoctorReviewVO from(DoctorReview review) {
        return new DoctorReviewVO(
                review.getId(),
                review.getOrderId(),
                review.getDoctorId(),
                review.getRating(),
                review.getDimensions(),
                review.getTags(),
                review.getComment(),
                review.isAnonymous(),
                review.getStatus(),
                review.getCreatedAt());
    }
}
