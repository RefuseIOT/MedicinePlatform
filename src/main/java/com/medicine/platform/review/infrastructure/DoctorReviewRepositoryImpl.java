package com.medicine.platform.review.infrastructure;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicine.platform.review.domain.DoctorReview;
import com.medicine.platform.review.domain.DoctorReviewRepository;
import com.medicine.platform.review.domain.RatingSummary;
import com.medicine.platform.review.domain.ReviewStatus;

import org.springframework.stereotype.Repository;

/**
 * 医生评价仓储实现：JSON 列由 ObjectMapper 与领域 Map/List 互转。
 */
@Repository
public class DoctorReviewRepositoryImpl implements DoctorReviewRepository {

    private static final TypeReference<Map<String, Integer>> DIMENSIONS_TYPE =
            new TypeReference<>() {
            };
    private static final TypeReference<List<String>> TAGS_TYPE = new TypeReference<>() {
    };

    private final DoctorReviewMapper doctorReviewMapper;
    private final ObjectMapper objectMapper;

    public DoctorReviewRepositoryImpl(DoctorReviewMapper doctorReviewMapper,
                                      ObjectMapper objectMapper) {
        this.doctorReviewMapper = doctorReviewMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public Long insert(DoctorReview review) {
        DoctorReviewRow row = toRow(review);
        doctorReviewMapper.insert(row);
        review.assignId(row.getId());
        return row.getId();
    }

    @Override
    public Optional<DoctorReview> findById(Long id) {
        return Optional.ofNullable(doctorReviewMapper.findById(id)).map(this::toDomain);
    }

    @Override
    public Optional<DoctorReview> findByOrderId(Long orderId) {
        return Optional.ofNullable(doctorReviewMapper.findByOrderId(orderId)).map(this::toDomain);
    }

    @Override
    public List<DoctorReview> findByDoctorId(Long doctorId, int offset, int limit) {
        return doctorReviewMapper.findByDoctorId(doctorId, offset, limit).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countByDoctorId(Long doctorId) {
        return doctorReviewMapper.countByDoctorId(doctorId);
    }

    @Override
    public RatingSummary summarize(Long doctorId) {
        return toSummary(doctorReviewMapper.summarize(doctorId));
    }

    @Override
    public Map<Long, RatingSummary> summarizeAll(Collection<Long> doctorIds) {
        if (doctorIds == null || doctorIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, RatingSummary> result = new LinkedHashMap<>();
        for (RatingSummaryRow row : doctorReviewMapper.summarizeAll(doctorIds)) {
            result.put(row.getDoctorId(), toSummary(row));
        }
        return result;
    }

    @Override
    public int updateStatus(Long id, ReviewStatus status) {
        return doctorReviewMapper.updateStatus(id, status.name());
    }

    private DoctorReviewRow toRow(DoctorReview review) {
        DoctorReviewRow row = new DoctorReviewRow();
        row.setId(review.getId());
        row.setOrderId(review.getOrderId());
        row.setPatientId(review.getPatientId());
        row.setDoctorId(review.getDoctorId());
        row.setRating(review.getRating());
        row.setDimensionsJson(writeJson(review.getDimensions()));
        row.setTagsJson(writeJson(review.getTags()));
        row.setComment(review.getComment());
        row.setAnonymous(review.isAnonymous());
        row.setStatus(review.getStatus().name());
        row.setCreatedAt(review.getCreatedAt());
        row.setUpdatedAt(review.getUpdatedAt());
        return row;
    }

    private DoctorReview toDomain(DoctorReviewRow row) {
        return DoctorReview.reconstitute(
                row.getId(),
                row.getOrderId(),
                row.getPatientId(),
                row.getDoctorId(),
                row.getRating(),
                readDimensions(row.getDimensionsJson()),
                readTags(row.getTagsJson()),
                row.getComment(),
                row.isAnonymous(),
                ReviewStatus.valueOf(row.getStatus()),
                row.getCreatedAt(),
                row.getUpdatedAt());
    }

    private RatingSummary toSummary(RatingSummaryRow row) {
        if (row == null) {
            return RatingSummary.empty();
        }
        BigDecimal average = row.getAverage() == null
                ? BigDecimal.ZERO
                : row.getAverage().setScale(2, RoundingMode.HALF_UP);
        return new RatingSummary(average, row.getReviewCount());
    }

    private String writeJson(Object value) {
        try {
            return value == null ? null : objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化评价扩展字段失败", ex);
        }
    }

    private Map<String, Integer> readDimensions(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, DIMENSIONS_TYPE);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("解析评价分类星级失败", ex);
        }
    }

    private List<String> readTags(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, TAGS_TYPE);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("解析评价标签失败", ex);
        }
    }
}
