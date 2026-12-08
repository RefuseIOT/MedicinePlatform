package com.medicine.platform.common.audit.infrastructure;

import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicine.platform.common.audit.AuditPort;
import com.medicine.platform.common.audit.OperationLog;

import org.slf4j.MDC;
import org.springframework.stereotype.Repository;

/**
 * 审计写入端口实现：把领域 {@link OperationLog} 的 detail Map 序列化为 JSON 后落库。
 *
 * <p>traceId 从 MDC（key 为 {@code traceId}）读取，取不到传 null；写入失败直接抛出异常，
 * 交由调用方的业务事务回滚，不在此吞掉。</p>
 */
@Repository
public class AuditPortImpl implements AuditPort {

    private final AuditLogMapper auditLogMapper;
    private final ObjectMapper objectMapper;

    public AuditPortImpl(AuditLogMapper auditLogMapper, ObjectMapper objectMapper) {
        this.auditLogMapper = auditLogMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public void record(OperationLog log) {
        AuditLogRow row = new AuditLogRow();
        row.setTraceId(MDC.get("traceId"));
        row.setOperatorId(log.operatorId());
        row.setActorRole(log.actorRole());
        row.setAction(log.action());
        row.setTargetType(log.targetType());
        row.setTargetId(log.targetId());
        row.setResult(log.result().name());
        row.setClientIp(log.clientIp());
        row.setUserAgent(log.userAgent());
        row.setDetail(serializeDetail(log.detail()));
        row.setCreatedAt(log.createdAt());
        auditLogMapper.insert(row);
    }

    private String serializeDetail(Map<String, Object> detail) {
        if (detail == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(detail);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化审计详情失败", ex);
        }
    }
}
