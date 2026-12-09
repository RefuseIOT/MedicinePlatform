-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S4 药品安全字段（V7）
-- 目的：让「机器预审」有据可依——没有剂量/疗程上限，规则引擎就无从判断。
-- 前置：已执行 V1、V2（drug 表存在）。
-- 注意：MySQL 不支持 ADD COLUMN IF NOT EXISTS，本脚本只执行一次；
--       重复执行会在第一句报 Duplicate column，属预期。
-- ============================================================================

SET NAMES utf8mb4;

ALTER TABLE drug
    ADD COLUMN strength decimal(10,3) NULL COMMENT '每个最小单位（粒/片/袋）的含量，与 dose_unit 同单位',
    ADD COLUMN dose_unit varchar(10) NULL COMMENT '计量单位：g / mg / ml',
    ADD COLUMN max_daily_dose decimal(10,3) NULL COMMENT '每日最大剂量，与 dose_unit 同单位',
    ADD COLUMN max_days int NULL COMMENT '单张处方建议最长疗程（天）',
    ADD COLUMN allergen varchar(32) NULL COMMENT '成分/类别标记，用于重复用药校验，如 PENICILLIN / NSAID',
    ADD COLUMN antibiotic_level varchar(20) NOT NULL DEFAULT 'NONE' COMMENT '抗菌药分级：NONE / RESTRICTED / SPECIAL';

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
