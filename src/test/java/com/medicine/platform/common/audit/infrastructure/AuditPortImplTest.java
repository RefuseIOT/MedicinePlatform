package com.medicine.platform.common.audit.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.audit.OperationResult;

/**
 * 审计写入端口实现测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class AuditPortImplTest {

    @Mock
    private AuditLogMapper auditLogMapper;

    private AuditPortImpl auditPort;

    @BeforeEach
    void setUp() {
        auditPort = new AuditPortImpl(auditLogMapper, new ObjectMapper());
    }

    @AfterEach
    void clearMdc() {
        MDC.remove("traceId");
    }

    @Test
    void recordSerializesDetailAndMapsFields() {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("from", "PENDING_REVIEW");
        detail.put("to", "PENDING_DISPENSING");
        OperationLog log = new OperationLog(null, null, 5L, "PHARMACIST", "PRESCRIPTION_APPROVE",
                "PRESCRIPTION", 1L, OperationResult.SUCCESS, "127.0.0.1", "ua", detail,
                LocalDateTime.of(2026, 12, 8, 10, 0));

        auditPort.record(log);

        ArgumentCaptor<AuditLogRow> captor = ArgumentCaptor.forClass(AuditLogRow.class);
        verify(auditLogMapper).insert(captor.capture());
        AuditLogRow row = captor.getValue();
        assertThat(row.getOperatorId()).isEqualTo(5L);
        assertThat(row.getActorRole()).isEqualTo("PHARMACIST");
        assertThat(row.getAction()).isEqualTo("PRESCRIPTION_APPROVE");
        assertThat(row.getTargetType()).isEqualTo("PRESCRIPTION");
        assertThat(row.getTargetId()).isEqualTo(1L);
        assertThat(row.getResult()).isEqualTo("SUCCESS");
        assertThat(row.getClientIp()).isEqualTo("127.0.0.1");
        assertThat(row.getUserAgent()).isEqualTo("ua");
        assertThat(row.getDetail()).isEqualTo("{\"from\":\"PENDING_REVIEW\",\"to\":\"PENDING_DISPENSING\"}");
        assertThat(row.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 8, 10, 0));
    }

    @Test
    void recordReadsTraceIdFromMdc() {
        MDC.put("traceId", "trace-123");
        OperationLog log = new OperationLog(null, null, 5L, "PHARMACIST", "PRESCRIPTION_APPROVE",
                "PRESCRIPTION", 1L, OperationResult.SUCCESS, null, null, null,
                LocalDateTime.of(2026, 12, 8, 10, 0));

        auditPort.record(log);

        ArgumentCaptor<AuditLogRow> captor = ArgumentCaptor.forClass(AuditLogRow.class);
        verify(auditLogMapper).insert(captor.capture());
        assertThat(captor.getValue().getTraceId()).isEqualTo("trace-123");
        assertThat(captor.getValue().getDetail()).isNull();
    }

    @Test
    void recordPassesNullTraceIdWhenMdcAbsent() {
        OperationLog log = new OperationLog(null, null, 5L, "PHARMACIST", "PRESCRIPTION_APPROVE",
                "PRESCRIPTION", 1L, OperationResult.SUCCESS, null, null, null,
                LocalDateTime.of(2026, 12, 8, 10, 0));

        auditPort.record(log);

        ArgumentCaptor<AuditLogRow> captor = ArgumentCaptor.forClass(AuditLogRow.class);
        verify(auditLogMapper).insert(captor.capture());
        assertThat(captor.getValue().getTraceId()).isNull();
    }
}
