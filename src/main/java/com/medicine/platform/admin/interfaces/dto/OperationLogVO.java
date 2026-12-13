package com.medicine.platform.admin.interfaces.dto;

import java.time.LocalDateTime;
import java.util.Map;

import com.medicine.platform.admin.application.AuditEntry;
import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.audit.OperationResult;

/**
 * 审计日志视图对象。detail 原样返回为 JSON 对象（Map），而非拼接字符串。
 */
public record OperationLogVO(Long id, String action, String targetType, Long targetId,
                             Long operatorId, String operatorName, String actorRole, OperationResult result,
                             Map<String, Object> detail, String clientIp, LocalDateTime createdAt) {

    /**
     * 由领域审计日志构建视图对象。
     */
    public static OperationLogVO from(AuditEntry entry) {
        OperationLog log = entry.log();
        return new OperationLogVO(log.id(), log.action(), log.targetType(), log.targetId(),
                log.operatorId(), entry.operatorName(), log.actorRole(), log.result(), log.detail(), log.clientIp(),
                log.createdAt());
    }
}
