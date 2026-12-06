package com.medicine.platform.consultation.interfaces.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderStatus;

/**
 * 问诊订单视图对象。Long 与 BigDecimal 由全局 Jackson 配置序列化为字符串。
 */
public record ConsultationOrderVO(Long id, String orderNo, OrderStatus status,
                                  BigDecimal consultationFee, Long doctorId,
                                  LocalDateTime createdAt) {

    /**
     * 由订单聚合构建视图对象。
     */
    public static ConsultationOrderVO from(ConsultationOrder order) {
        return new ConsultationOrderVO(order.getId(), order.getOrderNo(), order.getStatus(),
                order.getConsultationFee(), order.getDoctorId(), order.getCreatedAt());
    }
}
