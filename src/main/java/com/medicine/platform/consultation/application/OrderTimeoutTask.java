package com.medicine.platform.consultation.application;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.consultation.domain.OrderStatus;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 订单超时取消任务。
 *
 * <p>规则见《需求规格说明书》状态机与《系统设计规格说明书》§定时任务：
 * 待支付超过 {@link ConsultationOrder#PAYMENT_TIMEOUT} 的订单取消；
 * 待接诊超过 {@link ConsultationOrder#ACCEPT_TIMEOUT} 的订单取消并置退款待处理。
 * 每批最多处理 {@value #BATCH_SIZE} 条，靠领域聚合的版本号条件更新与在线请求并发安全。</p>
 */
@Component
public class OrderTimeoutTask {

    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutTask.class);

    /** 每批扫描上限，与《系统设计规格说明书》一致。 */
    static final int BATCH_SIZE = 100;

    static final String UNPAID_REASON = "系统超时取消：待支付超过 30 分钟";
    static final String UNACCEPTED_REASON = "系统超时取消：待接诊超过 24 小时";

    private final OrderRepository orderRepository;

    public OrderTimeoutTask(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    /**
     * 每分钟扫描一次待支付订单。
     */
    @Scheduled(
            fixedDelayString = "${consultation.timeout.unpaid-interval-ms:60000}",
            initialDelayString = "${consultation.timeout.initial-delay-ms:30000}")
    public void cancelTimedOutUnpaidOrders() {
        cancelTimedOut(OrderStatus.PENDING_PAYMENT, LocalDateTime.now(), UNPAID_REASON);
    }

    /**
     * 每 10 分钟扫描一次待接诊订单。
     */
    @Scheduled(
            fixedDelayString = "${consultation.timeout.unaccepted-interval-ms:600000}",
            initialDelayString = "${consultation.timeout.initial-delay-ms:30000}")
    public void cancelTimedOutUnacceptedOrders() {
        cancelTimedOut(OrderStatus.PENDING_ACCEPT, LocalDateTime.now(), UNACCEPTED_REASON);
    }

    /**
     * 取消一批超时订单，返回实际取消数量。
     *
     * <p>可用状态仅限 {@code PENDING_PAYMENT} 与 {@code PENDING_ACCEPT}；
     * 并发下版本号被其他请求先改动的订单跳过，不计入取消数。</p>
     *
     * @param now 统一时间基准，便于测试固定时钟
     */
    int cancelTimedOut(OrderStatus status, LocalDateTime now, String reason) {
        if (status != OrderStatus.PENDING_PAYMENT && status != OrderStatus.PENDING_ACCEPT) {
            throw new IllegalArgumentException("只支持取消待支付或待接诊订单：" + status);
        }
        Duration timeout = status == OrderStatus.PENDING_PAYMENT
                ? ConsultationOrder.PAYMENT_TIMEOUT
                : ConsultationOrder.ACCEPT_TIMEOUT;
        List<ConsultationOrder> candidates = orderRepository.findForTimeout(status, now.minus(timeout), BATCH_SIZE);
        int cancelled = 0;
        for (ConsultationOrder order : candidates) {
            int version = order.getVersion();
            try {
                order.cancelBySystem(reason, version, now);
            } catch (BizException ex) {
                log.debug("跳过订单 {}：{}", order.getId(), ex.getMessage());
                continue;
            }
            if (orderRepository.updateWithVersion(order, status, version)) {
                cancelled++;
            } else {
                log.debug("订单 {} 已被并发修改，跳过超时取消", order.getId());
            }
        }
        if (cancelled > 0) {
            log.info("订单超时任务：取消 {} 笔 {} 状态订单", cancelled, status);
        }
        return cancelled;
    }
}
