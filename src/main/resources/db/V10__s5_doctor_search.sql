-- ============================================================================
-- 智慧医疗平台 · S5 医生目录搜索/筛选数据
-- 1) doctor_profile 补医院与医院等级（用于目录展示与筛选）
-- 2) 再补 5 名演示医生，让职称/科室/在线/价格筛选有足够数据
-- 前置：init.sql、V1（doctor_profile/department/sys_user）
-- 幂等：列不存在才新增；账号 INSERT IGNORE；档案 no-op ON DUPLICATE KEY UPDATE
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
        SELECT 1 FROM information_schema.COLUMNS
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

CALL sp_add_column_if_missing('doctor_profile', 'hospital',
    'varchar(100) NULL COMMENT ''所属医院名称''');
CALL sp_add_column_if_missing('doctor_profile', 'hospital_level',
    'varchar(20) NULL COMMENT ''医院等级：三甲/三乙/互联网医院''');

DROP PROCEDURE IF EXISTS sp_add_column_if_missing;

-- 现有 3 名医生补医院信息
UPDATE doctor_profile dp
JOIN sys_user u ON u.id = dp.user_id
SET dp.hospital = '云诊方示范医院', dp.hospital_level = '三甲'
WHERE u.phone = '13800138002';

UPDATE doctor_profile dp
JOIN sys_user u ON u.id = dp.user_id
SET dp.hospital = '云诊方第二医院', dp.hospital_level = '三甲'
WHERE u.phone = '13800138005';

UPDATE doctor_profile dp
JOIN sys_user u ON u.id = dp.user_id
SET dp.hospital = '云诊方妇幼医院', dp.hospital_level = '三甲'
WHERE u.phone = '13800138006';

-- 追加 5 名演示医生（密码均为 123456，复用 V1 的 BCrypt 摘要）
INSERT IGNORE INTO sys_user (phone, password, name, role, status) VALUES
    ('13800138007', '$2a$10$kd5lSIBCTlq7Ao8E5Vx0Se.HRIQoTQn8hnMSVN6RkXxyqn.AF9NdG', '张医生', 'DOCTOR', 'ACTIVE'),
    ('13800138008', '$2a$10$kd5lSIBCTlq7Ao8E5Vx0Se.HRIQoTQn8hnMSVN6RkXxyqn.AF9NdG', '陈医生', 'DOCTOR', 'ACTIVE'),
    ('13800138009', '$2a$10$kd5lSIBCTlq7Ao8E5Vx0Se.HRIQoTQn8hnMSVN6RkXxyqn.AF9NdG', '周医生', 'DOCTOR', 'ACTIVE'),
    ('13800138010', '$2a$10$kd5lSIBCTlq7Ao8E5Vx0Se.HRIQoTQn8hnMSVN6RkXxyqn.AF9NdG', '赵医生', 'DOCTOR', 'ACTIVE'),
    ('13800138011', '$2a$10$kd5lSIBCTlq7Ao8E5Vx0Se.HRIQoTQn8hnMSVN6RkXxyqn.AF9NdG', '孙医生', 'DOCTOR', 'ACTIVE');

INSERT INTO doctor_profile
    (user_id, department_id, title, specialty, consultation_fee, introduction,
     online_status, hospital, hospital_level, version)
SELECT u.id, d.id, '主任医师', '痤疮、湿疹、皮炎、荨麻疹、皮肤感染等常见皮肤病',
       39.00, '长期从事皮肤科门诊工作，擅长过敏性与炎症性皮肤病。', 1,
       '云诊方示范医院', '三甲', 0
FROM sys_user u JOIN department d ON d.code = 'DERMATOLOGY'
WHERE u.phone = '13800138007'
ON DUPLICATE KEY UPDATE user_id = user_id;

INSERT INTO doctor_profile
    (user_id, department_id, title, specialty, consultation_fee, introduction,
     online_status, hospital, hospital_level, version)
SELECT u.id, d.id, '副主任医师', '小儿发热、咳嗽、腹泻、呼吸道感染、喂养指导',
       45.00, '儿科门诊工作十余年，熟悉儿童常见病与多发病。', 1,
       '云诊方第二医院', '三甲', 0
FROM sys_user u JOIN department d ON d.code = 'PEDIATRICS'
WHERE u.phone = '13800138008'
ON DUPLICATE KEY UPDATE user_id = user_id;

INSERT INTO doctor_profile
    (user_id, department_id, title, specialty, consultation_fee, introduction,
     online_status, hospital, hospital_level, version)
SELECT u.id, d.id, '主治医师', '妇科炎症、月经不调、孕期保健、产后康复',
       35.00, '擅长妇科常见病诊治与孕产期健康管理。', 1,
       '云诊方妇产医院', '三甲', 0
FROM sys_user u JOIN department d ON d.code = 'OBGYN'
WHERE u.phone = '13800138009'
ON DUPLICATE KEY UPDATE user_id = user_id;

INSERT INTO doctor_profile
    (user_id, department_id, title, specialty, consultation_fee, introduction,
     online_status, hospital, hospital_level, version)
SELECT u.id, d.id, '主任医师', '高血压、糖尿病、慢阻肺、咳嗽、发热等内科常见病',
       55.00, '内科临床工作二十余年，擅长慢性病长期管理。', 0,
       '云诊方中医医院', '三甲', 0
FROM sys_user u JOIN department d ON d.code = 'INTERNAL'
WHERE u.phone = '13800138010'
ON DUPLICATE KEY UPDATE user_id = user_id;

INSERT INTO doctor_profile
    (user_id, department_id, title, specialty, consultation_fee, introduction,
     online_status, hospital, hospital_level, version)
SELECT u.id, d.id, '主治医师', '干眼、结膜炎、近视防控、眼底常见病',
       30.00, '眼科门诊工作多年，擅长眼表疾病与青少年近视管理。', 1,
       '云诊方眼科医院', '三甲', 0
FROM sys_user u JOIN department d ON d.code = 'OPHTHALMOLOGY'
WHERE u.phone = '13800138011'
ON DUPLICATE KEY UPDATE user_id = user_id;


-- 已存在的演示档案也统一为虚构医院名，保证重复执行/旧库升级后 NFR-12 的虚构数据约束
UPDATE doctor_profile dp JOIN sys_user u ON u.id = dp.user_id
SET dp.hospital = '云诊方示范医院', dp.hospital_level = '三甲'
WHERE u.phone = '13800138007';
UPDATE doctor_profile dp JOIN sys_user u ON u.id = dp.user_id
SET dp.hospital = '云诊方第二医院', dp.hospital_level = '三甲'
WHERE u.phone = '13800138008';
UPDATE doctor_profile dp JOIN sys_user u ON u.id = dp.user_id
SET dp.hospital = '云诊方妇产医院', dp.hospital_level = '三甲'
WHERE u.phone = '13800138009';
UPDATE doctor_profile dp JOIN sys_user u ON u.id = dp.user_id
SET dp.hospital = '云诊方中医医院', dp.hospital_level = '三甲'
WHERE u.phone = '13800138010';
UPDATE doctor_profile dp JOIN sys_user u ON u.id = dp.user_id
SET dp.hospital = '云诊方眼科医院', dp.hospital_level = '三乙'
WHERE u.phone = '13800138011';
