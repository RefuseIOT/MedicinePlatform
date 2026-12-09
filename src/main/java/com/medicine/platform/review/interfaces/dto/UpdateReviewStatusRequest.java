package com.medicine.platform.review.interfaces.dto;

import com.medicine.platform.review.domain.ReviewStatus;

import jakarta.validation.constraints.NotNull;

/**
 * 管理员隐藏/恢复评价请求体。
 */
public record UpdateReviewStatusRequest(
        @NotNull(message = "状态不能为空") ReviewStatus status) {
}
