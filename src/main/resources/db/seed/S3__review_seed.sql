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
