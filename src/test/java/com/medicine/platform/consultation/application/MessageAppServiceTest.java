package com.medicine.platform.consultation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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

import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.ConsultationMessage;
import com.medicine.platform.consultation.domain.ConsultationOrder;
import com.medicine.platform.consultation.domain.MessageRepository;
import com.medicine.platform.consultation.domain.MessageType;
import com.medicine.platform.consultation.domain.OrderRepository;

/**
 * 问诊消息应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class MessageAppServiceTest {

    private static final String DESCRIPTION = "咳嗽三天，晚上加重，想咨询是否需要拍片。";
    private static final BigDecimal FEE = new BigDecimal("49.00");

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private MessageRepository messageRepository;
    @Mock
    private MessageQueryPort messageQueryPort;

    private MessageAppService messageAppService;

    @BeforeEach
    void setUp() {
        messageAppService = new MessageAppService(orderRepository, messageRepository, messageQueryPort);
    }

    @Test
    void patientSendsTextMessage() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientIdForUpdate(10L, 1L)).thenReturn(Optional.of(inConsultationOrder()));

        ConsultationMessage message = messageAppService.sendMessage(patient, 10L, MessageType.TEXT, "医生您好", null);

        assertThat(message.getOrderId()).isEqualTo(10L);
        assertThat(message.getSenderId()).isEqualTo(1L);
        assertThat(message.getMessageType()).isEqualTo(MessageType.TEXT);
        assertThat(message.getContent()).isEqualTo("医生您好");
        verify(messageRepository).append(message);
    }

    @Test
    void doctorSendsImageMessage() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(inConsultationOrder()));

        ConsultationMessage message = messageAppService.sendMessage(doctor, 10L, MessageType.IMAGE, null, "/uploads/1.jpg");

        assertThat(message.getSenderId()).isEqualTo(2L);
        assertThat(message.getMessageType()).isEqualTo(MessageType.IMAGE);
        assertThat(message.getContent()).isEqualTo("/uploads/1.jpg");
        verify(messageRepository).append(message);
    }

    @Test
    void sendMessageRejectsNonParticipant() {
        CurrentUser admin = new CurrentUser(4L, Role.ADMIN, "管理员");

        BizException exception = catchThrowableOfType(
                () -> messageAppService.sendMessage(admin, 10L, MessageType.TEXT, "你好", null),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(messageRepository, never()).append(any());
    }

    @Test
    void sendMessageRejectsWhenPatientDoesNotOwnOrder() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientIdForUpdate(10L, 1L)).thenReturn(Optional.empty());

        BizException exception = catchThrowableOfType(
                () -> messageAppService.sendMessage(patient, 10L, MessageType.TEXT, "你好", null),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(messageRepository, never()).append(any());
    }

    @Test
    void patientCannotSendWhilePaymentPending() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientIdForUpdate(10L, 1L)).thenReturn(Optional.of(pendingOrder()));

        BizException exception = catchThrowableOfType(
                () -> messageAppService.sendMessage(patient, 10L, MessageType.TEXT, "你好", null),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(messageRepository, never()).append(any());
    }

    @Test
    void doctorCannotSendBeforeAccepting() {
        CurrentUser doctor = new CurrentUser(2L, Role.DOCTOR, "医生");
        when(orderRepository.findByIdAndDoctorIdForUpdate(10L, 2L)).thenReturn(Optional.of(pendingAcceptOrder()));

        BizException exception = catchThrowableOfType(
                () -> messageAppService.sendMessage(doctor, 10L, MessageType.TEXT, "你好", null),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(messageRepository, never()).append(any());
    }

    @Test
    void sendMessageRejectsWhenOrderCompleted() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientIdForUpdate(10L, 1L)).thenReturn(Optional.of(completedOrder()));

        BizException exception = catchThrowableOfType(
                () -> messageAppService.sendMessage(patient, 10L, MessageType.TEXT, "你好", null),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40901);
        verify(messageRepository, never()).append(any());
    }

    @Test
    void sendMessageRejectsTextTooLong() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientIdForUpdate(10L, 1L)).thenReturn(Optional.of(inConsultationOrder()));
        String tooLong = "x".repeat(ConsultationMessage.TEXT_MAX_LENGTH + 1);

        BizException exception = catchThrowableOfType(
                () -> messageAppService.sendMessage(patient, 10L, MessageType.TEXT, tooLong, null),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
        verify(messageRepository, never()).append(any());
    }

    @Test
    void sendMessageRejectsPrivateContactInfo() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientIdForUpdate(10L, 1L)).thenReturn(Optional.of(inConsultationOrder()));

        BizException exception = catchThrowableOfType(
                () -> messageAppService.sendMessage(patient, 10L, MessageType.TEXT,
                        "加我微信 drwang2026 详聊", null),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40002);
        assertThat(exception.getMessage()).contains("平台内沟通");
        verify(messageRepository, never()).append(any());
    }

    @Test
    void listMessagesPaginates() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(inConsultationOrder()));
        ConsultationMessage message = message(1L, "你好");
        when(messageQueryPort.listMessages(10L, 2, 10))
                .thenReturn(PageResponse.of(List.of(message), 2, 10, 25));

        PageResponse<ConsultationMessage> result = messageAppService.listMessages(patient, 10L, 2, 10);

        assertThat(result.page()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(10);
        assertThat(result.total()).isEqualTo(25);
        assertThat(result.items()).containsExactly(message);
        verify(messageQueryPort).listMessages(10L, 2, 10);
    }

    @Test
    void listMessagesAllowedAfterOrderCompleted() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(completedOrder()));
        ConsultationMessage message = message(1L, "历史消息");
        when(messageQueryPort.listMessages(10L, 1, 50))
                .thenReturn(PageResponse.of(List.of(message), 1, 50, 1));

        PageResponse<ConsultationMessage> result = messageAppService.listMessages(patient, 10L, 1, 50);

        assertThat(result.items()).containsExactly(message);
        assertThat(result.total()).isEqualTo(1);
        verify(messageQueryPort).listMessages(10L, 1, 50);
    }

    private ConsultationOrder inConsultationOrder() {
        ConsultationOrder order = ConsultationOrder.create("ORD20261207000001", 1L, 2L, DESCRIPTION, FEE, LocalDateTime.now());
        order.pay(1L, 0, LocalDateTime.now());
        order.accept(2L, 1, LocalDateTime.now());
        return order;
    }

    private ConsultationOrder pendingOrder() {
        return ConsultationOrder.create("ORD20261207000001", 1L, 2L, DESCRIPTION, FEE, LocalDateTime.now());
    }

    private ConsultationOrder pendingAcceptOrder() {
        ConsultationOrder order = pendingOrder();
        order.pay(1L, 0, LocalDateTime.now());
        return order;
    }

    private ConsultationOrder completedOrder() {
        ConsultationOrder order = inConsultationOrder();
        order.finish(2L, true, false, 2, LocalDateTime.now());
        return order;
    }

    private ConsultationMessage message(Long id, String content) {
        return ConsultationMessage.reconstitute(id, 10L, 1L, MessageType.TEXT, content, LocalDateTime.now());
    }

    @Test
    void messageWindowUsesParticipantOrderAndCursor() {
        CurrentUser patient = new CurrentUser(1L, Role.PATIENT, "患者");
        when(orderRepository.findByIdAndPatientId(10L, 1L)).thenReturn(Optional.of(inConsultationOrder()));
        messageAppService.window(patient, 10L, 101L, true, 50);
        verify(messageQueryPort).window(10L, 101L, true, 50);
    }
}
