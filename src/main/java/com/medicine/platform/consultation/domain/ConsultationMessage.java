package com.medicine.platform.consultation.domain;

import java.time.LocalDateTime;
import java.util.Objects;

import com.medicine.platform.common.domain.DomainAssert;

import lombok.Getter;

/**
 * 问诊消息实体。文本与图片共用一张表：TEXT 存正文，IMAGE 存上传文件的相对路径。
 *
 * <p>消息是否可发送由订单状态决定（问诊中可发、结束后只读），该规则在 application 层
 * 结合订单聚合校验；本实体只保证消息自身的字段合法。</p>
 */
@Getter
public class ConsultationMessage {

    public static final int TEXT_MAX_LENGTH = 1000;
    public static final int IMAGE_PATH_MAX_LENGTH = 500;

    private Long id;
    private Long orderId;
    private Long senderId;
    private MessageType messageType;
    private String content;
    private LocalDateTime sentAt;

    private ConsultationMessage() {
    }

    public static ConsultationMessage create(Long orderId, Long senderId, MessageType messageType,
                                             String content, LocalDateTime now) {
        DomainAssert.positive(orderId, "订单");
        DomainAssert.positive(senderId, "发送人");
        Objects.requireNonNull(messageType, "messageType");
        Objects.requireNonNull(now, "now");

        int maxLength = messageType == MessageType.TEXT ? TEXT_MAX_LENGTH : IMAGE_PATH_MAX_LENGTH;
        String normalizedContent = DomainAssert.text(content, "消息内容", 1, maxLength);

        ConsultationMessage message = new ConsultationMessage();
        message.orderId = orderId;
        message.senderId = senderId;
        message.messageType = messageType;
        message.content = normalizedContent;
        message.sentAt = now;
        return message;
    }

    public static ConsultationMessage reconstitute(Long id, Long orderId, Long senderId,
                                                   MessageType messageType, String content,
                                                   LocalDateTime sentAt) {
        ConsultationMessage message = new ConsultationMessage();
        message.id = id;
        message.orderId = orderId;
        message.senderId = senderId;
        message.messageType = Objects.requireNonNull(messageType, "messageType");
        message.content = content;
        message.sentAt = sentAt;
        return message;
    }
}
