package com.medicine.platform.consultation.application;

import java.time.LocalDateTime;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.consultation.domain.ConsultationMessage;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.MessageRepository;
import com.medicine.platform.consultation.domain.MessageType;
import com.medicine.platform.consultation.domain.OrderRepository;
import com.medicine.platform.consultation.domain.OrderStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 问诊消息应用服务：校验参与者与订单状态后发送或查询图文消息。
 */
@Service
public class MessageAppService {

    private final OrderRepository orderRepository;
    private final MessageRepository messageRepository;
    private final MessageQueryPort messageQueryPort;

    public MessageAppService(OrderRepository orderRepository, MessageRepository messageRepository,
                             MessageQueryPort messageQueryPort) {
        this.orderRepository = orderRepository;
        this.messageRepository = messageRepository;
        this.messageQueryPort = messageQueryPort;
    }

    /**
     * 分页查询订单消息：仅患者本人与接诊医生可见，订单结束后仍可查看。
     */
    public PageResponse<ConsultationMessage> listMessages(CurrentUser currentUser, Long orderId,
                                                          int page, int size) {
        findParticipantOrder(currentUser, orderId);
        return messageQueryPort.listMessages(orderId, page, size);
    }

    /**
     * 发送消息：仅问诊中订单的患者本人与接诊医生可发。
     */
    @Transactional
    public ConsultationMessage sendMessage(CurrentUser currentUser, Long orderId,
                                           MessageType messageType, String content, String imagePath) {
        ConsultationOrder order = findParticipantOrder(currentUser, orderId);
        if (order.getStatus() != OrderStatus.IN_CONSULTATION) {
            throw new BizException(ErrorCode.CONFLICT.getCode(), "订单不在问诊中，不能发送消息");
        }
        String value = messageType == MessageType.TEXT ? content : imagePath;
        int maxLength = messageType == MessageType.TEXT
                ? ConsultationMessage.TEXT_MAX_LENGTH : ConsultationMessage.IMAGE_PATH_MAX_LENGTH;
        if (value != null && value.trim().length() > maxLength) {
            throw new BizException(ErrorCode.BAD_REQUEST);
        }
        ConsultationMessage message = ConsultationMessage.create(orderId, currentUser.userId(),
                messageType, value, LocalDateTime.now());
        messageRepository.append(message);
        return message;
    }

    /**
     * 取当前用户可参与的问诊订单；查不到即视为归属越权，返回 403/40301（ADR-012）。
     */
    /**
     * 供接口层复用：当前用户必须是该订单的参与者（归属校验在 SQL 里做）。
     */
    public ConsultationOrder requireParticipant(CurrentUser currentUser, Long orderId) {
        return findParticipantOrder(currentUser, orderId);
    }

    /**
     * 上传图片前的前置校验：必须是参与者，且订单仍在问诊中。
     */
    public ConsultationOrder requireWritableOrder(CurrentUser currentUser, Long orderId) {
        ConsultationOrder order = findParticipantOrder(currentUser, orderId);
        if (order.getStatus() != OrderStatus.IN_CONSULTATION) {
            throw new BizException(ErrorCode.CONFLICT.getCode(), "订单不在问诊中，不能发送图片");
        }
        return order;
    }

    private ConsultationOrder findParticipantOrder(CurrentUser currentUser, Long orderId) {
        return switch (currentUser.role()) {
            case PATIENT -> orderRepository.findByIdAndPatientId(orderId, currentUser.userId())
                    .orElseThrow(BizException::accessDenied);
            case DOCTOR -> orderRepository.findByIdAndDoctorId(orderId, currentUser.userId())
                    .orElseThrow(BizException::accessDenied);
            // 药师与管理员不是问诊参与者，同样按归属越权处理，不再返回 404。
            default -> throw BizException.accessDenied();
        };
    }
}
