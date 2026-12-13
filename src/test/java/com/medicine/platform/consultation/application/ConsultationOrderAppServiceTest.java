package com.medicine.platform.consultation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.medicine.platform.catalog.domain.DoctorProfile;
import com.medicine.platform.catalog.domain.DoctorProfileRepository;
import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.application.PrescriptionCompletionStatus.PrescriptionSummary;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.consultation.domain.RefundStatus;
import com.medicine.platform.identity.domain.User;
import com.medicine.platform.identity.domain.UserRepository;

/**
 * 问诊订单应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class ConsultationOrderAppServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 6, 10, 0);
    private static final String DESCRIPTION = "咳嗽三天，晚上加重，想咨询是否需要拍片。";

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private DoctorProfileRepository doctorProfileRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PrescriptionLookupPort prescriptionLookupPort;
    @Mock
    private AuditPort auditPort;

    private ConsultationOrderAppService appService;

    @BeforeEach
    void setUp() {
        appService = new ConsultationOrderAppService(
                orderRepository, doctorProfileRepository, userRepository, passwordEncoder,
                prescriptionLookupPort, auditPort);
    }

    // ---------------- 下单 ----------------

    @Test
    void createOrderBuildsPendingPaymentOrderWithDoctorFee() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(doctorProfileRepository.findByUserId(2L)).thenReturn(Optional.of(onlineDoctor()));
        when(userRepository.findById(2L)).thenReturn(Optional.of(doctorUser()));
        when(orderRepository.insert(org.mockito.ArgumentMatchers.any())).thenReturn(100L);

        ConsultationOrder order = appService.createOrder(patient, 2L, DESCRIPTION);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(order.getConsultationFee()).isEqualTo(new BigDecimal("49.00"));
        assertThat(order.getPatientId()).isEqualTo(1L);
        assertThat(order.getDoctorId()).isEqualTo(2L);
        assertThat(order.getOrderNo()).startsWith("ORD");
        var calls = org.mockito.Mockito.inOrder(orderRepository);
        calls.verify(orderRepository).hasActiveOrderForUpdate(1L, 2L);
        calls.verify(orderRepository).insert(order);
        OperationLog audit = capturedAudit();
        assertThat(audit.action()).isEqualTo("ORDER_CREATE");
        assertThat(audit.targetType()).isEqualTo("ORDER");
    }

    @Test
    void createOrderRejectsActiveOrderForSamePatientAndDoctor() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(doctorProfileRepository.findByUserId(2L)).thenReturn(Optional.of(onlineDoctor()));
        when(userRepository.findById(2L)).thenReturn(Optional.of(doctorUser()));
        when(orderRepository.hasActiveOrderForUpdate(1L, 2L)).thenReturn(true);

        BizException exception = catchThrowableOfType(
                () -> appService.createOrder(patient, 2L, DESCRIPTION), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40903);
        assertThat(exception.getMessage()).contains("我的问诊");
        verify(orderRepository, never()).insert(any());
        verify(auditPort, never()).record(any());
    }

    @Test
    void createOrderRejectsWhenDoctorNotFound() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(doctorProfileRepository.findByUserId(99L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> appService.createOrder(patient, 99L, DESCRIPTION), BizException.class);

        // 医生不存在属于目录查询失败，不是归属越权，仍返回 40401。
        assertThat(exception.getCode()).isEqualTo(40401);
        verify(orderRepository, never()).insert(any());
    }

    @Test
    void createOrderRejectsDisabledDoctorEvenIfProfileOnline() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(doctorProfileRepository.findByUserId(2L)).thenReturn(Optional.of(onlineDoctor()));
        User disabled = doctorUser();
        disabled.setStatus(com.medicine.platform.identity.domain.UserStatus.DISABLED);
        when(userRepository.findById(2L)).thenReturn(Optional.of(disabled));

        BizException exception = catchThrowableOfType(
                () -> appService.createOrder(patient, 2L, DESCRIPTION), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(orderRepository, never()).insert(any());
    }

    @Test
    void createOrderRejectsOfflineDoctor() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        DoctorProfile offline = DoctorProfile.create(2L, 1L, "主任医师", "呼吸系统常见病",
                new BigDecimal("49.00"), "简介", false, NOW);
        when(doctorProfileRepository.findByUserId(2L)).thenReturn(Optional.of(offline));

        BizException exception = catchThrowableOfType(
                () -> appService.createOrder(patient, 2L, DESCRIPTION), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        assertThat(exception.getMessage()).isEqualTo("医生当前不在线");
    }

    @Test
    void createOrderRejectsTooShortDescription() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(doctorProfileRepository.findByUserId(2L)).thenReturn(Optional.of(onlineDoctor()));
        when(userRepository.findById(2L)).thenReturn(Optional.of(doctorUser()));

        BizException exception = catchThrowableOfType(
                () -> appService.createOrder(patient, 2L, "太短了"), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void createOrderRejectsNonPatientRole() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");

        BizException exception = catchThrowableOfType(
                () -> appService.createOrder(doctor, 2L, DESCRIPTION), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(doctorProfileRepository, never()).findByUserId(anyLong());
        verify(orderRepository, never()).insert(any());
    }

    // ---------------- 支付 ----------------

    @Test
    void payOrderMovesToPendingAccept() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        ConsultationOrder order = pendingOrder();
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(order));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user()));
        when(passwordEncoder.matches("123456", "hash")).thenReturn(true);
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_PAYMENT, 0)).thenReturn(true);

        ConsultationOrder result = appService.payOrder(patient, 10L, "123456", 0);

        assertThat(result.getStatus()).isEqualTo(OrderStatus.PENDING_ACCEPT);
        assertThat(result.getPaidAt()).isNotNull();
        assertThat(result.getVersion()).isEqualTo(1);
        OperationLog audit = capturedAudit();
        assertThat(audit.action()).isEqualTo("ORDER_PAY");
        assertThat(audit.targetId()).isEqualTo(10L);
        assertThat(audit.detail()).containsEntry("from", "PENDING_PAYMENT")
                .containsEntry("to", "PENDING_ACCEPT");
    }

    @Test
    void payOrderRejectsWrongPasswordAndKeepsPendingPayment() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        ConsultationOrder order = pendingOrder();
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(order));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user()));
        when(passwordEncoder.matches("wrong", "hash")).thenReturn(false);

        BizException exception = catchThrowableOfType(
                () -> appService.payOrder(patient, 10L, "wrong", 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40003);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        verify(orderRepository, never()).updateWithVersion(any(), any(), anyInt());
    }

    @Test
    void payOrderRejectsWhenAlreadyPaid() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        ConsultationOrder order = pendingOrder();
        order.pay(1L, 0, LocalDateTime.now());
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(order));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user()));
        when(passwordEncoder.matches("123456", "hash")).thenReturn(true);

        BizException exception = catchThrowableOfType(
                () -> appService.payOrder(patient, 10L, "123456", 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
    }

    @Test
    void payOrderRejectsWhenOverThirtyMinutes() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        ConsultationOrder order = ConsultationOrder.create("ORD20261206000001", 1L, 2L, DESCRIPTION,
                new BigDecimal("49.00"), LocalDateTime.now().minusMinutes(31));
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(order));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user()));
        when(passwordEncoder.matches("123456", "hash")).thenReturn(true);

        BizException exception = catchThrowableOfType(
                () -> appService.payOrder(patient, 10L, "123456", 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    @Test
    void payOrderThrowsVersionConflictWhenUpdateAffectsZeroRows() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        ConsultationOrder order = pendingOrder();
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(order));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user()));
        when(passwordEncoder.matches("123456", "hash")).thenReturn(true);
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_PAYMENT, 0)).thenReturn(false);

        BizException exception = catchThrowableOfType(
                () -> appService.payOrder(patient, 10L, "123456", 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40902);
    }

    @Test
    void payOrderRejectsWhenOrderNotOwnedByPatient() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> appService.payOrder(patient, 10L, "123456", 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(orderRepository, never()).updateWithVersion(any(), any(), anyInt());
    }

    @Test
    void payOrderRejectsNonPatientRole() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");

        BizException exception = catchThrowableOfType(
                () -> appService.payOrder(doctor, 10L, "123456", 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(orderRepository, never()).findByIdAndPatientId(anyLong(), anyLong());
    }

    // ---------------- 接诊 / 拒诊 ----------------

    @Test
    void acceptOrderMovesToInConsultation() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = pendingAcceptOrder();
        when(orderRepository.findByIdAndDoctorId(10L, 2L)).thenReturn(Optional.of(order));
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_ACCEPT, 1)).thenReturn(true);

        ConsultationOrder result = appService.acceptOrder(doctor, 10L, 1);

        assertThat(result.getStatus()).isEqualTo(OrderStatus.IN_CONSULTATION);
        assertThat(result.getAcceptedAt()).isNotNull();
        assertThat(result.getVersion()).isEqualTo(2);
        OperationLog audit = capturedAudit();
        assertThat(audit.action()).isEqualTo("ORDER_ACCEPT");
        assertThat(audit.targetId()).isEqualTo(10L);
        assertThat(audit.detail()).containsEntry("from", "PENDING_ACCEPT")
                .containsEntry("to", "IN_CONSULTATION");
    }

    @Test
    void rejectOrderCancelsAndMarksRefundPending() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = pendingAcceptOrder();
        when(orderRepository.findByIdAndDoctorId(10L, 2L)).thenReturn(Optional.of(order));
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_ACCEPT, 1)).thenReturn(true);

        ConsultationOrder result = appService.rejectOrder(
                doctor, 10L, 1, "  病情需要线下检查，不适合线上问诊  ");

        assertThat(result.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(result.getRefundStatus()).isEqualTo(RefundStatus.PENDING);
        OperationLog audit = capturedAudit();
        assertThat(audit.action()).isEqualTo("ORDER_REJECT");
        assertThat(audit.targetId()).isEqualTo(10L);
        assertThat(audit.detail()).containsEntry("reason", "病情需要线下检查，不适合线上问诊");
    }

    @Test
    void acceptOrderRejectsWhenOrderNotOwnedByDoctor() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        when(orderRepository.findByIdAndDoctorId(10L, 2L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> appService.acceptOrder(doctor, 10L, 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(orderRepository, never()).updateWithVersion(any(), any(), anyInt());
    }

    @Test
    void acceptOrderRejectsWhenWrongStatus() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = pendingOrder();
        when(orderRepository.findByIdAndDoctorId(10L, 2L)).thenReturn(Optional.of(order));

        BizException exception = catchThrowableOfType(
                () -> appService.acceptOrder(doctor, 10L, 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
    }

    @Test
    void rejectOrderRejectsWhenReasonTooShort() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");

        BizException exception = catchThrowableOfType(
                () -> appService.rejectOrder(doctor, 10L, 0, "太短"), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
        verify(orderRepository, never()).findByIdAndDoctorId(anyLong(), anyLong());
    }

    @Test
    void rejectOrderThrowsVersionConflictWhenUpdateAffectsZeroRows() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = pendingAcceptOrder();
        when(orderRepository.findByIdAndDoctorId(10L, 2L)).thenReturn(Optional.of(order));
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_ACCEPT, 1)).thenReturn(false);

        BizException exception = catchThrowableOfType(
                () -> appService.rejectOrder(doctor, 10L, 1, "病情需要线下检查，不适合线上问诊"),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40902);
    }

    @Test
    void acceptOrderRejectsNonDoctorRole() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");

        BizException exception = catchThrowableOfType(
                () -> appService.acceptOrder(patient, 10L, 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(orderRepository, never()).findByIdAndDoctorId(anyLong(), anyLong());
    }

    // ---------------- 结束问诊 ----------------

    @Test
    void endOrderRejectsWhenApprovedAndPendingReviewPrescriptionsCoexist() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = inConsultationOrder();
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(order));
        when(prescriptionLookupPort.getCompletionStatus(eq(10L), any())).thenReturn(
                new PrescriptionCompletionStatus(approvedPrescription(), List.of(
                        new PrescriptionSummary("9", "PENDING_REVIEW", null, null))));

        BizException exception = catchThrowableOfType(
                () -> appService.endOrder(doctor, 10L, false, 2), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        assertThat(exception.getMessage()).contains("待提交、待审核或已驳回");
        verify(orderRepository, never()).updateWithVersion(any(), any(), anyInt());
    }

    @Test
    void endOrderRejectsWhenHasPrescriptionAndNoPrescriptionTrue() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = inConsultationOrder();
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(order));
        when(prescriptionLookupPort.getCompletionStatus(eq(10L), any())).thenReturn(
                new PrescriptionCompletionStatus(approvedPrescription(), List.of()));

        BizException exception = catchThrowableOfType(
                () -> appService.endOrder(doctor, 10L, true, 2), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.IN_CONSULTATION);
    }

    @Test
    void endOrderSucceedsWhenHasPrescriptionAndNoPrescriptionFalse() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = inConsultationOrder();
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(order));
        when(prescriptionLookupPort.getCompletionStatus(eq(10L), any())).thenReturn(
                new PrescriptionCompletionStatus(approvedPrescription(), List.of()));
        when(orderRepository.updateWithVersion(order, OrderStatus.IN_CONSULTATION, 2)).thenReturn(true);

        ConsultationOrder result = appService.endOrder(doctor, 10L, false, 2);

        assertThat(result.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(result.isNoPrescription()).isFalse();
        assertThat(result.getCompletedAt()).isNotNull();
        assertThat(result.getVersion()).isEqualTo(3);
        OperationLog audit = capturedAudit();
        assertThat(audit.action()).isEqualTo("ORDER_END");
        assertThat(audit.targetId()).isEqualTo(10L);
        assertThat(audit.detail()).containsEntry("noPrescription", false);
    }

    @Test
    void endOrderRejectsWhenNoPrescriptionAndNoPrescriptionFalse() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = inConsultationOrder();
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(order));
        when(prescriptionLookupPort.getCompletionStatus(eq(10L), any())).thenReturn(
                new PrescriptionCompletionStatus(null, List.of()));

        BizException exception = catchThrowableOfType(
                () -> appService.endOrder(doctor, 10L, false, 2), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.IN_CONSULTATION);
    }

    @Test
    void endOrderSucceedsWhenNoPrescriptionAndNoPrescriptionTrue() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = inConsultationOrder();
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(order));
        when(prescriptionLookupPort.getCompletionStatus(eq(10L), any())).thenReturn(
                new PrescriptionCompletionStatus(null, List.of()));
        when(orderRepository.updateWithVersion(order, OrderStatus.IN_CONSULTATION, 2)).thenReturn(true);

        ConsultationOrder result = appService.endOrder(doctor, 10L, true, 2);

        assertThat(result.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(result.isNoPrescription()).isTrue();
        assertThat(result.getCompletedAt()).isNotNull();
        assertThat(result.getVersion()).isEqualTo(3);
    }

    @Test
    void endOrderRejectsWhenOrderNotOwnedByDoctor() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> appService.endOrder(doctor, 10L, true, 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
    }

    @Test
    void endOrderRejectsWhenNotInConsultation() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = pendingAcceptOrder();
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(order));

        BizException exception = catchThrowableOfType(
                () -> appService.endOrder(doctor, 10L, true, 1), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
    }

    @Test
    void endOrderThrowsVersionConflictWhenUpdateAffectsZeroRows() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = inConsultationOrder();
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(order));
        when(prescriptionLookupPort.getCompletionStatus(eq(10L), any())).thenReturn(
                new PrescriptionCompletionStatus(null, List.of()));
        when(orderRepository.updateWithVersion(order, OrderStatus.IN_CONSULTATION, 2)).thenReturn(false);

        BizException exception = catchThrowableOfType(
                () -> appService.endOrder(doctor, 10L, true, 2), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40902);
    }

    @Test
    void endOrderRejectsNonDoctorRole() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");

        BizException exception = catchThrowableOfType(
                () -> appService.endOrder(patient, 10L, true, 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(orderRepository, never()).findByIdAndDoctorIdForUpdate(anyLong(), anyLong());
    }

    private PrescriptionSummary approvedPrescription() {
        return new PrescriptionSummary("8", "PENDING_DISPENSING", null, null);
    }

    // ---------------- 取消订单 ----------------

    @Test
    void cancelPendingPaymentOrderSucceeds() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        ConsultationOrder order = pendingOrder();
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(order));
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_PAYMENT, 0)).thenReturn(true);

        ConsultationOrder result = appService.cancelOrder(patient, 10L, "不想看了", 0);

        assertThat(result.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(result.getCancelReason()).isEqualTo("不想看了");
        assertThat(result.getRefundStatus()).isEqualTo(RefundStatus.NONE);
        assertThat(result.getVersion()).isEqualTo(1);
        OperationLog audit = capturedAudit();
        assertThat(audit.action()).isEqualTo("ORDER_CANCEL");
        assertThat(audit.targetId()).isEqualTo(10L);
    }

    @Test
    void cancelPendingAcceptOrderMarksRefundPending() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        ConsultationOrder order = pendingAcceptOrder();
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(order));
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_ACCEPT, 1)).thenReturn(true);

        ConsultationOrder result = appService.cancelOrder(patient, 10L, "不想看了", 1);

        assertThat(result.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(result.getRefundStatus()).isEqualTo(RefundStatus.PENDING);
    }

    @Test
    void cancelOrderRejectsWhenInConsultation() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        ConsultationOrder order = inConsultationOrder();
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(order));

        BizException exception = catchThrowableOfType(
                () -> appService.cancelOrder(patient, 10L, "不想看了", 2), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
    }

    @Test
    void cancelOrderRejectsWhenOrderNotOwnedByPatient() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> appService.cancelOrder(patient, 10L, "不想看了", 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
    }

    @Test
    void cancelOrderThrowsVersionConflictWhenUpdateAffectsZeroRows() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        ConsultationOrder order = pendingOrder();
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(order));
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_PAYMENT, 0)).thenReturn(false);

        BizException exception = catchThrowableOfType(
                () -> appService.cancelOrder(patient, 10L, "不想看了", 0), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40902);
    }

    // ---------------- 辅助 ----------------

    @Test
    void refundOrderMarksPendingRefundAsRefunded() {
        CurrentUser admin = new CurrentUser(9L, Role.ADMIN, "管理员");
        ConsultationOrder order = pendingAcceptOrder();
        order.reject(2L, "病情需要线下检查，线上无法判断", 1, NOW.plusMinutes(5));
        when(orderRepository.findById(10L)).thenReturn(Optional.of(order));
        when(orderRepository.updateWithVersion(order, OrderStatus.CANCELLED, 2)).thenReturn(true);

        ConsultationOrder result = appService.refundOrder(admin, 10L, 2);

        assertThat(result.getRefundStatus()).isEqualTo(RefundStatus.REFUNDED);
        verify(orderRepository).updateWithVersion(order, OrderStatus.CANCELLED, 2);
    }

    @Test
    void refundOrderRejectsNonAdmin() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");

        BizException exception = catchThrowableOfType(
                () -> appService.refundOrder(doctor, 10L, 2), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(orderRepository, never()).findById(10L);
    }

    private ConsultationOrder pendingOrder() {
        return ConsultationOrder.create("ORD20261206000001", 1L, 2L, DESCRIPTION,
                new BigDecimal("49.00"), LocalDateTime.now());
    }

    private ConsultationOrder pendingAcceptOrder() {
        ConsultationOrder order = ConsultationOrder.create("ORD20261206000001", 1L, 2L, DESCRIPTION,
                new BigDecimal("49.00"), LocalDateTime.now());
        order.pay(1L, 0, LocalDateTime.now());
        return order;
    }

    private ConsultationOrder inConsultationOrder() {
        ConsultationOrder order = ConsultationOrder.create("ORD20261206000001", 1L, 2L, DESCRIPTION,
                new BigDecimal("49.00"), LocalDateTime.now());
        order.pay(1L, 0, LocalDateTime.now());
        order.accept(2L, 1, LocalDateTime.now());
        return order;
    }

    private DoctorProfile onlineDoctor() {
        return DoctorProfile.create(2L, 1L, "主任医师", "呼吸系统常见病",
                new BigDecimal("49.00"), "简介", true, NOW);
    }

    private User user() {
        User user = new User();
        user.setId(1L);
        user.setPassword("hash");
        return user;
    }

    private User doctorUser() {
        User user = new User();
        user.setId(2L);
        user.setRole(Role.DOCTOR);
        user.setStatus(com.medicine.platform.identity.domain.UserStatus.ACTIVE);
        return user;
    }

    private OperationLog capturedAudit() {
        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(auditPort).record(captor.capture());
        return captor.getValue();
    }
}
