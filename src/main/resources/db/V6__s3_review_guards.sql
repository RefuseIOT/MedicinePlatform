-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S3 增补脚本（V6）
-- 范围：处方审核/驳回/重提在数据库层的两条不变量 + 流转记录防改写
-- 前置：已执行 V2__s2_prescription.sql（V5 与本脚本无依赖，但建议按顺序执行）
-- 幂等：CHECK 先查 information_schema.TABLE_CONSTRAINTS；触发器先 DROP 再 CREATE
-- 依据：docs/02-design/数据库设计说明书.md §4.7/§4.9、S3 联调清单
-- ============================================================================
--
-- 说明：
--   1. 驳回理由 ≥10 字是 S3 的硬规则（领域层 REJECT_REASON_MIN_LENGTH=10）。
--      数据库补 CHECK，防止绕过应用直接写入过短理由；CANCELLED 可能保留
--      历史 reject_reason（REJECTED_ABANDON），所以只校验长度，不绑定状态。
--   2. PENDING_DISPENSING / DISPENSED 必须有 valid_until（审核通过时 +3 天），
--      否则 S4 核销无法判断过期。
--   3. prescription_flow_record 只追加：用 BEFORE UPDATE 触发器禁止改写历史；
--      DELETE 不拦，保留测试数据清理能力（业务代码不得删除，见 README）。
--
-- 旧库执行前请先检查存量数据：若已有 REJECTED 处方的 reject_reason 少于 10 字，
-- 或已有 PENDING_DISPENSING/DISPENSED 处方缺 valid_until，ALTER 会校验失败；
-- 先按业务规则修正这些行，再执行本脚本。
-- ============================================================================

SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 1. 两条 CHECK：不存在才新增，重复执行不报 Duplicate constraint
-- ----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_v6_add_check;
DELIMITER $$
CREATE PROCEDURE sp_v6_add_check(
    IN p_table      VARCHAR(64),
    IN p_constraint VARCHAR(64),
    IN p_expression VARCHAR(1024)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.TABLE_CONSTRAINTS
        WHERE CONSTRAINT_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND CONSTRAINT_NAME = p_constraint
          AND CONSTRAINT_TYPE = 'CHECK'
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE `', p_table, '` ADD CONSTRAINT `', p_constraint,
                          '` CHECK (', p_expression, ')');
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

CALL sp_v6_add_check('prescription', 'chk_prescription_reject_reason',
    'reject_reason IS NULL OR CHAR_LENGTH(reject_reason) BETWEEN 10 AND 500');

CALL sp_v6_add_check('prescription', 'chk_prescription_valid_until',
    'status NOT IN (''PENDING_DISPENSING'', ''DISPENSED'') OR valid_until IS NOT NULL');

DROP PROCEDURE IF EXISTS sp_v6_add_check;

-- ----------------------------------------------------------------------------
-- 2. 流转记录防改写：BEFORE UPDATE 直接报错
--    不使用 BEFORE DELETE：清理联调数据仍可 DELETE；生产/业务代码不应删除。
-- ----------------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_flow_record_no_update;
DELIMITER $$
CREATE TRIGGER trg_flow_record_no_update
BEFORE UPDATE ON prescription_flow_record
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'prescription_flow_record 只允许追加，禁止修改历史流转记录';
END$$
DELIMITER ;
