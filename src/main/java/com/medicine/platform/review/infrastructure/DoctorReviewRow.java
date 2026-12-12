package com.medicine.platform.review.infrastructure;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/**
 * doctor_review 的 MyBatis 行对象。JSON 列在 Java 侧先保存为字符串，
 * 由仓储实现用 ObjectMapper 转成 Map/List，避免 Domain 依赖 MyBatis/Jackson。
 */
@Getter
@Setter
public class DoctorReviewRow {

    private Long id;
    private Long orderId;
    private Long patientId;
    private Long doctorId;
    private int rating;
    private String dimensionsJson;
    private String tagsJson;
    private String comment;
    private boolean anonymous;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
