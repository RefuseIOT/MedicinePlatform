package com.medicine.platform.review.domain;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 医生评价仓储端口。
 *
 * <p>一单一评由数据库唯一键兜底；医生端/公开列表只读取 VISIBLE 评价，
 * 管理员审核通过仓储改状态，不提供物理删除。</p>
 */
public interface DoctorReviewRepository {

    Long insert(DoctorReview review);

    Optional<DoctorReview> findById(Long id);

    Optional<DoctorReview> findByOrderId(Long orderId);

    /**
     * 医生公开评价列表：只返回 VISIBLE，按创建时间倒序。
     */
    List<DoctorReview> findByDoctorId(Long doctorId, int offset, int limit);

    long countByDoctorId(Long doctorId);

    RatingSummary summarize(Long doctorId);

    /**
     * 批量查询医生评分，供医生目录一次性展示，避免 N+1。
     */
    Map<Long, RatingSummary> summarizeAll(Collection<Long> doctorIds);

    int updateStatus(Long id, ReviewStatus status);
}
