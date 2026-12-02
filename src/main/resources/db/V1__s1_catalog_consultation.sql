-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S1 增量脚本
-- 范围：catalog（department、doctor_profile）+ consultation（consultation_order）
-- 前置：已执行 S0 的 init.sql（sys_user）
-- 幂等：本脚本可重复执行；新增列先查 information_schema，避免重复 ALTER
-- 依据：docs/02-design/数据库设计说明书.md；《系统设计规格说明书》v2.0 §7.1
-- ============================================================================

SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 0. 对齐 S0 的 sys_user：补充最近登录时间与乐观锁版本
--    S0 的 init.sql 只建了登录所需字段；这里用存储过程做“列不存在才新增”，
--    保证脚本重复执行不会报 Duplicate column name。
-- ----------------------------------------------------------------------------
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

CALL sp_add_column_if_missing('sys_user', 'last_login_at',
    'DATETIME(3) NULL COMMENT ''最近登录时间'' AFTER `status`');
CALL sp_add_column_if_missing('sys_user', 'version',
    'INT NOT NULL DEFAULT 0 COMMENT ''版本号（乐观锁）'' AFTER `last_login_at`');

DROP PROCEDURE IF EXISTS sp_add_column_if_missing;

-- ----------------------------------------------------------------------------
-- 1. department 科室表（catalog 模块）
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS department (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    code       VARCHAR(30)  NOT NULL COMMENT '科室编码（稳定英文编码）',
    name       VARCHAR(50)  NOT NULL COMMENT '科室名',
    sort_no    INT          NOT NULL DEFAULT 0 COMMENT '排序号，越小越靠前',
    status     VARCHAR(20)  NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    created_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    updated_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_department_code (code),
    UNIQUE KEY uk_department_name (name),
    KEY idx_department_sort (sort_no),
    CONSTRAINT chk_department_sort CHECK (sort_no >= 0),
    CONSTRAINT chk_department_status CHECK (status IN ('ENABLED', 'DISABLED'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '科室表';

-- ----------------------------------------------------------------------------
-- 2. doctor_profile 医生档案表（catalog 模块）
--    user_id 与 sys_user.id 共享主键，表示“医生是用户的一种扩展”；
--    online_status 对齐需求 UC-04 的“在线状态”（v2 详细清单遗漏，本设计补回）。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS doctor_profile (
    user_id          BIGINT        NOT NULL COMMENT '医生用户 ID（共享主键）',
    department_id    BIGINT        NOT NULL COMMENT '所属科室',
    title            VARCHAR(50)   NOT NULL COMMENT '职称',
    specialty        VARCHAR(500)  NOT NULL COMMENT '擅长',
    consultation_fee DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '问诊价（元）',
    introduction     VARCHAR(1000) NULL COMMENT '简介',
    online_status    TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '在线状态：0 离线，1 在线',
    version          INT           NOT NULL DEFAULT 0 COMMENT '版本号（乐观锁）',
    created_at       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    updated_at       DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (user_id),
    KEY idx_doctor_department (department_id),
    CONSTRAINT fk_doctor_profile_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_doctor_profile_department FOREIGN KEY (department_id) REFERENCES department (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_doctor_fee CHECK (consultation_fee >= 0),
    CONSTRAINT chk_doctor_online CHECK (online_status IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '医生档案表';

-- ----------------------------------------------------------------------------
-- 3. consultation_order 问诊订单表（consultation 模块）
--    金额为下单时医生问诊价快照；status/version 支撑状态机与乐观锁。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS consultation_order (
    id                  BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no            VARCHAR(32)   NOT NULL COMMENT '订单号，唯一',
    patient_id          BIGINT        NOT NULL COMMENT '患者用户 ID',
    doctor_id           BIGINT        NOT NULL COMMENT '接诊医生用户 ID',
    illness_description VARCHAR(500)  NOT NULL COMMENT '病情描述（10～500 字）',
    consultation_fee    DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '问诊费（元，下单时快照）',
    status              VARCHAR(32)   NOT NULL COMMENT '状态：PENDING_PAYMENT/PENDING_ACCEPT/IN_CONSULTATION/COMPLETED/CANCELLED',
    paid_at             DATETIME(3)   NULL COMMENT '支付时间',
    accepted_at         DATETIME(3)   NULL COMMENT '接诊时间',
    completed_at        DATETIME(3)   NULL COMMENT '完成时间',
    cancel_reason       VARCHAR(255)  NULL COMMENT '取消/拒诊原因',
    refund_status       VARCHAR(20)   NOT NULL DEFAULT 'NONE' COMMENT '退款状态：NONE/PENDING/REFUNDED',
    no_prescription     TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '医生是否勾选无需处方：0 否，1 是',
    version             INT           NOT NULL DEFAULT 0 COMMENT '版本号（乐观锁）',
    created_at          DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    updated_at          DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_order_patient_created (patient_id, created_at),
    KEY idx_order_doctor_status (doctor_id, status, created_at),
    KEY idx_order_status_created (status, created_at),
    KEY idx_order_status_paid (status, paid_at),
    CONSTRAINT fk_order_patient FOREIGN KEY (patient_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_order_doctor FOREIGN KEY (doctor_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_order_fee CHECK (consultation_fee >= 0),
    CONSTRAINT chk_order_status CHECK (status IN (
        'PENDING_PAYMENT', 'PENDING_ACCEPT', 'IN_CONSULTATION', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT chk_order_refund CHECK (refund_status IN ('NONE', 'PENDING', 'REFUNDED')),
    CONSTRAINT chk_order_no_prescription CHECK (no_prescription IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '问诊订单表';

-- ----------------------------------------------------------------------------
-- 4. 种子数据：科室、医生账号与医生档案
--    全部为虚构演示数据；密码均为 123456 的 BCrypt 摘要（复用 S0 医生账号摘要）。
--    使用 ON DUPLICATE KEY UPDATE 保证重复执行不报错、且能把种子修正到最新。
-- ----------------------------------------------------------------------------
INSERT INTO department (code, name, sort_no, status) VALUES
    ('INTERNAL',     '内科',   10, 'ENABLED'),
    ('SURGERY',      '外科',   20, 'ENABLED'),
    ('PEDIATRICS',   '儿科',   30, 'ENABLED'),
    ('OBGYN',        '妇产科', 40, 'ENABLED'),
    ('DERMATOLOGY',  '皮肤科', 50, 'ENABLED'),
    ('OPHTHALMOLOGY','眼科',   60, 'ENABLED')
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    sort_no = VALUES(sort_no),
    status = VALUES(status);

INSERT IGNORE INTO sys_user (phone, password, name, role, status) VALUES
    ('13800138005', '$2a$10$kd5lSIBCTlq7Ao8E5Vx0Se.HRIQoTQn8hnMSVN6RkXxyqn.AF9NdG', '王医生', 'DOCTOR', 'ACTIVE'),
    ('13800138006', '$2a$10$kd5lSIBCTlq7Ao8E5Vx0Se.HRIQoTQn8hnMSVN6RkXxyqn.AF9NdG', '刘医生', 'DOCTOR', 'ACTIVE');

INSERT INTO doctor_profile
    (user_id, department_id, title, specialty, consultation_fee, introduction, online_status, version)
SELECT u.id, d.id, '主任医师', '慢性咳嗽、哮喘、慢阻肺等呼吸系统常见病', 49.00,
       '从事呼吸内科临床工作二十年，擅长慢性气道疾病的长期管理。', 1, 0
FROM sys_user u
JOIN department d ON d.code = 'INTERNAL'
WHERE u.phone = '13800138002'
ON DUPLICATE KEY UPDATE
    department_id = VALUES(department_id),
    title = VALUES(title),
    specialty = VALUES(specialty),
    consultation_fee = VALUES(consultation_fee),
    introduction = VALUES(introduction),
    online_status = VALUES(online_status);

INSERT INTO doctor_profile
    (user_id, department_id, title, specialty, consultation_fee, introduction, online_status, version)
SELECT u.id, d.id, '副主任医师', '甲状腺、乳腺、疝等普外科常见病', 59.00,
       '擅长普外科常见病的微创治疗。', 1, 0
FROM sys_user u
JOIN department d ON d.code = 'SURGERY'
WHERE u.phone = '13800138005'
ON DUPLICATE KEY UPDATE
    department_id = VALUES(department_id),
    title = VALUES(title),
    specialty = VALUES(specialty),
    consultation_fee = VALUES(consultation_fee),
    introduction = VALUES(introduction),
    online_status = VALUES(online_status);

INSERT INTO doctor_profile
    (user_id, department_id, title, specialty, consultation_fee, introduction, online_status, version)
SELECT u.id, d.id, '主治医师', '小儿发热、腹泻、呼吸道感染', 39.00,
       '长期从事儿科门诊工作，熟悉儿童常见病与多发病。', 0, 0
FROM sys_user u
JOIN department d ON d.code = 'PEDIATRICS'
WHERE u.phone = '13800138006'
ON DUPLICATE KEY UPDATE
    department_id = VALUES(department_id),
    title = VALUES(title),
    specialty = VALUES(specialty),
    consultation_fee = VALUES(consultation_fee),
    introduction = VALUES(introduction),
    online_status = VALUES(online_status);
