package com.medicine.platform.admin.application;

import java.time.LocalDateTime;

/**
 * 管理员统计查询端口（读模型），由 infrastructure 层用 SQL 聚合实现。
 */
public interface StatQueryPort {

    /**
     * 按创建时间区间统计订单与处方总数、各状态计数。
     */
    StatsSnapshot snapshot(LocalDateTime from, LocalDateTime to);
}
