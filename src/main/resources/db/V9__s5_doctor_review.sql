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
