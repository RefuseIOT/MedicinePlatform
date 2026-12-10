-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S4 药品安全字段（V7）
-- 目的：让「机器预审」有据可依——没有剂量/疗程上限，规则引擎就无从判断。
-- 前置：已执行 V1、V2（drug 表存在）。
-- 幂等：列不存在才新增（与 V1 的 sp_add_column_if_missing 同一写法），可重复执行；
--       演示药品上限用 UPDATE 覆盖，重复执行结果一致。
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

CALL sp_add_column_if_missing('drug', 'strength',
    'decimal(10,3) NULL COMMENT ''每个最小单位（粒/片/袋）的含量，与 dose_unit 同单位''');
CALL sp_add_column_if_missing('drug', 'dose_unit',
    'varchar(10) NULL COMMENT ''计量单位：g / mg / ml''');
CALL sp_add_column_if_missing('drug', 'max_daily_dose',
    'decimal(10,3) NULL COMMENT ''每日最大剂量，与 dose_unit 同单位''');
CALL sp_add_column_if_missing('drug', 'max_days',
    'int NULL COMMENT ''单张处方建议最长疗程（天）''');
CALL sp_add_column_if_missing('drug', 'allergen',
    'varchar(32) NULL COMMENT ''成分/类别标记，用于重复用药校验，如 PENICILLIN / NSAID''');
CALL sp_add_column_if_missing('drug', 'antibiotic_level',
    'varchar(20) NOT NULL DEFAULT ''NONE'' COMMENT ''抗菌药分级：NONE / RESTRICTED / SPECIAL''');

DROP PROCEDURE IF EXISTS sp_add_column_if_missing;

-- ----------------------------------------------------------------------------
-- 给演示药品补真实上限（数值按常见成人说明书，教学用途）
-- ----------------------------------------------------------------------------
UPDATE drug SET strength = 0.250, dose_unit = 'g', max_daily_dose = 1.500, max_days = 7,
                allergen = 'PENICILLIN', antibiotic_level = 'RESTRICTED'
 WHERE code = 'DRUG001';

UPDATE drug SET strength = 0.300, dose_unit = 'g', max_daily_dose = 1.200, max_days = 5,
                allergen = 'NSAID', antibiotic_level = 'NONE'
 WHERE code = 'DRUG002';

UPDATE drug SET strength = 10.000, dose_unit = 'mg', max_daily_dose = 10.000, max_days = 14,
                allergen = 'ANTIHISTAMINE', antibiotic_level = 'NONE'
 WHERE code = 'DRUG003';

UPDATE drug SET strength = 3.000, dose_unit = 'g', max_daily_dose = 9.000, max_days = 3,
                allergen = NULL, antibiotic_level = 'NONE'
 WHERE code = 'DRUG004';

UPDATE drug SET strength = 20.000, dose_unit = 'mg', max_daily_dose = 40.000, max_days = 14,
                allergen = 'PPI', antibiotic_level = 'NONE'
 WHERE code = 'DRUG005';
