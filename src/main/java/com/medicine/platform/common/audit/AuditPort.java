package com.medicine.platform.common.audit;

/**
 * 审计写入端口。由 application 层在业务事务内调用，infrastructure 层实现落库。
 *
 * <p>关键动作（审方、核销、强制作废、账号启停、登录）必须写审计；
 * 审计失败应让业务事务回滚，保证“状态变了就一定有记录”。</p>
 */
public interface AuditPort {

    void record(OperationLog log);
}
