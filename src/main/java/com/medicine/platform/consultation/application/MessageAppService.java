package com.medicine.platform.consultation.application;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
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

    /**
     * 防私下交易：手机号、微信号、QQ、外链在问诊消息里一律拦截。
     *
     * <p>只做「命中即拒绝」的粗筛，不追求识别所有变体；目的是把交易引导回平台，
     * 同时作为一个可演示的安全测试点（见《验收清单》安全类）。</p>
     */
    private static final Pattern PRIVATE_CONTACT = Pattern.compile(
            "1[3-9]\\d{9}"
                    + "|(?:微信|weixin|wechat|vx|wx)\\s*[:：]?\\s*[A-Za-z][A-Za-z0-9_-]{4,}"
                    + "|(?:qq)\\s*[:：]?\\s*\\d{5,}"
                    + "|https?://|www\\.",
            Pattern.CASE_INSENSITIVE);

    static final String SENSITIVE_MESSAGE =
            "消息包含手机号、微信号或外部链接，为保护双方隐私请留在平台内沟通";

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
        if (!canSend(order, currentUser.role())) {
            throw new BizException(ErrorCode.CONFLICT.getCode(), "当前订单状态不能发送消息");
        }
        String value = messageType == MessageType.TEXT ? content : imagePath;
        if (messageType == MessageType.TEXT && content != null
                && PRIVATE_CONTACT.matcher(content).find()) {
            throw new BizException(ErrorCode.INVALID_ARGUMENT.getCode(), SENSITIVE_MESSAGE);
        }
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
        if (!canSend(order, currentUser.role())) {
            throw new BizException(ErrorCode.CONFLICT.getCode(), "当前订单状态不能发送图片");
        }
        return order;
    }

    /**
     * 患者下单后、医生接诊前也可以先发消息（急症场景）；
     * 医生在待接诊阶段可直接回复，双方都不必等到“问诊中”。
     * 已完成/已取消订单只读。
     */
    private boolean canSend(ConsultationOrder order, Role role) {
        return switch (role) {
            case PATIENT -> order.getStatus() == OrderStatus.PENDING_PAYMENT
                    || order.getStatus() == OrderStatus.PENDING_ACCEPT
                    || order.getStatus() == OrderStatus.IN_CONSULTATION;
            case DOCTOR -> order.getStatus() == OrderStatus.PENDING_ACCEPT
                    || order.getStatus() == OrderStatus.IN_CONSULTATION;
            default -> false;
        };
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
