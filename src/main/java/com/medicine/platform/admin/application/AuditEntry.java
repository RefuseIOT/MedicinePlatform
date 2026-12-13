package com.medicine.platform.admin.application;

import com.medicine.platform.common.audit.OperationLog;

/** 管理员读模型。姓名仅用于展示，角色和 ID 以审计快照为准。 */
public record AuditEntry(OperationLog log, String operatorName) {
}
