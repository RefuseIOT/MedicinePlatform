package com.medicine.platform.review.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.review.domain.DoctorReview;
import com.medicine.platform.review.domain.DoctorReviewRepository;
import com.medicine.platform.review.domain.RatingSummary;
import com.medicine.platform.review.domain.ReviewStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

@ExtendWith(MockitoExtension.class)
class ReviewAppServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 10, 0);
    private static final String DESCRIPTION = "咳嗽三天，晚上加重，想咨询是否需要拍片。";

    @Mock
    private DoctorReviewRepository reviewRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private AuditPort auditPort;

    private ReviewAppService service;

    @BeforeEach
    void setUp() {
        service = new ReviewAppService(reviewRepository, orderRepository, auditPort);
    }

    @Test
    @DisplayName("患者对已完成订单提交评价成功并写审计")
    void submitCreatesReviewForCompletedOwnOrder() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(completedOrder()));
        when(reviewRepository.findByOrderId(10L)).thenReturn(Optional.empty());

        DoctorReview review = service.submit(patient, 10L, 5,
                Map.of("patience", 5), List.of("耐心细致"), "医生很好", true);

        assertThat(review.getDoctorId()).isEqualTo(2L);
        assertThat(review.getRating()).isEqualTo(5);
        assertThat(review.isAnonymous()).isTrue();
        verify(reviewRepository).insert(any(DoctorReview.class));
        verify(auditPort).record(any());
    }

    @Test
    @DisplayName("非患者不能评价")
    void submitRejectsNonPatient() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        BizException ex = catchThrowableOfType(
                () -> service.submit(doctor, 10L, 5, null, null, null, false), BizException.class);
        assertThat(ex.getCode()).isEqualTo(40301);
        verify(reviewRepository, never()).insert(any());
    }

    @Test
    @DisplayName("不能评价别人的订单")
    void submitRejectsAnotherPatientsOrder() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.empty());
        BizException ex = catchThrowableOfType(
                () -> service.submit(patient, 10L, 5, null, null, null, false), BizException.class);
        assertThat(ex.getCode()).isEqualTo(40301);
    }

    @Test
    @DisplayName("问诊未完成不能评价")
    void submitRejectsUnfinishedOrder() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(inConsultationOrder()));
        BizException ex = catchThrowableOfType(
                () -> service.submit(patient, 10L, 5, null, null, null, false), BizException.class);
        assertThat(ex.getCode()).isEqualTo(40901);
        assertThat(ex.getMessage()).contains("完成后");
    }

    @Test
    @DisplayName("同一订单只能评价一次")
    void submitRejectsDuplicateReview() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(completedOrder()));
        when(reviewRepository.findByOrderId(10L)).thenReturn(Optional.of(review(ReviewStatus.VISIBLE)));
        BizException ex = catchThrowableOfType(
                () -> service.submit(patient, 10L, 5, null, null, null, false), BizException.class);
        assertThat(ex.getCode()).isEqualTo(40903);
    }

    @Test
    @DisplayName("并发重复评价由唯一键兜底，转 40903 而不是 500")
    void submitMapsConcurrentDuplicateTo40903() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(completedOrder()));
        when(reviewRepository.findByOrderId(10L)).thenReturn(Optional.empty());
        org.mockito.Mockito.doThrow(new DuplicateKeyException("uk_review_order"))
                .when(reviewRepository).insert(any(DoctorReview.class));

        BizException ex = catchThrowableOfType(
                () -> service.submit(patient, 10L, 5, null, null, null, false), BizException.class);
        assertThat(ex.getCode()).isEqualTo(40903);
    }

    @Test
    @DisplayName("患者/医生查不到评价返回 404；隐藏评价只有管理员可见")
    void getByOrderRespectsVisibility() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        CurrentUser admin = new CurrentUser(4L, Role.ADMIN, "管理员");
        ConsultationOrder order = completedOrder();
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(order));
        when(orderRepository.findByIdAndDoctorId(10L, 2L)).thenReturn(Optional.of(order));
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));
        when(reviewRepository.findByOrderId(10L)).thenReturn(Optional.empty());

        assertThat(catchThrowableOfType(() -> service.getByOrder(patient, 10L), BizException.class)
                .getCode()).isEqualTo(40401);
        assertThat(catchThrowableOfType(() -> service.getByOrder(doctor, 10L), BizException.class)
                .getCode()).isEqualTo(40401);

        when(reviewRepository.findByOrderId(10L)).thenReturn(Optional.of(review(ReviewStatus.HIDDEN)));
        assertThat(catchThrowableOfType(() -> service.getByOrder(patient, 10L), BizException.class)
                .getCode()).isEqualTo(40401);
        assertThat(service.getByOrder(admin, 10L).getStatus()).isEqualTo(ReviewStatus.HIDDEN);
    }

    @Test
    @DisplayName("医生评价列表与评分汇总委托仓储")
    void listAndSummaryDelegate() {
        DoctorReview review = review(ReviewStatus.VISIBLE);
        when(reviewRepository.countByDoctorId(2L)).thenReturn(1L);
        when(reviewRepository.findByDoctorId(2L, 0, 20)).thenReturn(List.of(review));
        when(reviewRepository.summarize(2L)).thenReturn(new RatingSummary(new BigDecimal("5.00"), 1));

        assertThat(service.listByDoctor(2L, 1, 20).total()).isEqualTo(1);
        assertThat(service.summary(2L).count()).isEqualTo(1);
    }

    @Test
    @DisplayName("管理员隐藏评价，非管理员被拒绝")
    void moderateRequiresAdmin() {
        CurrentUser admin = new CurrentUser(4L, Role.ADMIN, "管理员");
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        DoctorReview review = review(ReviewStatus.VISIBLE);
        when(reviewRepository.findById(9L)).thenReturn(Optional.of(review));

        assertThat(catchThrowableOfType(
                () -> service.moderate(patient, 9L, ReviewStatus.HIDDEN), BizException.class)
                .getCode()).isEqualTo(40301);
        DoctorReview updated = service.moderate(admin, 9L, ReviewStatus.HIDDEN);
        assertThat(updated.getStatus()).isEqualTo(ReviewStatus.HIDDEN);
        verify(reviewRepository).updateStatus(9L, ReviewStatus.HIDDEN);
        verify(auditPort).record(any());
    }

    private ConsultationOrder completedOrder() {
        ConsultationOrder order = ConsultationOrder.create("ORD20261210000001", 1L, 2L, DESCRIPTION,
                new BigDecimal("49.00"), NOW);
        order.pay(1L, 0, NOW.plusMinutes(1));
        order.accept(2L, 1, NOW.plusMinutes(2));
        order.finish(2L, false, true, 2, NOW.plusMinutes(3));
        return order;
    }

    private ConsultationOrder inConsultationOrder() {
        ConsultationOrder order = ConsultationOrder.create("ORD20261210000001", 1L, 2L, DESCRIPTION,
                new BigDecimal("49.00"), NOW);
        order.pay(1L, 0, NOW.plusMinutes(1));
        order.accept(2L, 1, NOW.plusMinutes(2));
        return order;
    }

    private DoctorReview review(ReviewStatus status) {
        return DoctorReview.reconstitute(9L, 10L, 1L, 2L, 5, Map.of("patience", 5),
                List.of("耐心细致"), "很好", false, status, NOW, NOW);
    }
}
