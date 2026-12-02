package com.medicine.platform.common.audit;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.medicine.platform.common.domain.DomainAssert;

/**
 * 操作日志（安全与管理审计）。只追加，不修改、不删除。
 *
 * <p>{@code detail} 是脱敏后的 JSON 上下文；领域层保存为 {@code Map}，由
 * infrastructure 序列化为 JSON，避免把非法 JSON 字符串直接写库。禁止写入密码、
 * token、完整手机号。系统任务（定时关闭订单、处方过期）的 {@code operatorId}
 * 为 {@code null}，{@code actorRole} 为 {@code SYSTEM}。{@code targetType} 只允许
 * {@code ORDER/PRESCRIPTION/USER/DRUG} 或 {@code null}。</p>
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
        Map<String, Object> detail,
        LocalDateTime createdAt) {

    private static final Set<String> ACTOR_ROLES =
            Set.of("PATIENT", "DOCTOR", "PHARMACIST", "ADMIN", "SYSTEM");
    private static final Set<String> TARGET_TYPES =
            Set.of("ORDER", "PRESCRIPTION", "USER", "DRUG");

    public OperationLog {
        traceId = DomainAssert.optionalText(traceId, "traceId", 36);
        actorRole = DomainAssert.text(actorRole, "操作人角色", 1, 20);
        if (!ACTOR_ROLES.contains(actorRole)) {
            throw DomainAssert.invalid("操作人角色必须为 PATIENT/DOCTOR/PHARMACIST/ADMIN/SYSTEM");
        }
        action = DomainAssert.text(action, "动作", 1, 50);
        targetType = DomainAssert.optionalText(targetType, "资源类型", 30);
        if (targetType != null && !TARGET_TYPES.contains(targetType)) {
            throw DomainAssert.invalid("资源类型必须为 ORDER/PRESCRIPTION/USER/DRUG");
        }
        clientIp = DomainAssert.optionalText(clientIp, "客户端 IP", 45);
        userAgent = DomainAssert.optionalText(userAgent, "User-Agent", 255);
        detail = detail == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(detail));
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(createdAt, "createdAt");
    }
}
