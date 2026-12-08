package com.medicine.platform.admin.application;

import java.time.LocalDateTime;

import com.medicine.platform.common.audit.OperationLog;
import com.medicine.platform.common.api.PageResponse;

/**
 * 审计日志查询端口（读模型），由 infrastructure 层实现。
 */
public interface AuditLogQueryPort {

    /**
     * 按动作、角色、时间区间分页查询审计日志，按 created_at 倒序。
     */
    PageResponse<OperationLog> search(String action, String actorRole, LocalDateTime from,
                                      LocalDateTime to, int page, int size);
}
