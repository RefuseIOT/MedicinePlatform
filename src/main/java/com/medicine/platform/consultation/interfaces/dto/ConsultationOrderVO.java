package com.medicine.platform.consultation.interfaces.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.consultation.domain.RefundStatus;

/**
 * 问诊订单视图对象。Long 与 BigDecimal 由全局 Jackson 配置序列化为字符串，
 * version 为 int 保持数字。
 */
public record ConsultationOrderVO(Long id, String orderNo, OrderStatus status,
                                  BigDecimal consultationFee, Long doctorId, Long patientId,
                                  String doctorName, String patientName,
                                  String illnessDescription,
                                  String cancelReason, RefundStatus refundStatus,
                                  boolean noPrescription, int version,
                                  LocalDateTime paidAt, LocalDateTime acceptedAt,
                                  LocalDateTime completedAt, LocalDateTime createdAt) {

    /**
     * 由订单聚合构建视图对象。
     */
    public static ConsultationOrderVO from(ConsultationOrder order) {
        return new ConsultationOrderVO(
                order.getId(),
                order.getOrderNo(),
                order.getStatus(),
                order.getConsultationFee(),
                order.getDoctorId(),
                order.getPatientId(),
                order.getDoctorName(),
                order.getPatientName(),
                order.getIllnessDescription(),
                order.getCancelReason(),
                order.getRefundStatus(),
                order.isNoPrescription(),
                order.getVersion(),
                order.getPaidAt(),
                order.getAcceptedAt(),
                order.getCompletedAt(),
                order.getCreatedAt());
    }
}
