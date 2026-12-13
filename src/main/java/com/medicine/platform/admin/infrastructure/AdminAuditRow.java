package com.medicine.platform.admin.infrastructure;

import com.medicine.platform.common.audit.infrastructure.AuditLogRow;

import lombok.Getter;
import lombok.Setter;

/** 左关联当前账号。系统任务及账号缺失时仍保留日志。 */
@Getter
@Setter
public class AdminAuditRow extends AuditLogRow {
    private String operatorName;
}
