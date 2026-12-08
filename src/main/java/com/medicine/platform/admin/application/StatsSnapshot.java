package com.medicine.platform.admin.application;

import java.util.Map;

/**
 * 统计聚合结果快照。状态计数 Map 以状态枚举名为键，仅包含计数大于 0 的状态。
 */
public record StatsSnapshot(long orderTotal, Map<String, Long> orderStatusCounts,
                            long prescriptionTotal, Map<String, Long> prescriptionStatusCounts) {
}
