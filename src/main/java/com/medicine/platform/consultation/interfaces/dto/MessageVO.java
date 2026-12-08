package com.medicine.platform.consultation.interfaces.dto;

import java.time.LocalDateTime;

import com.medicine.platform.consultation.domain.ConsultationMessage;
import com.medicine.platform.consultation.domain.MessageType;

/**
 * 问诊消息视图对象。TEXT 消息存 content，IMAGE 消息存 imagePath，两者互斥。
 */
public record MessageVO(Long id, Long orderId, Long senderId, MessageType messageType,
                        String content, String imagePath, LocalDateTime sentAt) {

    /**
     * 由消息聚合构建视图对象。
     */
    public static MessageVO from(ConsultationMessage message) {
        boolean text = message.getMessageType() == MessageType.TEXT;
        return new MessageVO(
                message.getId(),
                message.getOrderId(),
                message.getSenderId(),
                message.getMessageType(),
                text ? message.getContent() : null,
                text ? null : message.getContent(),
                message.getSentAt());
    }
}
