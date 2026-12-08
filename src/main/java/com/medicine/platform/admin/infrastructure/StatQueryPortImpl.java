package com.medicine.platform.admin.infrastructure;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.medicine.platform.admin.application.StatQueryPort;
import com.medicine.platform.admin.application.StatsSnapshot;

import org.springframework.stereotype.Repository;

/**
 * 统计查询端口实现：委托 MyBatis Mapper 执行 SQL 聚合。
 */
@Repository
public class StatQueryPortImpl implements StatQueryPort {

    private final AdminStatsMapper adminStatsMapper;

    public StatQueryPortImpl(AdminStatsMapper adminStatsMapper) {
        this.adminStatsMapper = adminStatsMapper;
    }

    @Override
    public StatsSnapshot snapshot(LocalDateTime from, LocalDateTime to) {
        long orderTotal = adminStatsMapper.countOrders(from, to);
        Map<String, Long> orderStatusCounts = toMap(adminStatsMapper.countOrdersByStatus(from, to));
        long prescriptionTotal = adminStatsMapper.countPrescriptions(from, to);
        Map<String, Long> prescriptionStatusCounts =
                toMap(adminStatsMapper.countPrescriptionsByStatus(from, to));
        return new StatsSnapshot(orderTotal, orderStatusCounts, prescriptionTotal,
                prescriptionStatusCounts);
    }

    private Map<String, Long> toMap(List<StatusCountRow> rows) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (StatusCountRow row : rows) {
            counts.put(row.getStatus(), row.getCnt());
        }
        return counts;
    }
}
