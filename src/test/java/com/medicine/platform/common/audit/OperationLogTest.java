package com.medicine.platform.common.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.medicine.platform.common.exception.BizException;

/**
 * 操作日志实体的字段校验与脱敏约定测试。
 */
class OperationLogTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 10, 0);

    @Test
    void validLogKeepsFieldsAndTrimsTraceId() {
        OperationLog log = new OperationLog(null, " trace-1 ", 1L, "PATIENT", "ORDER_CREATE",
                "ORDER", 100L, OperationResult.SUCCESS, "127.0.0.1", "UA",
                Map.of("fee", "49.00"), NOW);

        assertThat(log.traceId()).isEqualTo("trace-1");
        assertThat(log.action()).isEqualTo("ORDER_CREATE");
        assertThat(log.result()).isEqualTo(OperationResult.SUCCESS);
        assertThat(log.detail()).containsEntry("fee", "49.00");
        assertThatThrownBy(() -> log.detail().put("x", "y"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void blankActionIsRejected() {
        BizException exception = catchThrowableOfType(() -> new OperationLog(null, null, 1L,
                "PATIENT", " ", null, null, OperationResult.SUCCESS, null, null, null, NOW),
                BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void blankActorRoleIsRejected() {
        BizException exception = catchThrowableOfType(() -> new OperationLog(null, null, 1L,
                " ", "ORDER_CREATE", null, null, OperationResult.SUCCESS, null, null, null, NOW),
                BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void unknownActorRoleIsRejectedBeforeDatabase() {
        BizException exception = catchThrowableOfType(() -> new OperationLog(null, null, 1L,
                "HACKER", "ORDER_CREATE", null, null, OperationResult.SUCCESS,
                null, null, null, NOW), BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void nullResultIsRejectedAsBusinessError() {
        BizException exception = catchThrowableOfType(() -> new OperationLog(null, null, 1L,
                "PATIENT", "ORDER_CREATE", null, null, null, null, null, null, NOW),
                BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void nullCreatedAtIsRejectedAsBusinessError() {
        BizException exception = catchThrowableOfType(() -> new OperationLog(null, null, 1L,
                "PATIENT", "ORDER_CREATE", null, null, OperationResult.SUCCESS, null, null, null, null),
                BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }

    @Test
    void unknownTargetTypeIsRejectedBeforeDatabase() {
        BizException exception = catchThrowableOfType(() -> new OperationLog(null, null, 1L,
                "PATIENT", "ORDER_CREATE", "HACKER", 100L, OperationResult.SUCCESS,
                null, null, null, NOW), BizException.class);
        assertThat(exception.getCode()).isEqualTo(40002);
    }
}
