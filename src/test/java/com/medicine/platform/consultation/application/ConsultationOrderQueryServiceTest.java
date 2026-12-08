package com.medicine.platform.consultation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.common.api.PageQuery;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderStatus;

/**
 * 问诊订单查询应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class ConsultationOrderQueryServiceTest {

    private static final String DESCRIPTION = "咳嗽三天，晚上加重，想咨询是否需要拍片。";

    @Mock
    private OrderQueryPort orderQueryPort;

    private ConsultationOrderQueryService queryService;

    @BeforeEach
    void setUp() {
        queryService = new ConsultationOrderQueryService(orderQueryPort);
    }

    @Test
    void listOrdersForPatientFiltersByPatientId() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        ConsultationOrder order = order();
        when(orderQueryPort.listOrders(1L, null, null, 1, 20))
                .thenReturn(PageResponse.of(List.of(order), 1, 20, 1));

        PageResponse<ConsultationOrder> result = queryService.listOrders(patient, null, 1, 20);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items()).containsExactly(order);
        verify(orderQueryPort).listOrders(1L, null, null, 1, 20);
    }

    @Test
    void getOrderForAnotherPatientReturns40401() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderQueryPort.findOrder(99L, 1L, null)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> queryService.getOrder(patient, 99L), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40401);
    }

    @Test
    void listOrdersForDoctorFiltersByDoctorId() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        ConsultationOrder order = order();
        when(orderQueryPort.listOrders(null, 2L, null, 1, 20))
                .thenReturn(PageResponse.of(List.of(order), 1, 20, 1));

        PageResponse<ConsultationOrder> result = queryService.listOrders(doctor, null, 1, 20);

        assertThat(result.items()).containsExactly(order);
        verify(orderQueryPort).listOrders(null, 2L, null, 1, 20);
    }

    @Test
    void listOrdersPassesPaginationAndStatus() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderQueryPort.listOrders(1L, null, OrderStatus.PENDING_PAYMENT, 2, 10))
                .thenReturn(PageResponse.of(List.of(), 2, 10, 0));

        PageResponse<ConsultationOrder> result = queryService.listOrders(patient, "PENDING_PAYMENT", 2, 10);

        assertThat(result.page()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.total()).isEqualTo(0);
        verify(orderQueryPort).listOrders(1L, null, OrderStatus.PENDING_PAYMENT, 2, 10);
    }

    @Test
    void listOrdersReturnsEmptyPage() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderQueryPort.listOrders(1L, null, null, 1, 20))
                .thenReturn(PageResponse.of(List.of(), 1, 20, 0));

        PageResponse<ConsultationOrder> result = queryService.listOrders(patient, null, 1, 20);

        assertThat(result.items()).isEmpty();
        assertThat(result.total()).isEqualTo(0);
    }

    @Test
    void listOrdersClampsNonPositivePageAndOversizedSize() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderQueryPort.listOrders(1L, null, null, 1, PageQuery.MAX_SIZE))
                .thenReturn(PageResponse.of(List.of(), 1, PageQuery.MAX_SIZE, 0));

        PageResponse<ConsultationOrder> result = queryService.listOrders(patient, null, 0, 1000);

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(PageQuery.MAX_SIZE);
        verify(orderQueryPort).listOrders(1L, null, null, 1, PageQuery.MAX_SIZE);
    }

    private ConsultationOrder order() {
        return ConsultationOrder.create("ORD20261206000001", 1L, 2L, DESCRIPTION,
                new BigDecimal("49.00"), LocalDateTime.now());
    }
}
