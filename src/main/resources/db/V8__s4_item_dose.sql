-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S4 结构化剂量（V8）
-- 目的：dosage 是自由文本，机器预审只能按「总量 ÷ 天数」估算；补三个结构化字段后
--       可按「单次剂量 × 每日次数」精确算每日剂量。
-- 兼容：三列可空，历史处方保持 dosage 文本不变，预审自动回退到估算。
-- 幂等：列不存在才新增（与 V1 的 sp_add_column_if_missing 同一写法），可重复执行。
-- ============================================================================

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS sp_add_column_if_missing;
DELIMITER $$
CREATE PROCEDURE sp_add_column_if_missing(
    IN p_table  VARCHAR(64),
    IN p_column VARCHAR(64),
    IN p_definition VARCHAR(512)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND COLUMN_NAME = p_column
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN `', p_column, '` ', p_definition);
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

CALL sp_add_column_if_missing('prescription_item', 'single_dose',
    'decimal(10,3) NULL COMMENT ''单次剂量，与 dose_unit 同单位''');
CALL sp_add_column_if_missing('prescription_item', 'dose_unit',
    'varchar(10) NULL COMMENT ''g / mg / ml''');
CALL sp_add_column_if_missing('prescription_item', 'frequency_per_day',
    'int NULL COMMENT ''每日给药次数''');

DROP PROCEDURE IF EXISTS sp_add_column_if_missing;
