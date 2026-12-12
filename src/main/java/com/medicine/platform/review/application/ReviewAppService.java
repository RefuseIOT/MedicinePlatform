package com.medicine.platform.review.application;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.audit.OperationResult;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.review.domain.DoctorReview;
import com.medicine.platform.review.domain.DoctorReviewRepository;
import com.medicine.platform.review.domain.RatingSummary;
import com.medicine.platform.review.domain.ReviewStatus;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 医生评价应用服务。
 *
 * <p>规则：仅订单患者、仅 COMPLETED 订单、一单一评；医生只能看分配给自己的评价；
 * 管理员可看全部并隐藏违规评价。患者/医生从订单归属查询，不信任请求里的用户 ID。</p>
 */
@Service
public class ReviewAppService {

    private final DoctorReviewRepository reviewRepository;
    private final OrderRepository orderRepository;
    private final AuditPort auditPort;

    public ReviewAppService(DoctorReviewRepository reviewRepository,
                            OrderRepository orderRepository,
                            AuditPort auditPort) {
        this.reviewRepository = reviewRepository;
        this.orderRepository = orderRepository;
        this.auditPort = auditPort;
    }

    /**
     * 患者提交评价：订单必须属于本人且已完成；同一订单只能提交一次。
     */
    @Transactional
    public DoctorReview submit(CurrentUser currentUser, Long orderId, int rating,
                               Map<String, Integer> dimensions, List<String> tags,
                               String comment, boolean anonymous) {
        requirePatient(currentUser);
        ConsultationOrder order = orderRepository.findByIdAndPatientId(orderId, currentUser.userId())
                .orElseThrow(BizException::accessDenied);
        if (order.getStatus() != OrderStatus.COMPLETED) {
            throw new BizException(ErrorCode.CONFLICT.getCode(), "问诊完成后才能评价医生");
        }
        if (reviewRepository.findByOrderId(orderId).isPresent()) {
            throw new BizException(ErrorCode.DUPLICATE_OPERATION.getCode(), "这次问诊已经评价过了");
        }
        LocalDateTime now = LocalDateTime.now();
        DoctorReview review = DoctorReview.create(orderId, currentUser.userId(), order.getDoctorId(),
                rating, dimensions, tags, comment, anonymous, now);
        try {
            reviewRepository.insert(review);
        } catch (DuplicateKeyException ex) {
            // 并发提交时由 uk_review_order 兜底，统一转成“已评价”而不是 500。
            throw new BizException(ErrorCode.DUPLICATE_OPERATION.getCode(), "这次问诊已经评价过了");
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("orderId", orderId);
        detail.put("rating", rating);
        detail.put("anonymous", anonymous);
        audit(currentUser, "REVIEW_CREATE", review.getDoctorId(), detail);
        return review;
    }

    /**
     * 按订单查评价：患者本人、订单医生、管理员可见；隐藏评价只有管理员可见。
     */
    public DoctorReview getByOrder(CurrentUser currentUser, Long orderId) {
        orderForVisibleReview(currentUser, orderId);
        DoctorReview review = reviewRepository.findByOrderId(orderId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND.getCode(), "这次问诊还没有评价"));
        if (!review.isVisible() && currentUser.role() != Role.ADMIN) {
            throw new BizException(ErrorCode.NOT_FOUND.getCode(), "评价不可见");
        }
        return review;
    }

    /**
     * 医生公开评价列表：只返回 VISIBLE，按时间倒序。
     */
    public PageResponse<DoctorReview> listByDoctor(Long doctorId, int page, int size) {
        PageQuery paging = PageQuery.of(page, size);
        long total = reviewRepository.countByDoctorId(doctorId);
        List<DoctorReview> items = reviewRepository.findByDoctorId(doctorId,
                (int) paging.offset(), paging.size());
        return PageResponse.of(items, paging.page(), paging.size(), paging.total(total));
    }

    public RatingSummary summary(Long doctorId) {
        return reviewRepository.summarize(doctorId);
    }

    /**
     * 管理员隐藏/恢复评价；不物理删除，保留追溯。
     */
    @Transactional
    public DoctorReview moderate(CurrentUser currentUser, Long id, ReviewStatus status) {
        if (currentUser.role() != Role.ADMIN) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        DoctorReview review = reviewRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
        review.changeStatus(status, LocalDateTime.now());
        reviewRepository.updateStatus(id, status);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("orderId", review.getOrderId());
        detail.put("status", status.name());
        audit(currentUser, "REVIEW_MODERATE", review.getDoctorId(), detail);
        return review;
    }

    private ConsultationOrder orderForVisibleReview(CurrentUser currentUser, Long orderId) {
        return switch (currentUser.role()) {
            case PATIENT -> orderRepository.findByIdAndPatientId(orderId, currentUser.userId())
                    .orElseThrow(BizException::accessDenied);
            case DOCTOR -> orderRepository.findByIdAndDoctorId(orderId, currentUser.userId())
                    .orElseThrow(BizException::accessDenied);
            case ADMIN -> orderRepository.findById(orderId)
                    .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND));
            default -> throw BizException.accessDenied();
        };
    }

    private void requirePatient(CurrentUser currentUser) {
        if (currentUser.role() != Role.PATIENT) {
            throw new BizException(ErrorCode.FORBIDDEN.getCode(), "仅患者可评价医生");
        }
    }

    private void audit(CurrentUser operator, String action, Long doctorId, Map<String, Object> detail) {
        auditPort.record(new OperationLog(null, null, operator.userId(), operator.role().name(),
                action, "USER", doctorId, OperationResult.SUCCESS, null, null, detail,
                LocalDateTime.now()));
    }
}
