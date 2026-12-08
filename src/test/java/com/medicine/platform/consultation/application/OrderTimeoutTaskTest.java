package com.medicine.platform.consultation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.consultation.domain.RefundStatus;

/**
 * 订单超时取消任务测试（Mockito，直接调用包内方法并注入固定时间）。
 */
@ExtendWith(MockitoExtension.class)
class OrderTimeoutTaskTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);
    private static final String DESCRIPTION = "咳嗽三天，晚上加重，想咨询是否需要拍片。";

    @Mock
    private OrderRepository orderRepository;

    private OrderTimeoutTask task;

    @BeforeEach
    void setUp() {
        task = new OrderTimeoutTask(orderRepository);
    }

    @Test
    void cancelsUnpaidOrderPastPaymentDeadline() {
        ConsultationOrder order = unpaidOrder(NOW.minusMinutes(31));
        when(orderRepository.findForTimeout(OrderStatus.PENDING_PAYMENT, NOW.minusMinutes(30),
                OrderTimeoutTask.BATCH_SIZE)).thenReturn(List.of(order));
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_PAYMENT, 0)).thenReturn(true);

        int cancelled = task.cancelTimedOut(OrderStatus.PENDING_PAYMENT, NOW, OrderTimeoutTask.UNPAID_REASON);

        assertThat(cancelled).isEqualTo(1);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getRefundStatus()).isEqualTo(RefundStatus.NONE);
        assertThat(order.getCancelReason()).isEqualTo(OrderTimeoutTask.UNPAID_REASON);
    }

    @Test
    void doesNothingWhenNoOrderIsOverdue() {
        when(orderRepository.findForTimeout(eq(OrderStatus.PENDING_PAYMENT), any(), eq(OrderTimeoutTask.BATCH_SIZE)))
                .thenReturn(List.of());

        int cancelled = task.cancelTimedOut(OrderStatus.PENDING_PAYMENT, NOW, OrderTimeoutTask.UNPAID_REASON);

        assertThat(cancelled).isZero();
        verify(orderRepository, never()).updateWithVersion(any(), any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void skipsOrderChangedConcurrently() {
        ConsultationOrder order = unpaidOrder(NOW.minusMinutes(31));
        when(orderRepository.findForTimeout(OrderStatus.PENDING_PAYMENT, NOW.minusMinutes(30),
                OrderTimeoutTask.BATCH_SIZE)).thenReturn(List.of(order));
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_PAYMENT, 0)).thenReturn(false);

        int cancelled = task.cancelTimedOut(OrderStatus.PENDING_PAYMENT, NOW, OrderTimeoutTask.UNPAID_REASON);

        assertThat(cancelled).isZero();
    }

    @Test
    void cancelsUnacceptedOrderWith24HourDeadlineAndPendingRefund() {
        ConsultationOrder order = paidOrder(NOW.minusHours(26), NOW.minusHours(25).minusMinutes(30));
        when(orderRepository.findForTimeout(OrderStatus.PENDING_ACCEPT, NOW.minusHours(24),
                OrderTimeoutTask.BATCH_SIZE)).thenReturn(List.of(order));
        when(orderRepository.updateWithVersion(order, OrderStatus.PENDING_ACCEPT, 1)).thenReturn(true);

        int cancelled = task.cancelTimedOut(OrderStatus.PENDING_ACCEPT, NOW, OrderTimeoutTask.UNACCEPTED_REASON);

        assertThat(cancelled).isEqualTo(1);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getRefundStatus()).isEqualTo(RefundStatus.PENDING);
    }

    @Test
    void rejectsUnsupportedStatus() {
        assertThatThrownBy(() -> task.cancelTimedOut(OrderStatus.COMPLETED, NOW, "原因"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private ConsultationOrder unpaidOrder(LocalDateTime createdAt) {
        return ConsultationOrder.create("ORD20261208100000", 1L, 2L, DESCRIPTION,
                new BigDecimal("49.00"), createdAt);
    }

    private ConsultationOrder paidOrder(LocalDateTime createdAt, LocalDateTime paidAt) {
        ConsultationOrder order = unpaidOrder(createdAt);
        order.pay(1L, 0, paidAt);
        return order;
    }
}
