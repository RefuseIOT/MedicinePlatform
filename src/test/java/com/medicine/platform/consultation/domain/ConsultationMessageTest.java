package com.medicine.platform.consultation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.medicine.platform.common.exception.BizException;

/**
 * 问诊消息内容边界测试。
 */
class ConsultationMessageTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 10, 0);

    @Test
    void textAtMaxLengthIsAccepted() {
        String content = "咳".repeat(1000);
        ConsultationMessage message = ConsultationMessage.create(1L, 1L, MessageType.TEXT, content, NOW);
        assertThat(message.getContent()).hasSize(1000);
        assertThat(message.getMessageType()).isEqualTo(MessageType.TEXT);
    }

    @Test
    void textOverMaxLengthIsRejected() {
        String content = "咳".repeat(1001);
        BizException exception = catchThrowableOfType(
                () -> ConsultationMessage.create(1L, 1L, MessageType.TEXT, content, NOW),
                BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void imagePathOverMaxLengthIsRejected() {
        String path = "a".repeat(501);
        BizException exception = catchThrowableOfType(
                () -> ConsultationMessage.create(1L, 1L, MessageType.IMAGE, path, NOW),
                BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void blankContentIsRejected() {
        BizException exception = catchThrowableOfType(
                () -> ConsultationMessage.create(1L, 1L, MessageType.TEXT, "   ", NOW),
                BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void missingMessageTypeIsRejectedAsBadRequest() {
        BizException exception = catchThrowableOfType(
                () -> ConsultationMessage.create(1L, 1L, null, "hello", NOW),
                BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void reconstituteKeepsContent() {
        ConsultationMessage message = ConsultationMessage.reconstitute(10L, 1L, 2L,
                MessageType.IMAGE, "uploads/a.png", NOW);
        assertThat(message.getId()).isEqualTo(10L);
        assertThat(message.getContent()).isEqualTo("uploads/a.png");
    }
}
