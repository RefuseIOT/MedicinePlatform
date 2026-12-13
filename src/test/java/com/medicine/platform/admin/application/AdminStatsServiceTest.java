package com.medicine.platform.admin.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.medicine.platform.admin.interfaces.AdminStatsController;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.audit.OperationResult;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;

/**
 * 管理员统计与审计查询应用服务测试（Mockito，不起 Spring）。
 */
@ExtendWith(MockitoExtension.class)
class AdminStatsServiceTest {

    @Mock
    private StatQueryPort statQueryPort;
    @Mock
    private AuditLogQueryPort auditLogQueryPort;

    private AdminStatsService adminStatsService;

    @BeforeEach
    void setUp() {
        adminStatsService = new AdminStatsService(statQueryPort, auditLogQueryPort);
    }

    @Test
    void getOverviewMapsAggregatesAndRates() {
        StatsSnapshot snapshot = new StatsSnapshot(
                10L,
                Map.of("COMPLETED", 6L, "CANCELLED", 4L),
                20L,
                Map.of("DRAFT", 10L, "REJECTED", 2L, "PENDING_DISPENSING", 3L, "DISPENSED", 5L));
        when(statQueryPort.snapshot(any(), any())).thenReturn(snapshot);

        StatsOverview result = adminStatsService.getOverview(admin(), "2026-12-01", "2026-12-08");

        assertThat(result.orderTotal()).isEqualTo(10L);
        assertThat(result.orderStatusCounts()).containsEntry("COMPLETED", 6L)
                .containsEntry("PENDING_PAYMENT", 0L);
        assertThat(result.prescriptionTotal()).isEqualTo(20L);
        assertThat(result.prescriptionStatusCounts()).containsEntry("REJECTED", 2L)
                .containsEntry("PENDING_REVIEW", 0L);
        // 驳回率 = 2 / (2 + 3 + 5) = 0.2000；核销率 = 5 / (3 + 5) = 0.6250
        assertThat(result.rejectionRate()).isEqualByComparingTo("0.2000");
        assertThat(result.dispenseRate()).isEqualByComparingTo("0.6250");
    }

    @Test
    void getOverviewRejectsNonAdmin() {
        BizException exception = catchThrowableOfType(
                () -> adminStatsService.getOverview(patient(), null, null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(statQueryPort, never()).snapshot(any(), any());
    }

    @Test
    void listAuditLogsFiltersAndPaginates() {
        PageResponse<AuditEntry> page = PageResponse.of(List.of(), 2, 10, 0);
        when(auditLogQueryPort.search(any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(page);

        PageResponse<AuditEntry> result = adminStatsService.listAuditLogs(
                admin(), "PRESCRIPTION_APPROVE", "PHARMACIST", "2026-12-01", "2026-12-08", 2, 10);

        assertThat(result.total()).isEqualTo(0);
        verify(auditLogQueryPort).search("PRESCRIPTION_APPROVE", "PHARMACIST",
                LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2026, 12, 9, 0, 0), 2, 10);
    }

    @Test
    void auditPageKeepsIdentityAndRoleWhenNamesRepeatOrAreMissing() {
        List<AuditEntry> entries = List.of(
                entry(1L, 101L, "DOCTOR", "李明"),
                entry(2L, 102L, "PATIENT", "李明"),
                entry(3L, 103L, "PATIENT", null),
                entry(4L, null, "SYSTEM", null));
        when(auditLogQueryPort.search(any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(PageResponse.of(entries, 2, 4, 8));

        var result = new AdminStatsController(adminStatsService)
                .auditLogs(null, null, null, null, 2, 4, admin()).data();

        assertThat(result.page()).isEqualTo(2);
        assertThat(result.items()).extracting("operatorName").containsExactly("李明", "李明", null, null);
        assertThat(result.items()).extracting("operatorId").containsExactly(101L, 102L, 103L, null);
        assertThat(result.items()).extracting("actorRole").containsExactly("DOCTOR", "PATIENT", "PATIENT", "SYSTEM");
    }

    private AuditEntry entry(Long id, Long operatorId, String role, String name) {
        OperationLog log = new OperationLog(id, null, operatorId, role, "LOGIN", "USER",
                null, OperationResult.SUCCESS, null, null, null, LocalDateTime.now());
        return new AuditEntry(log, name);
    }

    @Test
    void listAuditLogsRejectsNonAdmin() {
        BizException exception = catchThrowableOfType(
                () -> adminStatsService.listAuditLogs(patient(), null, null, null, null, 1, 20),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40301);
        verify(auditLogQueryPort, never()).search(any(), any(), any(), any(), anyInt(), anyInt());
    }

    @ParameterizedTest
    @CsvSource({
            "2024-03-01, 2024-02-01T00:00, 2024-03-02T00:00",
            "2026-01-10, 2025-12-12T00:00, 2026-01-11T00:00"
    })
    void missingStartIncludesExactlyThirtyCalendarDaysForBothQueries(
            String to, LocalDateTime start, LocalDateTime endExclusive) {
        when(statQueryPort.snapshot(any(), any())).thenReturn(new StatsSnapshot(0, Map.of(), 0, Map.of()));
        when(auditLogQueryPort.search(any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(PageResponse.of(List.of(), 1, 20, 0));

        adminStatsService.getOverview(admin(), null, to);
        adminStatsService.listAuditLogs(admin(), null, null, " ", to, 1, 20);

        verify(statQueryPort).snapshot(start, endExclusive);
        verify(auditLogQueryPort).search(null, null, start, endExclusive, 1, 20);
    }

    @Test
    void explicitSameDayIncludesOnlyThatDay() {
        when(statQueryPort.snapshot(any(), any())).thenReturn(new StatsSnapshot(0, Map.of(), 0, Map.of()));
        adminStatsService.getOverview(admin(), "2026-12-31", "2026-12-31");
        verify(statQueryPort).snapshot(LocalDateTime.of(2026, 12, 31, 0, 0),
                LocalDateTime.of(2027, 1, 1, 0, 0));
    }

    @Test
    void getOverviewRejectsInvalidDate() {
        BizException exception = catchThrowableOfType(
                () -> adminStatsService.getOverview(admin(), "2026-13-01", null), BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
        verify(statQueryPort, never()).snapshot(any(), any());
    }

    @Test
    void getOverviewRejectsFromAfterTo() {
        BizException exception = catchThrowableOfType(
                () -> adminStatsService.getOverview(admin(), "2026-12-10", "2026-12-01"),
                BizException.class);

        assertThat(exception.getCode()).isEqualTo(40001);
        verify(statQueryPort, never()).snapshot(any(), any());
    }

    private CurrentUser admin() {
        return new CurrentUser(6L, Role.ADMIN, "管理员");
    }

    private CurrentUser patient() {
        return new CurrentUser(3L, Role.PATIENT, "患者");
    }
}
