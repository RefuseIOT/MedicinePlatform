-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S4 增量脚本
-- 范围：operation_log 操作日志表（common 技术表，admin 模块只读查询）
-- 前置：已执行 S0～S2 脚本
-- 幂等：CREATE TABLE IF NOT EXISTS
-- 依据：docs/02-design/数据库设计说明书.md；《系统设计规格说明书》v2.0 §6.8、§7.1
-- 说明：本表只允许 INSERT；不提供 UPDATE/DELETE 接口。
-- ============================================================================

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS operation_log (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    trace_id    VARCHAR(36)  NULL COMMENT '请求追踪号，与响应头/日志一致',
    operator_id BIGINT       NULL COMMENT '操作人用户 ID；系统任务为空',
    actor_role  VARCHAR(20)  NOT NULL DEFAULT 'SYSTEM' COMMENT '角色快照：PATIENT/DOCTOR/PHARMACIST/ADMIN/SYSTEM',
    action      VARCHAR(50)  NOT NULL COMMENT '动作编码，如 ORDER_PAY、PRESCRIPTION_APPROVE',
    target_type VARCHAR(30)  NULL COMMENT '资源类型：ORDER/PRESCRIPTION/USER/DRUG',
    target_id   BIGINT       NULL COMMENT '资源 ID',
    result      VARCHAR(20)  NOT NULL COMMENT '结果：SUCCESS/FAILURE',
    client_ip   VARCHAR(45)  NULL COMMENT '客户端 IP（IPv4/IPv6）',
    user_agent  VARCHAR(255) NULL COMMENT '客户端 UA（截断）',
    detail      JSON         NULL COMMENT '脱敏上下文，禁止密码/token/完整手机号',
    created_at  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '写入时间',
    PRIMARY KEY (id),
    KEY idx_log_trace (trace_id),
    KEY idx_log_operator_time (operator_id, created_at),
    KEY idx_log_action_time (action, created_at),
    KEY idx_log_target (target_type, target_id),
    CONSTRAINT fk_log_operator FOREIGN KEY (operator_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_log_role CHECK (actor_role IN ('PATIENT', 'DOCTOR', 'PHARMACIST', 'ADMIN', 'SYSTEM')),
    CONSTRAINT chk_log_result CHECK (result IN ('SUCCESS', 'FAILURE'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '操作日志表（只追加）';
