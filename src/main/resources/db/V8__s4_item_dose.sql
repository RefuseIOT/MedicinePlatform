-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S4 结构化剂量（V8）
-- 目的：dosage 是自由文本，机器预审只能按「总量 ÷ 天数」估算；补三个结构化字段后
--       可按「单次剂量 × 每日次数」精确算每日剂量。
-- 兼容：三列可空，历史处方保持 dosage 文本不变，预审自动回退到估算。
-- 注意：MySQL 不支持 ADD COLUMN IF NOT EXISTS，本脚本只执行一次。
-- ============================================================================

SET NAMES utf8mb4;

ALTER TABLE prescription_item
    ADD COLUMN single_dose decimal(10,3) NULL COMMENT '单次剂量，与 dose_unit 同单位',
    ADD COLUMN dose_unit varchar(10) NULL COMMENT 'g / mg / ml',
    ADD COLUMN frequency_per_day int NULL COMMENT '每日给药次数';
