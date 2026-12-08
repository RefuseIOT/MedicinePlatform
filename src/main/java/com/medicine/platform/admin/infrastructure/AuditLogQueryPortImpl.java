package com.medicine.platform.admin.infrastructure;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicine.platform.admin.application.AuditLogQueryPort;
import com.medicine.platform.common.api.PageResponse;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.audit.OperationResult;
import com.medicine.platform.common.audit.infrastructure.AuditLogRow;

import org.springframework.stereotype.Repository;

/**
 * 审计日志查询端口实现：把 detail 字符串反序列化为 JSON 对象后组装为领域 {@link OperationLog}。
 */
@Repository
public class AuditLogQueryPortImpl implements AuditLogQueryPort {

    private final AdminAuditLogMapper adminAuditLogMapper;
    private final ObjectMapper objectMapper;

    public AuditLogQueryPortImpl(AdminAuditLogMapper adminAuditLogMapper, ObjectMapper objectMapper) {
        this.adminAuditLogMapper = adminAuditLogMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public PageResponse<OperationLog> search(String action, String actorRole, LocalDateTime from,
                                             LocalDateTime to, int page, int size) {
        long total = adminAuditLogMapper.count(action, actorRole, from, to);
        int offset = (page - 1) * size;
        List<OperationLog> items = adminAuditLogMapper.list(action, actorRole, from, to, offset, size)
                .stream()
                .map(this::toLog)
                .toList();
        return PageResponse.of(items, page, size, (int) total);
    }

    private OperationLog toLog(AuditLogRow row) {
        return new OperationLog(row.getId(), row.getTraceId(), row.getOperatorId(), row.getActorRole(),
                row.getAction(), row.getTargetType(), row.getTargetId(),
                OperationResult.valueOf(row.getResult()), row.getClientIp(), row.getUserAgent(),
                parseDetail(row.getDetail()), row.getCreatedAt());
    }

    private Map<String, Object> parseDetail(String detail) {
        if (detail == null) {
            return null;
        }
        try {
            return objectMapper.readValue(detail, new TypeReference<Map<String, Object>>() {
            });
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("解析审计详情失败", ex);
        }
    }
}
