package com.medicine.platform.admin.infrastructure;

import lombok.Getter;
import lombok.Setter;

/**
 * GROUP BY 聚合结果行：状态名与计数。由 MyBatis 从 {@code status, COUNT(*) cnt} 回填。
 */
@Getter
@Setter
public class StatusCountRow {

    private String status;
    private long cnt;
}
