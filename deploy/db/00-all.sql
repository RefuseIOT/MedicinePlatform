-- 智慧医疗平台 · 演示环境一键初始化（init + V1..V11 + S2/S3 联调种子）
-- 由 deploy/db/00-all.sql 统一挂载到 MySQL /docker-entrypoint-initdb.d/

-- 智慧医疗在线问诊与处方流转平台 · S0 数据库初始化脚本（identity 模块）
-- 只建 sys_user 表；其余表按 Sprint 增量创建（见《系统设计规格说明书》§7.1）。
-- 本脚本可重复执行。
CREATE DATABASE IF NOT EXISTS medicine
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE medicine;

CREATE TABLE IF NOT EXISTS sys_user (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    phone      VARCHAR(20)  NOT NULL COMMENT '手机号（登录账号）',
    password   VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码摘要',
    name       VARCHAR(50)  NOT NULL COMMENT '姓名',
    role       VARCHAR(20)  NOT NULL COMMENT '角色：PATIENT/DOCTOR/PHARMACIST/ADMIN',
    status     VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/DISABLED',
    created_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    updated_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_phone (phone)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '用户表';

-- 种子账号：四个角色各一个，密码均为 123456（BCrypt 存储，各自独立盐）。
INSERT IGNORE INTO sys_user (phone, password, name, role, status) VALUES
    ('13800138001', '$2a$10$Yw8DSuoJ0Q95ITXKk5gQeOzF6KGGYXNn5TlbS0aSusbaYtcpwUAGa', '张患者',   'PATIENT',     'ACTIVE'),
    ('13800138002', '$2a$10$kd5lSIBCTlq7Ao8E5Vx0Se.HRIQoTQn8hnMSVN6RkXxyqn.AF9NdG', '李医生',   'DOCTOR',      'ACTIVE'),
    ('13800138003', '$2a$10$Eg5BfFPz6Wvu7/ShOZhAp..uIquNBrhTrbcj9huAi.qiqjyPv.g76', '王药师',   'PHARMACIST',  'ACTIVE'),
    ('13800138004', '$2a$10$QC0TQnprtMIU5dsxPqSP1eCKmCryMzhlzyUNIQzhoOQrGZFrEiWOm', '赵管理员', 'ADMIN',       'ACTIVE');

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
    CONSTRAINT chk_order_no_prescription CHECK (no_prescription IN (0, 1)),
    CONSTRAINT chk_order_illness CHECK (CHAR_LENGTH(illness_description) BETWEEN 10 AND 500)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '问诊订单表';

-- ----------------------------------------------------------------------------
-- 4. 种子数据：科室、医生账号与医生档案
--    全部为虚构演示数据；密码均为 123456 的 BCrypt 摘要（复用 S0 医生账号摘要）。
--    使用 ON DUPLICATE KEY UPDATE 的 no-op 分支：已存在则跳过，避免重复执行把
--    运营修改过的 status / sort_no / consultation_fee / online_status 重置回种子值；
--    同时保留其它错误（如外键、长度）的正常报错，不像 INSERT IGNORE 那样吞掉。
-- ----------------------------------------------------------------------------
INSERT INTO department (code, name, sort_no, status) VALUES
    ('INTERNAL',     '内科',   10, 'ENABLED'),
    ('SURGERY',      '外科',   20, 'ENABLED'),
    ('PEDIATRICS',   '儿科',   30, 'ENABLED'),
    ('OBGYN',        '妇产科', 40, 'ENABLED'),
    ('DERMATOLOGY',  '皮肤科', 50, 'ENABLED'),
    ('OPHTHALMOLOGY','眼科',   60, 'ENABLED')
ON DUPLICATE KEY UPDATE code = code;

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
ON DUPLICATE KEY UPDATE user_id = user_id;

INSERT INTO doctor_profile
    (user_id, department_id, title, specialty, consultation_fee, introduction, online_status, version)
SELECT u.id, d.id, '副主任医师', '甲状腺、乳腺、疝等普外科常见病', 59.00,
       '擅长普外科常见病的微创治疗。', 1, 0
FROM sys_user u
JOIN department d ON d.code = 'SURGERY'
WHERE u.phone = '13800138005'
ON DUPLICATE KEY UPDATE user_id = user_id;

INSERT INTO doctor_profile
    (user_id, department_id, title, specialty, consultation_fee, introduction, online_status, version)
SELECT u.id, d.id, '主治医师', '小儿发热、腹泻、呼吸道感染', 39.00,
       '长期从事儿科门诊工作，熟悉儿童常见病与多发病。', 0, 0
FROM sys_user u
JOIN department d ON d.code = 'PEDIATRICS'
WHERE u.phone = '13800138006'
ON DUPLICATE KEY UPDATE user_id = user_id;

-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S2 增量脚本
-- 范围：catalog（drug）+ consultation（consultation_message）
--       + prescription（prescription、prescription_item、prescription_flow_record）
-- 前置：已执行 S0 init.sql、V1__s1_catalog_consultation.sql
-- 幂等：CREATE TABLE IF NOT EXISTS + 种子 no-op ON DUPLICATE KEY UPDATE
-- 依据：docs/02-design/数据库设计说明书.md；《系统设计规格说明书》v2.0 §7.1
-- ============================================================================

SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 1. drug 药品表（catalog 模块）
--    药品不扣库存；停用只影响“能否开入新处方”，历史处方以快照为准。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS drug (
    id                    BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    code                  VARCHAR(50)   NOT NULL COMMENT '药品编码，唯一',
    name                  VARCHAR(100)  NOT NULL COMMENT '药品名',
    specification         VARCHAR(100)  NOT NULL COMMENT '规格',
    unit_price            DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '单价（元）',
    prescription_required TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否处方药：0 OTC，1 处方药',
    status                VARCHAR(20)   NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    version               INT           NOT NULL DEFAULT 0 COMMENT '版本号（乐观锁）',
    created_at            DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    updated_at            DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_drug_code (code),
    KEY idx_drug_name (name),
    KEY idx_drug_status (status),
    CONSTRAINT chk_drug_price CHECK (unit_price >= 0),
    CONSTRAINT chk_drug_prescription CHECK (prescription_required IN (0, 1)),
    CONSTRAINT chk_drug_status CHECK (status IN ('ENABLED', 'DISABLED'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '药品表';

-- ----------------------------------------------------------------------------
-- 2. consultation_message 问诊消息表（consultation 模块）
--    IMAGE 消息的 content 存上传文件的相对路径；文本消息存正文。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS consultation_message (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_id     BIGINT        NOT NULL COMMENT '问诊订单 ID',
    sender_id    BIGINT        NOT NULL COMMENT '发送人用户 ID',
    message_type VARCHAR(20)   NOT NULL COMMENT '消息类型：TEXT/IMAGE',
    content      VARCHAR(2000) NOT NULL COMMENT '文本正文或图片相对路径',
    sent_at      DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '发送时间',
    PRIMARY KEY (id),
    KEY idx_message_order_time (order_id, sent_at),
    KEY idx_message_sender (sender_id),
    CONSTRAINT fk_message_order FOREIGN KEY (order_id) REFERENCES consultation_order (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_message_sender FOREIGN KEY (sender_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_message_type CHECK (message_type IN ('TEXT', 'IMAGE')),
    CONSTRAINT chk_message_content CHECK (CHAR_LENGTH(content) BETWEEN 1 AND 2000)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '问诊消息表';

-- ----------------------------------------------------------------------------
-- 3. prescription 处方表（prescription 模块）
--    状态 6 个；status + version 是状态机与乐观锁的落点。
--    审核人/审核时间以 prescription_flow_record 为准，本表不重复存储。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS prescription (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    prescription_no VARCHAR(32)  NOT NULL COMMENT '处方号，唯一',
    order_id        BIGINT       NOT NULL COMMENT '问诊订单 ID',
    doctor_id       BIGINT       NOT NULL COMMENT '开方医生用户 ID',
    patient_id      BIGINT       NOT NULL COMMENT '患者用户 ID（冗余快照，便于患者查询）',
    diagnosis       VARCHAR(500) NOT NULL DEFAULT '' COMMENT '诊断',
    status          VARCHAR(32)  NOT NULL COMMENT '状态：DRAFT/PENDING_REVIEW/REJECTED/PENDING_DISPENSING/DISPENSED/CANCELLED',
    reject_reason   VARCHAR(500) NULL COMMENT '药师驳回理由（≥10 字）',
    cancel_reason   VARCHAR(255) NULL COMMENT '作废来源：DRAFT_DISCARD/REJECTED_ABANDON/EXPIRED；人类可读原因见 prescription_flow_record.reason',
    submitted_at    DATETIME(3)  NULL COMMENT '提交审核时间',
    valid_until     DATETIME(3)  NULL COMMENT '有效期至（审核通过时间 + 3 天）',
    dispensed_at    DATETIME(3)  NULL COMMENT '核销时间',
    version         INT          NOT NULL DEFAULT 0 COMMENT '版本号（乐观锁）',
    created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    updated_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_prescription_no (prescription_no),
    KEY idx_prescription_order (order_id),
    KEY idx_prescription_doctor_status (doctor_id, status),
    KEY idx_prescription_patient_created (patient_id, created_at),
    KEY idx_prescription_status_created (status, created_at),
    KEY idx_prescription_status_submitted (status, submitted_at),
    KEY idx_prescription_status_valid (status, valid_until),
    CONSTRAINT fk_prescription_order FOREIGN KEY (order_id) REFERENCES consultation_order (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_prescription_doctor FOREIGN KEY (doctor_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_prescription_patient FOREIGN KEY (patient_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_prescription_status CHECK (status IN (
        'DRAFT', 'PENDING_REVIEW', 'REJECTED', 'PENDING_DISPENSING', 'DISPENSED', 'CANCELLED')),
    CONSTRAINT chk_prescription_cancel CHECK (cancel_reason IS NULL OR cancel_reason IN (
        'DRAFT_DISCARD', 'REJECTED_ABANDON', 'EXPIRED')),
    CONSTRAINT chk_prescription_diagnosis CHECK (CHAR_LENGTH(diagnosis) <= 500)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '处方表';

-- ----------------------------------------------------------------------------
-- 4. prescription_item 处方明细表（prescription 模块）
--    名称/规格/单价快照保证药品调价或停用后历史处方仍可还原；
--    同一处方内 sort_no 唯一（顺序）且 drug_id 唯一（防止重复用药）。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS prescription_item (
    id                     BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    prescription_id        BIGINT        NOT NULL COMMENT '处方 ID',
    drug_id                BIGINT        NOT NULL COMMENT '药品 ID',
    drug_name_snapshot     VARCHAR(100)  NOT NULL COMMENT '药品名称快照',
    specification_snapshot VARCHAR(100)  NOT NULL COMMENT '规格快照',
    unit_price_snapshot    DECIMAL(10,2) NOT NULL COMMENT '单价快照（元）',
    quantity               INT           NOT NULL COMMENT '数量（1～999）',
    dosage                 VARCHAR(255)  NOT NULL COMMENT '用法用量',
    days                   INT           NOT NULL COMMENT '用药天数（1～30）',
    sort_no                INT           NOT NULL COMMENT '明细排序号（≥1）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_prescription_item_sort (prescription_id, sort_no),
    UNIQUE KEY uk_prescription_item_drug (prescription_id, drug_id),
    KEY idx_item_drug (drug_id),
    CONSTRAINT fk_item_prescription FOREIGN KEY (prescription_id) REFERENCES prescription (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_item_drug FOREIGN KEY (drug_id) REFERENCES drug (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_item_price CHECK (unit_price_snapshot >= 0),
    CONSTRAINT chk_item_quantity CHECK (quantity BETWEEN 1 AND 999),
    CONSTRAINT chk_item_days CHECK (days BETWEEN 1 AND 30),
    CONSTRAINT chk_item_sort CHECK (sort_no >= 1),
    CONSTRAINT chk_item_dosage CHECK (CHAR_LENGTH(dosage) BETWEEN 1 AND 255)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '处方明细表';

-- ----------------------------------------------------------------------------
-- 5. prescription_flow_record 处方流转记录表（prescription 模块）
--    只追加、不修改、不删除；T1～T9 每次迁移一条，支撑 UC-16 状态时间线。
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS prescription_flow_record (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    prescription_id BIGINT       NOT NULL COMMENT '处方 ID',
    action          VARCHAR(32)  NOT NULL COMMENT '动作：SUBMIT/WITHDRAW/APPROVE/REJECT/RESUBMIT/DISCARD/ABANDON/DISPENSE/EXPIRE',
    from_status     VARCHAR(32)  NOT NULL COMMENT '源状态',
    to_status       VARCHAR(32)  NOT NULL COMMENT '目标状态',
    operator_id     BIGINT       NULL COMMENT '操作人用户 ID；系统任务为空',
    reason          VARCHAR(500) NULL COMMENT '驳回/作废原因',
    created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '发生时间',
    PRIMARY KEY (id),
    KEY idx_flow_prescription_time (prescription_id, created_at),
    KEY idx_flow_action (action),
    KEY idx_flow_operator (operator_id),
    CONSTRAINT fk_flow_prescription FOREIGN KEY (prescription_id) REFERENCES prescription (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_flow_operator FOREIGN KEY (operator_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_flow_action CHECK (action IN (
        'SUBMIT', 'WITHDRAW', 'APPROVE', 'REJECT', 'RESUBMIT', 'DISCARD', 'ABANDON', 'DISPENSE', 'EXPIRE')),
    CONSTRAINT chk_flow_from_status CHECK (from_status IN (
        'DRAFT', 'PENDING_REVIEW', 'REJECTED', 'PENDING_DISPENSING', 'DISPENSED', 'CANCELLED')),
    CONSTRAINT chk_flow_to_status CHECK (to_status IN (
        'DRAFT', 'PENDING_REVIEW', 'REJECTED', 'PENDING_DISPENSING', 'DISPENSED', 'CANCELLED'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '处方流转记录表';

-- ----------------------------------------------------------------------------
-- 6. 种子数据：药品目录（全部虚构，不扣库存）
-- 已存在则跳过，避免重复执行把运营修改过的 status / unit_price 重置回种子值；
-- 使用 no-op 的 ON DUPLICATE KEY UPDATE，保留其它错误（如外键、长度）的正常报错。
-- ----------------------------------------------------------------------------
INSERT INTO drug (code, name, specification, unit_price, prescription_required, status, version) VALUES
    ('DRUG001', '阿莫西林胶囊',       '0.25g×24粒', 18.50, 1, 'ENABLED', 0),
    ('DRUG002', '布洛芬缓释胶囊',     '0.3g×20粒',  22.80, 0, 'ENABLED', 0),
    ('DRUG003', '氯雷他定片',         '10mg×12片',  15.60, 0, 'ENABLED', 0),
    ('DRUG004', '蒙脱石散',           '3g×10袋',    12.00, 0, 'ENABLED', 0),
    ('DRUG005', '奥美拉唑肠溶胶囊',   '20mg×14粒',  28.90, 1, 'ENABLED', 0)
ON DUPLICATE KEY UPDATE code = code;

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

-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S2 增补脚本（V5）
-- 范围：consultation_message 稳定分页索引
-- 前置：已执行 V2__s2_prescription.sql（本脚本只改索引，不新增表/列）
-- 幂等：索引存在性检查；重复执行只会在“缺失时补建”，不会报 Duplicate key name
-- 依据：docs/02-design/数据库设计说明书.md（消息前后翻页）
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

-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S5 医生评价
-- 范围：doctor_review（患者对完成问诊的医生做五星评价）
-- 前置：V1（consultation_order）、init/V1（sys_user）
-- 幂等：CREATE TABLE IF NOT EXISTS；本表只允许患者创建、管理员改可见状态
-- ============================================================================

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS doctor_review (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_id    BIGINT       NOT NULL COMMENT '问诊订单（一单一评）',
    patient_id  BIGINT       NOT NULL COMMENT '评价患者',
    doctor_id   BIGINT       NOT NULL COMMENT '被评价医生',
    rating      TINYINT      NOT NULL COMMENT '总分 1～5',
    dimensions  JSON         NULL COMMENT '分类星级：patience/clarity/professionalism/medicationGuidance/purchaseConvenience/helpfulness/efficacy，值 1～5',
    tags        JSON         NULL COMMENT '评价标签，最多 5 个',
    comment     VARCHAR(500) NULL COMMENT '文字评价',
    anonymous   TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否匿名：0 否，1 是',
    status      VARCHAR(20)  NOT NULL DEFAULT 'VISIBLE' COMMENT '状态：VISIBLE/HIDDEN',
    created_at  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '提交时间',
    updated_at  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_review_order (order_id),
    KEY idx_review_doctor_time (doctor_id, created_at),
    KEY idx_review_patient (patient_id),
    CONSTRAINT fk_review_order FOREIGN KEY (order_id) REFERENCES consultation_order (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_review_patient FOREIGN KEY (patient_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_review_doctor FOREIGN KEY (doctor_id) REFERENCES sys_user (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_review_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT chk_review_anonymous CHECK (anonymous IN (0, 1)),
    CONSTRAINT chk_review_status CHECK (status IN ('VISIBLE', 'HIDDEN'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '医生评价表';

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

-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S2 联调种子数据（开发/演示专用）
-- 用途：给 S2「图文问诊 / 药品目录 / 医生开方」提供可直接查询的真实数据：
--       3 个进行中订单 + 4 条消息；草稿 / 待审核 / 已驳回 三种处方各 1 张。
-- 前置：init.sql → V1 → V2（V4 可选；本脚本不依赖 operation_log）
-- 幂等：订单/处方按业务号 NOT EXISTS；明细/流转记录按所属处方是否已有数据；
--       消息按订单是否已有消息。重复执行不会重复插入，也不会覆盖已改数据。
-- 注意：这是联调数据，不是迁移脚本，生产环境不要执行。
-- 账号：张患者 13800138001、李医生 13800138002、王药师 13800138003（密码均为 123456）。
-- ============================================================================

SET NAMES utf8mb4;

-- ----------------------------------------------------------------------------
-- 0. 定位种子账号与科室；缺账号时直接报错，避免插出半套数据
-- ----------------------------------------------------------------------------
SET @patient_id    := (SELECT id FROM sys_user WHERE phone = '13800138001' AND role = 'PATIENT'    LIMIT 1);
SET @doctor_id     := (SELECT id FROM sys_user WHERE phone = '13800138002' AND role = 'DOCTOR'     LIMIT 1);
SET @pharmacist_id := (SELECT id FROM sys_user WHERE phone = '13800138003' AND role = 'PHARMACIST' LIMIT 1);

DROP PROCEDURE IF EXISTS sp_seed_s2_assert;
DELIMITER $$
CREATE PROCEDURE sp_seed_s2_assert()
BEGIN
    IF @patient_id IS NULL OR @doctor_id IS NULL OR @pharmacist_id IS NULL THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'S2 种子前置不满足：缺少 13800138001/002/003 账号，请先执行 init.sql 与 V1';
    END IF;
END$$
DELIMITER ;
CALL sp_seed_s2_assert();
DROP PROCEDURE IF EXISTS sp_seed_s2_assert;

-- ----------------------------------------------------------------------------
-- 1. 三个进行中订单（医生 李医生 / 患者 张患者）
--    DRAFT 用 001，PENDING_REVIEW 用 002，REJECTED 用 003；
--    订单时间拉开，便于前端按创建时间排序时看到稳定顺序。
-- ----------------------------------------------------------------------------
INSERT INTO consultation_order
    (order_no, patient_id, doctor_id, illness_description, consultation_fee,
     status, paid_at, accepted_at, refund_status, no_prescription, version, created_at, updated_at)
SELECT 'SEED-S2-ORDER-001', @patient_id, @doctor_id,
       '反复咳嗽伴咽痛三天，夜间加重，无发热，既往无药物过敏史。',
       COALESCE((SELECT consultation_fee FROM doctor_profile WHERE user_id = @doctor_id), 49.00),
       'IN_CONSULTATION', NOW(3) - INTERVAL 130 MINUTE, NOW(3) - INTERVAL 125 MINUTE,
       'NONE', 0, 0, NOW(3) - INTERVAL 130 MINUTE, NOW(3) - INTERVAL 125 MINUTE
WHERE NOT EXISTS (SELECT 1 FROM consultation_order WHERE order_no = 'SEED-S2-ORDER-001');

INSERT INTO consultation_order
    (order_no, patient_id, doctor_id, illness_description, consultation_fee,
     status, paid_at, accepted_at, refund_status, no_prescription, version, created_at, updated_at)
SELECT 'SEED-S2-ORDER-002', @patient_id, @doctor_id,
       '鼻塞流涕两天，伴轻微头痛，无发热，既往有过敏性鼻炎史。',
       COALESCE((SELECT consultation_fee FROM doctor_profile WHERE user_id = @doctor_id), 49.00),
       'IN_CONSULTATION', NOW(3) - INTERVAL 60 MINUTE, NOW(3) - INTERVAL 55 MINUTE,
       'NONE', 0, 0, NOW(3) - INTERVAL 60 MINUTE, NOW(3) - INTERVAL 55 MINUTE
WHERE NOT EXISTS (SELECT 1 FROM consultation_order WHERE order_no = 'SEED-S2-ORDER-002');

INSERT INTO consultation_order
    (order_no, patient_id, doctor_id, illness_description, consultation_fee,
     status, paid_at, accepted_at, refund_status, no_prescription, version, created_at, updated_at)
SELECT 'SEED-S2-ORDER-003', @patient_id, @doctor_id,
       '腹泻三次，伴脐周隐痛，无发热，自服蒙脱石散后稍有缓解。',
       COALESCE((SELECT consultation_fee FROM doctor_profile WHERE user_id = @doctor_id), 49.00),
       'IN_CONSULTATION', NOW(3) - INTERVAL 4 HOUR, NOW(3) - INTERVAL 235 MINUTE,
       'NONE', 0, 0, NOW(3) - INTERVAL 4 HOUR, NOW(3) - INTERVAL 235 MINUTE
WHERE NOT EXISTS (SELECT 1 FROM consultation_order WHERE order_no = 'SEED-S2-ORDER-003');

-- ----------------------------------------------------------------------------
-- 2. 三张处方：草稿 / 待审核 / 已驳回
-- ----------------------------------------------------------------------------
INSERT INTO prescription
    (prescription_no, order_id, doctor_id, patient_id, diagnosis, status,
     reject_reason, submitted_at, valid_until, dispensed_at, version, created_at, updated_at)
SELECT 'RXSEED20261207001', o.id, @doctor_id, @patient_id,
       '急性上呼吸道感染（草稿，待补充用法用量）', 'DRAFT',
       NULL, NULL, NULL, NULL, 0, NOW(3) - INTERVAL 100 MINUTE, NOW(3) - INTERVAL 100 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S2-ORDER-001'
  AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'RXSEED20261207001');

INSERT INTO prescription
    (prescription_no, order_id, doctor_id, patient_id, diagnosis, status,
     reject_reason, submitted_at, valid_until, dispensed_at, version, created_at, updated_at)
SELECT 'RXSEED20261207002', o.id, @doctor_id, @patient_id,
       '急性上呼吸道感染', 'PENDING_REVIEW',
       NULL, NOW(3) - INTERVAL 30 MINUTE, NULL, NULL, 1,
       NOW(3) - INTERVAL 50 MINUTE, NOW(3) - INTERVAL 30 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S2-ORDER-002'
  AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'RXSEED20261207002');

INSERT INTO prescription
    (prescription_no, order_id, doctor_id, patient_id, diagnosis, status,
     reject_reason, submitted_at, valid_until, dispensed_at, version, created_at, updated_at)
SELECT 'RXSEED20261207003', o.id, @doctor_id, @patient_id,
       '急性胃肠炎', 'REJECTED',
       '蒙脱石散用法用量描述不完整，请补充单次剂量与每日频次后重新提交。',
       NOW(3) - INTERVAL 180 MINUTE, NULL, NULL, 2,
       NOW(3) - INTERVAL 200 MINUTE, NOW(3) - INTERVAL 170 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S2-ORDER-003'
  AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'RXSEED20261207003');

-- ----------------------------------------------------------------------------
-- 3. 处方明细（按药品编码取快照，保证与 drug 当前数据一致）
--    每张处方各插一条语句；WHERE NOT EXISTS 按 sort_no 判断是否已插过。
-- ----------------------------------------------------------------------------
INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       2, '口服，一次 1 粒，一日 3 次，饭后服用', 5, 1
FROM prescription p JOIN drug d ON d.code = 'DRUG001'
WHERE p.prescription_no = 'RXSEED20261207001'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 1)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       1, '口服，一次 1 片，每晚 1 次', 7, 2
FROM prescription p JOIN drug d ON d.code = 'DRUG003'
WHERE p.prescription_no = 'RXSEED20261207001'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 2)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       2, '口服，一次 1 粒，一日 3 次', 5, 1
FROM prescription p JOIN drug d ON d.code = 'DRUG001'
WHERE p.prescription_no = 'RXSEED20261207002'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 1)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       1, '口服，一次 1 粒，一日 2 次，疼痛时服用', 3, 2
FROM prescription p JOIN drug d ON d.code = 'DRUG002'
WHERE p.prescription_no = 'RXSEED20261207002'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 2)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       1, '口服，一次 1 袋，一日 3 次', 3, 1
FROM prescription p JOIN drug d ON d.code = 'DRUG004'
WHERE p.prescription_no = 'RXSEED20261207003'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 1)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

-- ----------------------------------------------------------------------------
-- 4. 流转记录：待审核 = SUBMIT；已驳回 = SUBMIT + REJECT
-- ----------------------------------------------------------------------------
INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'SUBMIT', 'DRAFT', 'PENDING_REVIEW', @doctor_id, NULL, p.submitted_at
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261207002'
  AND NOT EXISTS (
      SELECT 1 FROM prescription_flow_record f
      WHERE f.prescription_id = p.id AND f.action = 'SUBMIT'
  );

INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'SUBMIT', 'DRAFT', 'PENDING_REVIEW', @doctor_id, NULL, p.submitted_at
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261207003'
  AND NOT EXISTS (
      SELECT 1 FROM prescription_flow_record f
      WHERE f.prescription_id = p.id AND f.action = 'SUBMIT'
  );

INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'REJECT', 'PENDING_REVIEW', 'REJECTED', @pharmacist_id,
       '蒙脱石散用法用量描述不完整，请补充单次剂量与每日频次后重新提交。',
       p.submitted_at + INTERVAL 5 MINUTE
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261207003'
  AND NOT EXISTS (
      SELECT 1 FROM prescription_flow_record f
      WHERE f.prescription_id = p.id AND f.action = 'REJECT'
  );

-- ----------------------------------------------------------------------------
-- 5. 订单 001 的图文问诊消息（订单内无消息时才插入，避免重复）
-- ----------------------------------------------------------------------------
-- 一条 INSERT ... UNION ALL 完成 4 条消息：NOT EXISTS 在同一条语句内只判断
-- 语句开始前的消息数，因此不会出现“插完第 1 条后其余 3 条被跳过”的问题。
INSERT INTO consultation_message (order_id, sender_id, message_type, content, sent_at)
SELECT o.id, @patient_id, 'TEXT', '医生您好，这两天咳嗽加重，晚上更明显。', NOW(3) - INTERVAL 100 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S2-ORDER-001'
  AND NOT EXISTS (SELECT 1 FROM consultation_message m WHERE m.order_id = o.id)
UNION ALL
SELECT o.id, @doctor_id, 'TEXT', '有没有发热、胸闷或呼吸困难？痰是什么颜色？', NOW(3) - INTERVAL 98 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S2-ORDER-001'
  AND NOT EXISTS (SELECT 1 FROM consultation_message m WHERE m.order_id = o.id)
UNION ALL
SELECT o.id, @patient_id, 'TEXT', '没有发热，也不胸闷；痰是白色的，量不多。', NOW(3) - INTERVAL 96 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S2-ORDER-001'
  AND NOT EXISTS (SELECT 1 FROM consultation_message m WHERE m.order_id = o.id)
UNION ALL
SELECT o.id, @doctor_id, 'TEXT', '了解了。先按处方用药，注意休息和饮水，症状加重随时复诊。', NOW(3) - INTERVAL 94 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S2-ORDER-001'
  AND NOT EXISTS (SELECT 1 FROM consultation_message m WHERE m.order_id = o.id);

-- ----------------------------------------------------------------------------
-- 6. 执行结果自检（可选查看）：应看到 3 张处方，状态分别为 DRAFT/PENDING_REVIEW/REJECTED
-- ----------------------------------------------------------------------------
SELECT p.prescription_no, p.status,
       (SELECT COUNT(*) FROM prescription_item i WHERE i.prescription_id = p.id) AS item_count,
       (SELECT COUNT(*) FROM prescription_flow_record f WHERE f.prescription_id = p.id) AS flow_count,
       o.order_no
FROM prescription p
JOIN consultation_order o ON o.id = p.order_id
WHERE p.prescription_no IN ('RXSEED20261207001', 'RXSEED20261207002', 'RXSEED20261207003')
ORDER BY p.prescription_no;

-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S3 联调种子数据（开发/演示专用）
-- 用途：给 S3「药师审核通过 / 驳回 / 医生修改重提」提供真实数据：
--       待审核、已驳回、驳回后重提、审核通过（待核销）四种场景各 1 张处方。
-- 前置：init.sql → V1 → V2（V6 可选；本脚本不依赖 V6，但建议先跑以保证约束生效）
-- 幂等：订单/处方按业务号 NOT EXISTS；明细按 sort_no、流转按 action 判重。
-- 注意：这是联调数据，不是迁移脚本，生产环境不要执行。
-- 账号：张患者 13800138001、李医生 13800138002、王药师 13800138003（密码均为 123456）。
-- ============================================================================

SET NAMES utf8mb4;

SET @patient_id    := (SELECT id FROM sys_user WHERE phone = '13800138001' AND role = 'PATIENT'    LIMIT 1);
SET @doctor_id     := (SELECT id FROM sys_user WHERE phone = '13800138002' AND role = 'DOCTOR'     LIMIT 1);
SET @pharmacist_id := (SELECT id FROM sys_user WHERE phone = '13800138003' AND role = 'PHARMACIST' LIMIT 1);

DROP PROCEDURE IF EXISTS sp_seed_s3_assert;
DELIMITER $$
CREATE PROCEDURE sp_seed_s3_assert()
BEGIN
    IF @patient_id IS NULL OR @doctor_id IS NULL OR @pharmacist_id IS NULL THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'S3 种子前置不满足：缺少 13800138001/002/003 账号，请先执行 init.sql 与 V1';
    END IF;
END$$
DELIMITER ;
CALL sp_seed_s3_assert();
DROP PROCEDURE IF EXISTS sp_seed_s3_assert;

-- ----------------------------------------------------------------------------
-- 1. 四个进行中订单（S3 审核发生在问诊进行中）
-- ----------------------------------------------------------------------------
INSERT INTO consultation_order
    (order_no, patient_id, doctor_id, illness_description, consultation_fee,
     status, paid_at, accepted_at, refund_status, no_prescription, version, created_at, updated_at)
SELECT 'SEED-S3-ORDER-001', @patient_id, @doctor_id,
       '咳嗽咳痰五天，伴轻度胸闷，无发热，既往体健。',
       COALESCE((SELECT consultation_fee FROM doctor_profile WHERE user_id = @doctor_id), 49.00),
       'IN_CONSULTATION', NOW(3) - INTERVAL 168 MINUTE, NOW(3) - INTERVAL 165 MINUTE,
       'NONE', 0, 0, NOW(3) - INTERVAL 170 MINUTE, NOW(3) - INTERVAL 165 MINUTE
WHERE NOT EXISTS (SELECT 1 FROM consultation_order WHERE order_no = 'SEED-S3-ORDER-001');

INSERT INTO consultation_order
    (order_no, patient_id, doctor_id, illness_description, consultation_fee,
     status, paid_at, accepted_at, refund_status, no_prescription, version, created_at, updated_at)
SELECT 'SEED-S3-ORDER-002', @patient_id, @doctor_id,
       '反复打喷嚏流清涕一周，接触花粉后加重，既往过敏性鼻炎。',
       COALESCE((SELECT consultation_fee FROM doctor_profile WHERE user_id = @doctor_id), 49.00),
       'IN_CONSULTATION', NOW(3) - INTERVAL 328 MINUTE, NOW(3) - INTERVAL 325 MINUTE,
       'NONE', 0, 0, NOW(3) - INTERVAL 330 MINUTE, NOW(3) - INTERVAL 325 MINUTE
WHERE NOT EXISTS (SELECT 1 FROM consultation_order WHERE order_no = 'SEED-S3-ORDER-002');

INSERT INTO consultation_order
    (order_no, patient_id, doctor_id, illness_description, consultation_fee,
     status, paid_at, accepted_at, refund_status, no_prescription, version, created_at, updated_at)
SELECT 'SEED-S3-ORDER-003', @patient_id, @doctor_id,
       '腹泻伴恶心两天，每日三到四次，无发热，无脱水表现。',
       COALESCE((SELECT consultation_fee FROM doctor_profile WHERE user_id = @doctor_id), 49.00),
       'IN_CONSULTATION', NOW(3) - INTERVAL 448 MINUTE, NOW(3) - INTERVAL 445 MINUTE,
       'NONE', 0, 0, NOW(3) - INTERVAL 450 MINUTE, NOW(3) - INTERVAL 445 MINUTE
WHERE NOT EXISTS (SELECT 1 FROM consultation_order WHERE order_no = 'SEED-S3-ORDER-003');

INSERT INTO consultation_order
    (order_no, patient_id, doctor_id, illness_description, consultation_fee,
     status, paid_at, accepted_at, refund_status, no_prescription, version, created_at, updated_at)
SELECT 'SEED-S3-ORDER-004', @patient_id, @doctor_id,
       '咽痛伴低热一天，体温 37.8℃，无咳嗽，既往无药物过敏史。',
       COALESCE((SELECT consultation_fee FROM doctor_profile WHERE user_id = @doctor_id), 49.00),
       'IN_CONSULTATION', NOW(3) - INTERVAL 268 MINUTE, NOW(3) - INTERVAL 265 MINUTE,
       'NONE', 0, 0, NOW(3) - INTERVAL 270 MINUTE, NOW(3) - INTERVAL 265 MINUTE
WHERE NOT EXISTS (SELECT 1 FROM consultation_order WHERE order_no = 'SEED-S3-ORDER-004');

-- ----------------------------------------------------------------------------
-- 2. 四张处方：待审核 / 已驳回 / 重提后待审核 / 审核通过待核销
--    版本号与迁移次数一致：submit=1，reject=2，resubmit=3，approve=2。
-- ----------------------------------------------------------------------------
INSERT INTO prescription
    (prescription_no, order_id, doctor_id, patient_id, diagnosis, status,
     reject_reason, submitted_at, valid_until, dispensed_at, version, created_at, updated_at)
SELECT 'RXSEED20261208001', o.id, @doctor_id, @patient_id,
       '急性支气管炎', 'PENDING_REVIEW',
       NULL, NOW(3) - INTERVAL 150 MINUTE, NULL, NULL, 1,
       NOW(3) - INTERVAL 160 MINUTE, NOW(3) - INTERVAL 150 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S3-ORDER-001'
  AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'RXSEED20261208001');

INSERT INTO prescription
    (prescription_no, order_id, doctor_id, patient_id, diagnosis, status,
     reject_reason, submitted_at, valid_until, dispensed_at, version, created_at, updated_at)
SELECT 'RXSEED20261208002', o.id, @doctor_id, @patient_id,
       '过敏性鼻炎', 'REJECTED',
       '处方缺少氯雷他定的单次剂量与用药频次，请补充后重新提交。',
       NOW(3) - INTERVAL 310 MINUTE, NULL, NULL, 2,
       NOW(3) - INTERVAL 320 MINUTE, NOW(3) - INTERVAL 300 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S3-ORDER-002'
  AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'RXSEED20261208002');

INSERT INTO prescription
    (prescription_no, order_id, doctor_id, patient_id, diagnosis, status,
     reject_reason, submitted_at, valid_until, dispensed_at, version, created_at, updated_at)
SELECT 'RXSEED20261208003', o.id, @doctor_id, @patient_id,
       '急性胃肠炎', 'PENDING_REVIEW',
       NULL, NOW(3) - INTERVAL 70 MINUTE, NULL, NULL, 3,
       NOW(3) - INTERVAL 440 MINUTE, NOW(3) - INTERVAL 70 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S3-ORDER-003'
  AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'RXSEED20261208003');

INSERT INTO prescription
    (prescription_no, order_id, doctor_id, patient_id, diagnosis, status,
     reject_reason, submitted_at, valid_until, dispensed_at, version, created_at, updated_at)
SELECT 'RXSEED20261208004', o.id, @doctor_id, @patient_id,
       '急性咽炎', 'PENDING_DISPENSING',
       NULL, NOW(3) - INTERVAL 250 MINUTE,
       NOW(3) - INTERVAL 240 MINUTE + INTERVAL 3 DAY, NULL, 2,
       NOW(3) - INTERVAL 260 MINUTE, NOW(3) - INTERVAL 240 MINUTE
FROM consultation_order o
WHERE o.order_no = 'SEED-S3-ORDER-004'
  AND NOT EXISTS (SELECT 1 FROM prescription WHERE prescription_no = 'RXSEED20261208004');

-- ----------------------------------------------------------------------------
-- 3. 处方明细（快照取当前 drug 数据；按 sort_no 判重）
-- ----------------------------------------------------------------------------
INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       2, '口服，一次 1 粒，一日 3 次', 5, 1
FROM prescription p JOIN drug d ON d.code = 'DRUG001'
WHERE p.prescription_no = 'RXSEED20261208001'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 1)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       1, '口服，一次 1 片，每晚 1 次', 7, 2
FROM prescription p JOIN drug d ON d.code = 'DRUG003'
WHERE p.prescription_no = 'RXSEED20261208001'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 2)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       1, '口服，一次 1 片，每晚 1 次', 7, 1
FROM prescription p JOIN drug d ON d.code = 'DRUG003'
WHERE p.prescription_no = 'RXSEED20261208002'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 1)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       1, '口服，一次 1 袋，一日 3 次', 3, 1
FROM prescription p JOIN drug d ON d.code = 'DRUG004'
WHERE p.prescription_no = 'RXSEED20261208003'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 1)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       1, '口服，一次 1 粒，一日 1 次，早餐前服用', 14, 2
FROM prescription p JOIN drug d ON d.code = 'DRUG005'
WHERE p.prescription_no = 'RXSEED20261208003'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 2)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       2, '口服，一次 1 粒，一日 3 次', 5, 1
FROM prescription p JOIN drug d ON d.code = 'DRUG001'
WHERE p.prescription_no = 'RXSEED20261208004'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 1)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

INSERT INTO prescription_item
    (prescription_id, drug_id, drug_name_snapshot, specification_snapshot, unit_price_snapshot,
     quantity, dosage, days, sort_no)
SELECT p.id, d.id, d.name, d.specification, d.unit_price,
       1, '口服，一次 1 粒，一日 2 次，疼痛时服用', 3, 2
FROM prescription p JOIN drug d ON d.code = 'DRUG002'
WHERE p.prescription_no = 'RXSEED20261208004'
  AND NOT EXISTS (SELECT 1 FROM prescription_item i WHERE i.prescription_id = p.id AND i.sort_no = 2)
ON DUPLICATE KEY UPDATE sort_no = sort_no;

-- ----------------------------------------------------------------------------
-- 4. 流转记录（每个动作一条；按 action 判重）
-- ----------------------------------------------------------------------------
INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'SUBMIT', 'DRAFT', 'PENDING_REVIEW', @doctor_id, NULL, p.submitted_at
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261208001'
  AND NOT EXISTS (SELECT 1 FROM prescription_flow_record f
                  WHERE f.prescription_id = p.id AND f.action = 'SUBMIT');

INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'SUBMIT', 'DRAFT', 'PENDING_REVIEW', @doctor_id, NULL,
       NOW(3) - INTERVAL 310 MINUTE
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261208002'
  AND NOT EXISTS (SELECT 1 FROM prescription_flow_record f
                  WHERE f.prescription_id = p.id AND f.action = 'SUBMIT');

INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'REJECT', 'PENDING_REVIEW', 'REJECTED', @pharmacist_id,
       '处方缺少氯雷他定的单次剂量与用药频次，请补充后重新提交。',
       NOW(3) - INTERVAL 300 MINUTE
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261208002'
  AND NOT EXISTS (SELECT 1 FROM prescription_flow_record f
                  WHERE f.prescription_id = p.id AND f.action = 'REJECT');

INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'SUBMIT', 'DRAFT', 'PENDING_REVIEW', @doctor_id, NULL,
       NOW(3) - INTERVAL 430 MINUTE
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261208003'
  AND NOT EXISTS (SELECT 1 FROM prescription_flow_record f
                  WHERE f.prescription_id = p.id AND f.action = 'SUBMIT');

INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'REJECT', 'PENDING_REVIEW', 'REJECTED', @pharmacist_id,
       '蒙脱石散与奥美拉唑联用缺少间隔说明，请补充服药间隔后重新提交。',
       NOW(3) - INTERVAL 420 MINUTE
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261208003'
  AND NOT EXISTS (SELECT 1 FROM prescription_flow_record f
                  WHERE f.prescription_id = p.id AND f.action = 'REJECT');

INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'RESUBMIT', 'REJECTED', 'PENDING_REVIEW', @doctor_id, NULL,
       NOW(3) - INTERVAL 70 MINUTE
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261208003'
  AND NOT EXISTS (SELECT 1 FROM prescription_flow_record f
                  WHERE f.prescription_id = p.id AND f.action = 'RESUBMIT');

INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'SUBMIT', 'DRAFT', 'PENDING_REVIEW', @doctor_id, NULL,
       NOW(3) - INTERVAL 250 MINUTE
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261208004'
  AND NOT EXISTS (SELECT 1 FROM prescription_flow_record f
                  WHERE f.prescription_id = p.id AND f.action = 'SUBMIT');

INSERT INTO prescription_flow_record
    (prescription_id, action, from_status, to_status, operator_id, reason, created_at)
SELECT p.id, 'APPROVE', 'PENDING_REVIEW', 'PENDING_DISPENSING', @pharmacist_id, NULL,
       NOW(3) - INTERVAL 240 MINUTE
FROM prescription p
WHERE p.prescription_no = 'RXSEED20261208004'
  AND NOT EXISTS (SELECT 1 FROM prescription_flow_record f
                  WHERE f.prescription_id = p.id AND f.action = 'APPROVE');

-- ----------------------------------------------------------------------------
-- 5. 执行结果自检（可选查看）
-- ----------------------------------------------------------------------------
SELECT p.prescription_no, p.status, p.version,
       (SELECT COUNT(*) FROM prescription_item i WHERE i.prescription_id = p.id) AS item_count,
       (SELECT COUNT(*) FROM prescription_flow_record f WHERE f.prescription_id = p.id) AS flow_count,
       p.valid_until
FROM prescription p
WHERE p.prescription_no IN ('RXSEED20261208001', 'RXSEED20261208002',
                            'RXSEED20261208003', 'RXSEED20261208004')
ORDER BY p.prescription_no;

-- 仅保存主动退出且尚未到期的 JWT ID。账号级撤销复用 V1 的 sys_user.version。
CREATE TABLE IF NOT EXISTS revoked_jwt (
    token_id   CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'JWT ID',
    expires_at BIGINT NOT NULL COMMENT '令牌到期时间（Unix 秒）',
    PRIMARY KEY (token_id),
    KEY idx_revoked_jwt_expiry (expires_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
