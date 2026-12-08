package com.medicine.platform.admin.application;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 统计概览结果。订单/处方状态计数以状态枚举名为键，覆盖全部状态（缺省补 0）。
 *
 * <p>rejectionRate 与 dispenseRate 为 [0, 1] 的小数，保留 4 位小数。</p>
 */
public record StatsOverview(long orderTotal, Map<String, Long> orderStatusCounts,
                            long prescriptionTotal, Map<String, Long> prescriptionStatusCounts,
                            BigDecimal rejectionRate, BigDecimal dispenseRate) {
}
