package com.medicine.platform.review.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.medicine.platform.common.domain.DomainAssert;

import lombok.Getter;

/**
 * 医生评价聚合根：一个完成的问诊订单只能评价一次。
 *
 * <p>总分 1～5；七个分类星级可选，值 1～5；标签最多 5 个；文字最多 500 字。
 * 评价可以匿名展示，但后台仍保留 patientId/orderId 以便追溯，不做物理删除。</p>
 */
@Getter
public class DoctorReview {

    public static final int MIN_RATING = 1;
    public static final int MAX_RATING = 5;
    public static final int MAX_COMMENT_LENGTH = 500;
    public static final int MAX_TAGS = 5;
    public static final int MAX_TAG_LENGTH = 20;

    /** 分类星级键，与前端展示项一一对应。 */
    public static final Set<String> DIMENSION_KEYS = Set.of(
            "patience",
            "clarity",
            "professionalism",
            "medicationGuidance",
            "purchaseConvenience",
            "helpfulness",
            "efficacy");

    private Long id;
    private Long orderId;
    private Long patientId;
    private Long doctorId;
    private int rating;
    private Map<String, Integer> dimensions;
    private List<String> tags;
    private String comment;
    private boolean anonymous;
    private ReviewStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private DoctorReview() {
    }

    public static DoctorReview create(Long orderId, Long patientId, Long doctorId, int rating,
                                      Map<String, Integer> dimensions, List<String> tags,
                                      String comment, boolean anonymous, LocalDateTime now) {
        DomainAssert.positive(orderId, "订单");
        DomainAssert.positive(patientId, "患者");
        DomainAssert.positive(doctorId, "医生");
        Objects.requireNonNull(now, "now");

        DoctorReview review = new DoctorReview();
        review.orderId = orderId;
        review.patientId = patientId;
        review.doctorId = doctorId;
        review.rating = validRating(rating);
        review.dimensions = normalizeDimensions(dimensions);
        review.tags = normalizeTags(tags);
        review.comment = DomainAssert.optionalText(comment, "评价内容", MAX_COMMENT_LENGTH);
        review.anonymous = anonymous;
        review.status = ReviewStatus.VISIBLE;
        review.createdAt = now;
        review.updatedAt = now;
        return review;
    }

    public static DoctorReview reconstitute(Long id, Long orderId, Long patientId, Long doctorId,
                                            int rating, Map<String, Integer> dimensions,
                                            List<String> tags, String comment, boolean anonymous,
                                            ReviewStatus status, LocalDateTime createdAt,
                                            LocalDateTime updatedAt) {
        DoctorReview review = new DoctorReview();
        review.id = id;
        review.orderId = orderId;
        review.patientId = patientId;
        review.doctorId = doctorId;
        review.rating = rating;
        review.dimensions = dimensions == null ? Map.of() : dimensions;
        review.tags = tags == null ? List.of() : tags;
        review.comment = comment;
        review.anonymous = anonymous;
        review.status = Objects.requireNonNull(status, "status");
        review.createdAt = createdAt;
        review.updatedAt = updatedAt;
        return review;
    }

    /**
     * 由仓储在插入后回填数据库生成的主键。
     */
    public void assignId(Long id) {
        this.id = id;
    }

    /**
     * 管理员隐藏/恢复评价。只改可见状态，不删除原始数据。
     */
    public void changeStatus(ReviewStatus newStatus, LocalDateTime now) {
        this.status = Objects.requireNonNull(newStatus, "newStatus");
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public boolean isVisible() {
        return status == ReviewStatus.VISIBLE;
    }

    private static int validRating(int value) {
        if (value < MIN_RATING || value > MAX_RATING) {
            throw DomainAssert.invalid("评分需在 1～5 星之间");
        }
        return value;
    }

    private static Map<String, Integer> normalizeDimensions(Map<String, Integer> values) {
        if (values == null || values.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> normalized = new LinkedHashMap<>();
        values.forEach((key, value) -> {
            if (!DIMENSION_KEYS.contains(key)) {
                throw DomainAssert.invalid("未知的评价分类：" + key);
            }
            if (value == null || value < MIN_RATING || value > MAX_RATING) {
                throw DomainAssert.invalid("评价分类「" + key + "」需为 1～5 星");
            }
            normalized.put(key, value);
        });
        return Collections.unmodifiableMap(normalized);
    }

    private static List<String> normalizeTags(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            String tag = value.trim();
            if (tag.length() > MAX_TAG_LENGTH) {
                throw DomainAssert.invalid("单个评价标签不能超过 " + MAX_TAG_LENGTH + " 字");
            }
            unique.add(tag);
        }
        if (unique.size() > MAX_TAGS) {
            throw DomainAssert.invalid("评价标签最多 " + MAX_TAGS + " 个");
        }
        return List.copyOf(new ArrayList<>(unique));
    }
}
