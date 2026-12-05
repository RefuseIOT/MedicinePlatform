package com.medicine.platform.common.audit;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 操作日志查询端口（管理员 UC-17 使用）。只读。
 */
public interface OperationLogQueryPort {

    /**
     * 管理员审计查询。所有过滤条件均可为 {@code null}，表示不限制。
     *
     * @param targetType 资源类型（ORDER/PRESCRIPTION/USER/DRUG），可为 {@code null}
     * @param targetId   资源 ID，可为 {@code null}；与 {@code targetType} 同时使用
     * @param limit      最多返回条数，必须大于 0
     * @param offset     跳过条数，必须大于等于 0
     */
    List<OperationLog> search(String action, Long operatorId, String targetType, Long targetId,
                              LocalDateTime from, LocalDateTime to, int limit, int offset);
}
