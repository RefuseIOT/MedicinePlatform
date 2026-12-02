-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S2 增量脚本
-- 范围：catalog（drug）+ consultation（consultation_message）
--       + prescription（prescription、prescription_item、prescription_flow_record）
-- 前置：已执行 V0__s0_sys_user.sql、V1__s1_catalog_consultation.sql
-- 幂等：CREATE TABLE IF NOT EXISTS + 种子 ON DUPLICATE KEY UPDATE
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
-- ----------------------------------------------------------------------------
INSERT INTO drug (code, name, specification, unit_price, prescription_required, status, version) VALUES
    ('DRUG001', '阿莫西林胶囊',       '0.25g×24粒', 18.50, 1, 'ENABLED', 0),
    ('DRUG002', '布洛芬缓释胶囊',     '0.3g×20粒',  22.80, 0, 'ENABLED', 0),
    ('DRUG003', '氯雷他定片',         '10mg×12片',  15.60, 0, 'ENABLED', 0),
    ('DRUG004', '蒙脱石散',           '3g×10袋',    12.00, 0, 'ENABLED', 0),
    ('DRUG005', '奥美拉唑肠溶胶囊',   '20mg×14粒',  28.90, 1, 'ENABLED', 0)
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    specification = VALUES(specification),
    unit_price = VALUES(unit_price),
    prescription_required = VALUES(prescription_required),
    status = VALUES(status);
