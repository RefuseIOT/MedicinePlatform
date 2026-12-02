package com.medicine.platform.common.audit;

import java.time.LocalDateTime;
import java.util.Objects;

import com.medicine.platform.common.domain.DomainAssert;

/**
 * 操作日志（安全与管理审计）。只追加，不修改、不删除。
 *
 * <p>{@code detail} 存脱敏后的 JSON 上下文，禁止写入密码、token、完整手机号。
 * 系统任务（定时关闭订单、处方过期）的 {@code operatorId} 为 {@code null}，
 * {@code actorRole} 为 {@code SYSTEM}。</p>
 */
public record OperationLog(
        Long id,
        String traceId,
        Long operatorId,
        String actorRole,
        String action,
        String targetType,
        Long targetId,
        OperationResult result,
        String clientIp,
        String userAgent,
        String detail,
        LocalDateTime createdAt) {

    public OperationLog {
        traceId = DomainAssert.optionalText(traceId, "traceId", 36);
        actorRole = DomainAssert.text(actorRole, "操作人角色", 1, 20);
        action = DomainAssert.text(action, "动作", 1, 50);
        targetType = DomainAssert.optionalText(targetType, "资源类型", 30);
        clientIp = DomainAssert.optionalText(clientIp, "客户端 IP", 45);
        userAgent = DomainAssert.optionalText(userAgent, "User-Agent", 255);
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(createdAt, "createdAt");
    }
}
