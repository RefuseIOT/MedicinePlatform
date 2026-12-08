package com.medicine.platform.common.audit.infrastructure;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/**
 * operation_log 的可变行对象。领域 {@code OperationLog} 的 {@code detail} 是 Map，
 * 写库前需序列化为 JSON 字符串，故读写都经由此行对象中转。
 */
@Getter
@Setter
public class AuditLogRow {

    private Long id;
    private String traceId;
    private Long operatorId;
    private String actorRole;
    private String action;
    private String targetType;
    private Long targetId;
    private String result;
    private String clientIp;
    private String userAgent;
    private String detail;
    private LocalDateTime createdAt;
}
