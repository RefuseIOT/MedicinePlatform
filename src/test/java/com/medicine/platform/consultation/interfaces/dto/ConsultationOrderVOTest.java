package com.medicine.platform.consultation.interfaces.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.consultation.domain.RefundStatus;

/**
 * 问诊订单视图对象映射测试。
 */
class ConsultationOrderVOTest {

    @Test
    void fromMapsAllFields() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 6, 10, 0);
        ConsultationOrder order = ConsultationOrder.create("ORD20261206000001", 1L, 2L,
                "咳嗽三天，晚上加重，想咨询是否需要拍片。", new BigDecimal("49.00"), now);
        order.pay(1L, 0, now.plusMinutes(5));
        order.accept(2L, 1, now.plusHours(1));
        order.finish(2L, true, false, 2, now.plusHours(2));

        ConsultationOrderVO vo = ConsultationOrderVO.from(order);

        assertThat(vo.id()).isNull();
        assertThat(vo.orderNo()).isEqualTo("ORD20261206000001");
        assertThat(vo.status()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(vo.consultationFee()).isEqualTo(new BigDecimal("49.00"));
        assertThat(vo.doctorId()).isEqualTo(2L);
        assertThat(vo.patientId()).isEqualTo(1L);
        assertThat(vo.cancelReason()).isNull();
        assertThat(vo.refundStatus()).isEqualTo(RefundStatus.NONE);
        assertThat(vo.noPrescription()).isTrue();
        assertThat(vo.version()).isEqualTo(3);
        assertThat(vo.paidAt()).isEqualTo(now.plusMinutes(5));
        assertThat(vo.acceptedAt()).isEqualTo(now.plusHours(1));
        assertThat(vo.completedAt()).isEqualTo(now.plusHours(2));
        assertThat(vo.createdAt()).isEqualTo(now);
    }
}
