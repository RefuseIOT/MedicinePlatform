-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S2 增补脚本（V5）
-- 范围：consultation_message 稳定分页索引
-- 前置：已执行 V2__s2_prescription.sql（本脚本只改索引，不新增表/列）
-- 幂等：索引存在性检查；重复执行只会在“缺失时补建”，不会报 Duplicate key name
-- 依据：docs/03-api/前端待后端数据库联调问题清单.md「S2 数据库任务」
--       —— 消息按 order_id + created_at + id 建立稳定分页能力
-- ============================================================================
--
-- 背景：
--   V2 建的是 idx_message_order_time(order_id, sent_at)。消息列表按
--   ORDER BY sent_at ASC, id ASC 读取；同一毫秒内多条消息时，仅靠
--   (order_id, sent_at) 无法消除排序不确定性，翻页可能出现重复/漏行。
--   本脚本把它替换为 (order_id, sent_at, id)：前两列继续服务“按订单拉取”，
--   第三列让同时间戳的消息也有稳定顺序，且仍满足 fk_message_order 对
--   order_id 的索引要求。
--
-- 注意：V2 是已执行脚本，不直接修改；新库按 init → V1 → V2 → V4 → V5 执行，
--       已有库只补跑 V5 即可。
-- ============================================================================

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS sp_v5_message_pagination;
DELIMITER $$
CREATE PROCEDURE sp_v5_message_pagination()
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.TABLES
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'consultation_message'
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'V5 前置不满足：consultation_message 不存在，请先执行 V2__s2_prescription.sql';
    END IF;

    -- 1) 先建新索引（同时满足外键对 order_id 的索引要求）
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'consultation_message'
          AND INDEX_NAME = 'idx_message_order_time_id'
    ) THEN
        ALTER TABLE consultation_message
            ADD INDEX idx_message_order_time_id (order_id, sent_at, id);
    END IF;

    -- 2) 再删旧索引，避免同一前缀上保留两个冗余索引
    IF EXISTS (
        SELECT 1
        FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'consultation_message'
          AND INDEX_NAME = 'idx_message_order_time'
    ) THEN
        ALTER TABLE consultation_message
            DROP INDEX idx_message_order_time;
    END IF;
END$$
DELIMITER ;

CALL sp_v5_message_pagination();

DROP PROCEDURE IF EXISTS sp_v5_message_pagination;
