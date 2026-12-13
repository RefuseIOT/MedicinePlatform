package com.medicine.platform.admin.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.medicine.platform.common.api.ErrorCode;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.exception.BizException;
import com.medicine.platform.common.security.CurrentUser;
import com.medicine.platform.common.security.Role;
import com.medicine.platform.consultation.domain.OrderStatus;
import com.medicine.platform.prescription.domain.PrescriptionStatus;

import org.springframework.stereotype.Service;

/**
 * 管理员统计与审计查询应用服务：角色校验、日期解析与指标组装。
 *
 * <p>指标口径（与需求 UC-17 一致）：</p>
 * <ul>
 *   <li>驳回率 = REJECTED 处方数 / 已审方处方数（REJECTED + PENDING_DISPENSING + DISPENSED）</li>
 *   <li>核销率 = DISPENSED 处方数 / 曾通过审核的处方数（PENDING_DISPENSING + DISPENSED）</li>
 * </ul>
 * <p>分母为 0 时返回 0；比率保留 4 位小数，取值范围 [0, 1]。</p>
 */
@Service
public class AdminStatsService {

    private static final int DEFAULT_RANGE_DAYS = 30;

    private final StatQueryPort statQueryPort;
    private final AuditLogQueryPort auditLogQueryPort;

    public AdminStatsService(StatQueryPort statQueryPort, AuditLogQueryPort auditLogQueryPort) {
        this.statQueryPort = statQueryPort;
        this.auditLogQueryPort = auditLogQueryPort;
    }

    /**
     * 查询统计概览：仅管理员可看，from/to 可选（缺省最近 30 天），按 created_at 过滤。
     */
    public StatsOverview getOverview(CurrentUser currentUser, String from, String to) {
        requireAdmin(currentUser);
        Range range = parseRange(from, to);
        StatsSnapshot snapshot = statQueryPort.snapshot(range.from(), range.to());
        return toOverview(snapshot);
    }

    /**
     * 分页查询审计日志：仅管理员可看，按 created_at 倒序。
     */
    public PageResponse<OperationLog> listAuditLogs(CurrentUser currentUser, String action,
                                                    String actorRole, String from, String to,
                                                    int page, int size) {
        requireAdmin(currentUser);
        Range range = parseRange(from, to);
        String normalizedAction = (action == null || action.isBlank())
                ? null : action.trim().toUpperCase(Locale.ROOT);
        String normalizedRole = (actorRole == null || actorRole.isBlank())
                ? null : actorRole.trim().toUpperCase(Locale.ROOT);
        return auditLogQueryPort.search(normalizedAction, normalizedRole, range.from(), range.to(),
                page, size);
    }

    private StatsOverview toOverview(StatsSnapshot snapshot) {
        Map<String, Long> orderCounts = completeOrderCounts(snapshot.orderStatusCounts());
        Map<String, Long> prescriptionCounts = completePrescriptionCounts(snapshot.prescriptionStatusCounts());

        BigDecimal rejected = countOf(prescriptionCounts, PrescriptionStatus.REJECTED.name());
        BigDecimal pendingDispensing = countOf(prescriptionCounts, PrescriptionStatus.PENDING_DISPENSING.name());
        BigDecimal dispensed = countOf(prescriptionCounts, PrescriptionStatus.DISPENSED.name());

        BigDecimal reviewed = rejected.add(pendingDispensing).add(dispensed);
        BigDecimal rejectionRate = reviewed.signum() == 0
                ? BigDecimal.ZERO
                : rejected.divide(reviewed, 4, RoundingMode.HALF_UP);

        BigDecimal passed = dispensed.add(pendingDispensing);
        BigDecimal dispenseRate = passed.signum() == 0
                ? BigDecimal.ZERO
                : dispensed.divide(passed, 4, RoundingMode.HALF_UP);

        return new StatsOverview(snapshot.orderTotal(), orderCounts, snapshot.prescriptionTotal(),
                prescriptionCounts, rejectionRate, dispenseRate);
    }

    private Map<String, Long> completeOrderCounts(Map<String, Long> raw) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (OrderStatus status : OrderStatus.values()) {
            counts.put(status.name(), raw.getOrDefault(status.name(), 0L));
        }
        return counts;
    }

    private Map<String, Long> completePrescriptionCounts(Map<String, Long> raw) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (PrescriptionStatus status : PrescriptionStatus.values()) {
            counts.put(status.name(), raw.getOrDefault(status.name(), 0L));
        }
        return counts;
    }

    private BigDecimal countOf(Map<String, Long> counts, String key) {
        return BigDecimal.valueOf(counts.getOrDefault(key, 0L));
    }

    private void requireAdmin(CurrentUser user) {
        if (user.role() != Role.ADMIN) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
    }

    private Range parseRange(String from, String to) {
        LocalDate toDate = (to == null || to.isBlank()) ? LocalDate.now() : parseDate(to);
        // 结束日也占一天。查询使用 [起日零点, 止日次日零点)，默认正好覆盖 30 个自然日。
        LocalDate fromDate = (from == null || from.isBlank())
                ? toDate.minusDays(DEFAULT_RANGE_DAYS - 1L) : parseDate(from);
        if (fromDate.isAfter(toDate)) {
            throw new BizException(ErrorCode.BAD_REQUEST);
        }
        return new Range(fromDate.atStartOfDay(), toDate.plusDays(1).atStartOfDay());
    }

    private LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST);
        }
    }

    private record Range(LocalDateTime from, LocalDateTime to) {
    }
}
