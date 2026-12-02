-- ============================================================================
-- 智慧医疗在线问诊与处方流转平台 · S0 域模型基线
-- 范围：sys_user（用户表）+ 四角色种子账号
-- 说明：本脚本属于「数据与领域模型」分支，不依赖任何后端骨架提交；
--       与 V1/V2/V4 一起可在空库上独立建出 10 张表。
-- 幂等：CREATE TABLE IF NOT EXISTS + INSERT IGNORE
-- ============================================================================

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS sys_user (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    phone         VARCHAR(20)  NOT NULL COMMENT '手机号（登录账号）',
    password      VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码摘要',
    name          VARCHAR(50)  NOT NULL COMMENT '姓名',
    role          VARCHAR(20)  NOT NULL COMMENT '角色：PATIENT/DOCTOR/PHARMACIST/ADMIN',
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/DISABLED',
    last_login_at DATETIME(3)  NULL COMMENT '最近登录时间',
    version       INT          NOT NULL DEFAULT 0 COMMENT '版本号（乐观锁）',
    created_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    updated_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_phone (phone)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '用户表';

-- 四类角色各一个种子账号，密码均为 123456（BCrypt 存储，各自独立盐）。
INSERT IGNORE INTO sys_user (phone, password, name, role, status) VALUES
    ('13800138001', '$2a$10$Yw8DSuoJ0Q95ITXKk5gQeOzF6KGGYXNn5TlbS0aSusbaYtcpwUAGa', '张患者',   'PATIENT',     'ACTIVE'),
    ('13800138002', '$2a$10$kd5lSIBCTlq7Ao8E5Vx0Se.HRIQoTQn8hnMSVN6RkXxyqn.AF9NdG', '李医生',   'DOCTOR',      'ACTIVE'),
    ('13800138003', '$2a$10$Eg5BfFPz6Wvu7/ShOZhAp..uIquNBrhTrbcj9huAi.qiqjyPv.g76', '王药师',   'PHARMACIST',  'ACTIVE'),
    ('13800138004', '$2a$10$QC0TQnprtMIU5dsxPqSP1eCKmCryMzhlzyUNIQzhoOQrGZFrEiWOm', '赵管理员', 'ADMIN',       'ACTIVE');
