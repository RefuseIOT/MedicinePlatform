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
