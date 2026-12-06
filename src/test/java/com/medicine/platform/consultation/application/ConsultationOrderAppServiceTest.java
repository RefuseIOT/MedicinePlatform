package com.medicine.platform.consultation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.catalog.domain.DoctorProfile;
import com.medicine.platform.catalog.domain.DoctorProfileRepository;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.consultation.domain.OrderStatus;

/**
 * 患者下单应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class ConsultationOrderAppServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 6, 10, 0);
    private static final String DESCRIPTION = "咳嗽三天，晚上加重，想咨询是否需要拍片。";

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private DoctorProfileRepository doctorProfileRepository;

    private ConsultationOrderAppService appService;

    @BeforeEach
    void setUp() {
        appService = new ConsultationOrderAppService(orderRepository, doctorProfileRepository);
    }

    @Test
    void createOrderBuildsPendingPaymentOrderWithDoctorFee() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(doctorProfileRepository.findByUserId(2L)).thenReturn(Optional.of(onlineDoctor()));

        ConsultationOrder order = appService.createOrder(patient, 2L, DESCRIPTION);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(order.getConsultationFee()).isEqualTo(new BigDecimal("49.00"));
        assertThat(order.getPatientId()).isEqualTo(1L);
        assertThat(order.getDoctorId()).isEqualTo(2L);
        assertThat(order.getOrderNo()).startsWith("ORD");
        verify(orderRepository).insert(order);
    }

    @Test
    void createOrderRejectsWhenDoctorNotFound() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(doctorProfileRepository.findByUserId(99L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> appService.createOrder(patient, 99L, DESCRIPTION), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40401);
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

    private DoctorProfile onlineDoctor() {
        return DoctorProfile.create(2L, 1L, "主任医师", "呼吸系统常见病",
                new BigDecimal("49.00"), "简介", true, NOW);
    }
}
