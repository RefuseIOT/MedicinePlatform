package com.medicine.platform.common.audit;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 操作日志查询端口（管理员 UC-17 使用）。只读。
 */
public interface OperationLogQueryPort {

    List<OperationLog> search(String action, Long operatorId,
                              LocalDateTime from, LocalDateTime to, int limit);
}
