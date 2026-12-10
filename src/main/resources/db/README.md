# 数据库脚本使用说明

本目录按 Sprint 增量维护数据库脚本，完整设计见 [`docs/02-design/数据库设计说明书.md`](../../../../docs/02-design/数据库设计说明书.md)。

## 脚本清单

| 顺序 | 脚本 | Sprint | 内容 |
|---:|---|---|---|
| 1 | `init.sql` | S0 | `sys_user` + 四角色种子账号（由 S0 后端骨架引入） |
| 2 | `V1__s1_catalog_consultation.sql` | S1 | `department`、`doctor_profile`、`consultation_order`；`sys_user` 补 `last_login_at/version`；科室/医生种子 |
| 3 | `V2__s2_prescription.sql` | S2 | `drug`、`consultation_message`、`prescription`、`prescription_item`、`prescription_flow_record`；药品种子 |
| 4 | `V4__s4_operation_log.sql` | S4 | `operation_log` |
| 5 | `V5__s2_message_pagination.sql` | S2 增补 | 把消息索引替换为 `(order_id, sent_at, id)`，保证同毫秒消息稳定排序/翻页 |
| 6 | `V6__s3_review_guards.sql` | S3 增补 | 驳回理由 10～500 字、待核销/已核销必须有 `valid_until`；禁止 UPDATE 流转记录 |
| 7 | `V7__s4_drug_safety.sql` | S4 增补 | `drug` 补 `strength/dose_unit/max_daily_dose/max_days/allergen/antibiotic_level`，并补演示药品上限 |
| 8 | `V8__s4_item_dose.sql` | S4 增补 | `prescription_item` 补 `single_dose/dose_unit/frequency_per_day`（机器预审用） |
| 9 | `V9__s5_doctor_review.sql` | S5 增补 | `doctor_review` 医生五星评价表（一单一评，分类星级/标签/匿名/隐藏） |
| 10 | `V10__s5_doctor_search.sql` | S5 增补 | `doctor_profile` 补医院/医院等级，追加 5 名演示医生（共 8 名） |
| — | `seed/S2__dev_seed.sql` | S2 联调（可选） | 3 个进行中订单、4 条消息、草稿/待审核/已驳回处方各 1 张 |
| — | `seed/S3__review_seed.sql` | S3 联调（可选） | 待审核、已驳回、重提后待审核、审核通过待核销处方各 1 张 |

> V3 不新增主表；S3 的约束/触发器在 `V6__s3_review_guards.sql`，联调种子在 `seed/S3__review_seed.sql`，因此没有 `V3__*.sql`。
> V5 只改 `consultation_message` 的索引；V6 只加 CHECK 与触发器；V7/V8 只给 `drug`、`prescription_item` 补可空的安全/剂量列，不新增表。两个 seed 都是开发联调数据，**不要在生产执行**。

## 执行方式

### 1. 建库

```bat
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS medicine DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
```

### 2. 按顺序执行（在仓库根目录）

```bat
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/init.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V1__s1_catalog_consultation.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V2__s2_prescription.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V4__s4_operation_log.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V5__s2_message_pagination.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V6__s3_review_guards.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V7__s4_drug_safety.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V8__s4_item_dose.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V9__s5_doctor_review.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V10__s5_doctor_search.sql"
```

联调种子（可选，仅开发/演示库，可重复执行）：

```bat
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/seed/S2__dev_seed.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/seed/S3__review_seed.sql"
```

上述 `-e "source <脚本>"` 形式在 cmd 与 PowerShell 中均可直接执行；不要使用 `<` 重定向（PowerShell 会报保留运算符错误），也不要用 `Get-Content | mysql`，避免编码变化。命令中的 `--default-character-set=utf8mb4` 用于保证中文种子不乱码。

> V1、V5、V6、V7、V8 使用 `DELIMITER` 与存储过程/触发器做幂等 DDL，这是 mysql 命令行客户端语法；JDBC/Flyway 不能直接执行这些脚本。本项目未接 Flyway，请按上面的 mysql CLI 方式执行。

### 3. 验证

```sql
-- 11 张表（干净库；只统计本项目表，避免旧库其他表干扰）
SELECT COUNT(*) FROM information_schema.tables
WHERE table_schema = 'medicine'
  AND table_name IN ('sys_user', 'department', 'doctor_profile', 'consultation_order',
                     'consultation_message', 'drug', 'prescription', 'prescription_item',
                     'prescription_flow_record', 'operation_log', 'doctor_review');
-- 应为 11

-- 处方 6 状态、订单 5 状态
SELECT status, COUNT(*) FROM prescription GROUP BY status;
SELECT status, COUNT(*) FROM consultation_order GROUP BY status;

-- 种子数据
SELECT COUNT(*) FROM sys_user;        -- 6
SELECT COUNT(*) FROM department;      -- 6
SELECT COUNT(*) FROM doctor_profile;  -- 3
SELECT COUNT(*) FROM drug;            -- 5

-- V5：消息索引应为 (order_id, sent_at, id)，且旧的 idx_message_order_time 已删除
SHOW INDEX FROM consultation_message;

-- V6：两条 CHECK + 流转记录 BEFORE UPDATE 触发器
SELECT CONSTRAINT_NAME, CHECK_CLAUSE
FROM information_schema.CHECK_CONSTRAINTS
WHERE CONSTRAINT_SCHEMA = 'medicine'
  AND CONSTRAINT_NAME IN ('chk_prescription_reject_reason', 'chk_prescription_valid_until');
SHOW TRIGGERS LIKE 'prescription_flow_record';

-- V7/V8：处方安全与结构化剂量列（缺列时处方接口会返回 50000）
SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'medicine'
  AND ((TABLE_NAME = 'drug'
        AND COLUMN_NAME IN ('strength', 'max_daily_dose', 'max_days', 'allergen', 'antibiotic_level'))
    OR (TABLE_NAME = 'prescription_item'
        AND COLUMN_NAME IN ('single_dose', 'dose_unit', 'frequency_per_day')));
-- 应为 8 行
```

## S2 联调种子数据（可选）

`seed/S2__dev_seed.sql` 用 13800138001（张患者）/ 13800138002（李医生）/ 13800138003（王药师）造一套可直接查询的数据：

| 业务号 | 内容 | 用途 |
|---|---|---|
| `SEED-S2-ORDER-001` | 进行中订单 + 4 条文字消息 | 图文问诊（FE-03） |
| `RXSEED20261207001` | `DRAFT`，2 条明细 | 医生处方草稿（FE-04） |
| `SEED-S2-ORDER-002` / `RXSEED20261207002` | `PENDING_REVIEW`，2 条明细 + 1 条 SUBMIT 流转 | 药师待审队列（FE-05） |
| `SEED-S2-ORDER-003` / `RXSEED20261207003` | `REJECTED`，1 条明细 + SUBMIT/REJECT 流转 | 驳回后修改重提（S3 预置） |

- 脚本可重复执行：订单/处方按业务号判重，明细/流转记录按所属处方判重，消息按订单判重；
- 只用于开发/演示库，生产不要执行；如需清理，按业务号删除，先删 `prescription_flow_record`、`prescription_item` 再删 `prescription`/`consultation_order`。
- 药品明细通过 `drug.code` 取当前名称/规格/单价作为快照，和 V2 药品种子一致。

## S3 联调种子数据（可选）

`seed/S3__review_seed.sql` 独立于 S2 seed（业务号不同，可只跑 S3），覆盖审核通过、驳回、修改重提三种状态迁移：

| 业务号 | 内容 | 用途 |
|---|---|---|
| `SEED-S3-ORDER-001` / `RXSEED20261208001` | `PENDING_REVIEW`，v1，2 条明细 + SUBMIT | 药师待审核队列 |
| `SEED-S3-ORDER-002` / `RXSEED20261208002` | `REJECTED`，v2，1 条明细 + SUBMIT/REJECT | 医生查看驳回原因 |
| `SEED-S3-ORDER-003` / `RXSEED20261208003` | `PENDING_REVIEW`，v3，2 条明细 + SUBMIT/REJECT/RESUBMIT | 驳回后修改重提 |
| `SEED-S3-ORDER-004` / `RXSEED20261208004` | `PENDING_DISPENSING`，v2，2 条明细 + SUBMIT/APPROVE，`valid_until` = 审核通过 +3 天 | 审核通过/待核销（S4 预置） |

- 版本号与迁移次数一致：submit=1、reject=2、resubmit=3、approve=2；
- 流转记录的 `operator_id`：SUBMIT/RESUBMIT 为医生，REJECT/APPROVE 为药师；
- 可重复执行：订单/处方按业务号判重，明细按 `sort_no`、流转按 `action` 判重；
- 清理时先删流转记录与明细，再删处方/订单；V6 的触发器只拦 UPDATE，不拦 DELETE，可直接清理。

## 幂等与升级

1. 所有建表语句使用 `CREATE TABLE IF NOT EXISTS`；
2. 种子数据使用 no-op 的 `ON DUPLICATE KEY UPDATE`（或 `INSERT IGNORE`），重复执行不产生重复行，也不会把已修改的 `status`/价格/在线状态重置回种子值；
3. `V1` 补列、`V5` 换消息索引、`V6` 加 CHECK/触发器时都先查 `information_schema` 或先 `DROP ... IF EXISTS`，重复执行不报 `Duplicate column/key/constraint`；
4. **已执行的脚本不要修改**；结构变更新建 `V5/V6__*.sql`；
5. `CREATE TABLE IF NOT EXISTS` 不会给旧表补列/补索引/补约束，升级必须写显式 `ALTER`（V5、V6 即为旧库补索引/约束的示例）。

## 回滚

- 测试库/演示库：`DROP DATABASE medicine;` 后按上文重建；
- 单 Sprint 回滚：先删子表再删父表，顺序为
  `operation_log` → `prescription_flow_record` → `prescription_item` → `prescription`
  → `consultation_message` → `consultation_order` → `doctor_profile` → `drug` → `department`；
- `sys_user` 是 S0 表，回滚 S1 时不要删，医生账号停用即可；V1 还给 `sys_user` 加了 `last_login_at`、`version` 两列，如需完全回滚 S1，用 `ALTER TABLE sys_user DROP COLUMN ...` 删除（或保留）。
- V5 只改索引，不涉及表/列；如需还原，执行
  `ALTER TABLE consultation_message DROP INDEX idx_message_order_time_id, ADD INDEX idx_message_order_time (order_id, sent_at);`
- V6 只加约束/触发器，不涉及表/列；如需还原，执行
  `ALTER TABLE prescription DROP CHECK chk_prescription_reject_reason, DROP CHECK chk_prescription_valid_until;`
  `DROP TRIGGER IF EXISTS trg_flow_record_no_update;`

## 种子账号

| 手机号 | 姓名 | 角色 | 密码 |
|---|---|---|---|
| 13800138001 | 张患者 | PATIENT | 123456 |
| 13800138002 | 李医生 | DOCTOR | 123456 |
| 13800138003 | 王药师 | PHARMACIST | 123456 |
| 13800138004 | 赵管理员 | ADMIN | 123456 |
| 13800138005 | 王医生 | DOCTOR | 123456 |
| 13800138006 | 刘医生 | DOCTOR | 123456 |

> 全部为虚构演示数据；密码为 BCrypt 摘要，生产环境必须独立盐并强制改密。

## 约定

- 引擎 `InnoDB`、字符集 `utf8mb4`、排序规则 `utf8mb4_unicode_ci`；
- 金额 `DECIMAL(10,2)`，时间 `DATETIME(3)`，枚举存英文 `VARCHAR`；
- 物理外键 + `ON DELETE RESTRICT`，不做级联删除；
- `prescription_flow_record`、`operation_log` 只允许 INSERT；V6 用 `BEFORE UPDATE` 触发器禁止修改流转记录（DELETE 保留给联调数据清理）。
