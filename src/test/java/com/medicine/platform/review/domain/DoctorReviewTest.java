package com.medicine.platform.review.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.medicine.platform.common.exception.BizException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DoctorReviewTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 10, 0);

    @Test
    @DisplayName("合法评价创建后为 VISIBLE，保留分类星级与标签")
    void createsVisibleReview() {
        DoctorReview review = DoctorReview.create(10L, 1L, 2L, 5,
                Map.of("patience", 5, "clarity", 4), List.of("耐心细致", "讲解清楚"),
                "医生很耐心", false, NOW);

        assertThat(review.getOrderId()).isEqualTo(10L);
        assertThat(review.getPatientId()).isEqualTo(1L);
        assertThat(review.getDoctorId()).isEqualTo(2L);
        assertThat(review.getRating()).isEqualTo(5);
        assertThat(review.getDimensions()).containsEntry("patience", 5);
        assertThat(review.getTags()).containsExactly("耐心细致", "讲解清楚");
        assertThat(review.getComment()).isEqualTo("医生很耐心");
        assertThat(review.isAnonymous()).isFalse();
        assertThat(review.getStatus()).isEqualTo(ReviewStatus.VISIBLE);
        assertThat(review.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("评分必须在 1～5")
    void rejectsRatingOutOfRange() {
        assertThatThrownBy(() -> DoctorReview.create(10L, 1L, 2L, 0,
                null, null, null, false, NOW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("1～5");
        assertThatThrownBy(() -> DoctorReview.create(10L, 1L, 2L, 6,
                null, null, null, false, NOW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("1～5");
    }

    @Test
    @DisplayName("分类星级只接受已知键与 1～5")
    void validatesDimensions() {
        assertThatThrownBy(() -> DoctorReview.create(10L, 1L, 2L, 5,
                Map.of("unknown", 5), null, null, false, NOW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未知");
        assertThatThrownBy(() -> DoctorReview.create(10L, 1L, 2L, 5,
                Map.of("patience", 6), null, null, false, NOW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("1～5");
    }

    @Test
    @DisplayName("标签最多 5 个，单个不超过 20 字")
    void validatesTags() {
        assertThatThrownBy(() -> DoctorReview.create(10L, 1L, 2L, 5, null,
                List.of("1", "2", "3", "4", "5", "6"), null, false, NOW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("最多");
        assertThatThrownBy(() -> DoctorReview.create(10L, 1L, 2L, 5, null,
                List.of("123456789012345678901"), null, false, NOW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("20");
    }

    @Test
    @DisplayName("评价内容最多 500 字")
    void validatesComment() {
        assertThatThrownBy(() -> DoctorReview.create(10L, 1L, 2L, 5, null, null,
                "x".repeat(501), false, NOW))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("500");
    }

    @Test
    @DisplayName("管理员可隐藏/恢复，但不删除")
    void changesStatus() {
        DoctorReview review = DoctorReview.create(10L, 1L, 2L, 5, null, null, null, true, NOW);
        review.changeStatus(ReviewStatus.HIDDEN, NOW.plusMinutes(1));
        assertThat(review.isVisible()).isFalse();
        assertThat(review.getStatus()).isEqualTo(ReviewStatus.HIDDEN);
        review.changeStatus(ReviewStatus.VISIBLE, NOW.plusMinutes(2));
        assertThat(review.isVisible()).isTrue();
    }
}
