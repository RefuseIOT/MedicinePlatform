# 数据库初始化与升级

使用 MySQL 8 和 mysql 命令行客户端。在仓库根目录执行下列命令。脚本使用 UTF-8、存储过程、DELIMITER 和触发器，运行账号需要相应权限。后端启动时不会自动应用这些脚本。

[设计说明](../../../../docs/02-design/数据库设计说明书.md) · [字段及约束](../../../../docs/02-design/数据库设计详细清单.md) · [接口](../../../../docs/03-api/API接口规范.md)

## 选择执行范围

- **新库**　从 init 开始，按下表顺序执行到 V11。init 创建并选中 medicine 数据库。脚本序列没有 V3。
- **已有库**　先备份，对照结构及下方验证查询，只补缺失的增量。仅有 sys_user 表时从 V1 开始。V6 会检查历史行，先核实驳回原因及待核销、已核销处方的有效期。V7 和 V10 含演示数据更新，执行前检查脚本影响。
- **容器部署**　Compose 在空 MySQL 数据卷中使用独立的合并脚本。已有卷的升级见[部署说明](../../../../deploy/README.md)。

| 脚本 | 作用 |
|---|---|
| [init.sql](init.sql) | 创建账号表和四角色演示账号 |
| [V1__s1_catalog_consultation.sql](V1__s1_catalog_consultation.sql) | 账号补最近登录时间及版本，创建科室、医生档案和问诊订单 |
| [V2__s2_prescription.sql](V2__s2_prescription.sql) | 药品、消息、处方、明细和流转记录 |
| [V4__s4_operation_log.sql](V4__s4_operation_log.sql) | 操作日志 |
| [V5__s2_message_pagination.sql](V5__s2_message_pagination.sql) | 消息索引改为订单、发送时间、ID |
| [V6__s3_review_guards.sql](V6__s3_review_guards.sql) | 驳回原因长度和有效期约束，流转记录禁止更新 |
| [V7__s4_drug_safety.sql](V7__s4_drug_safety.sql) | 药品安全参数及演示值 |
| [V8__s4_item_dose.sql](V8__s4_item_dose.sql) | 明细单次剂量、单位和每日次数 |
| [V9__s5_doctor_review.sql](V9__s5_doctor_review.sql) | 医生评价及订单唯一约束 |
| [V10__s5_doctor_search.sql](V10__s5_doctor_search.sql) | 医生医院和等级，补充演示医生 |
| [V11__revoked_jwt.sql](V11__revoked_jwt.sql) | 登出令牌标识和到期时间，支持跨进程撤销 |

## 从 V10 升级

先备份，在仓库根目录执行以下命令，再重启新版后端。脚本只创建撤销表和索引，可重复运行。新版不接受缺少账号版本的旧令牌，Web 和小程序需要重新登录。

```sh
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V11__revoked_jwt.sql"
```

## 执行命令

以下使用 mysql 的 source 命令，适用于 PowerShell、cmd 和常见终端。在命令提示时输入数据库密码。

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
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/V11__revoked_jwt.sql"
```

可选的联调数据仅用于开发或演示库。

```bat
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/seed/S2__dev_seed.sql"
mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source src/main/resources/db/seed/S3__review_seed.sql"
```

## 验证结构

在已选择 medicine 的连接中检查下列结果。新库有 12 张表。用户和药品数量会随业务操作变化，不能作为迁移完成的依据。

```sql
USE medicine;
SHOW TABLES;
SHOW INDEX FROM consultation_message;
SHOW TRIGGERS LIKE 'prescription_flow_record';
SHOW CREATE TABLE prescription;
SHOW CREATE TABLE doctor_review;
SHOW CREATE TABLE revoked_jwt;

SELECT table_name, column_name
FROM information_schema.columns
WHERE table_schema = DATABASE() AND (
    (table_name = 'sys_user' AND column_name IN ('last_login_at','version'))
 OR (table_name = 'doctor_profile' AND column_name IN ('hospital','hospital_level'))
 OR (table_name = 'drug' AND column_name IN
    ('strength','dose_unit','max_daily_dose','max_days','allergen','antibiotic_level'))
 OR (table_name = 'prescription_item' AND column_name IN
    ('single_dose','dose_unit','frequency_per_day'))
);
```

- 消息索引 idx_message_order_time_id 包含 order_id、sent_at、id，旧的 idx_message_order_time 已移除。
- 处方具有 chk_prescription_reject_reason 和 chk_prescription_valid_until。前者允许 NULL，非空时长度 10–500。后者要求待核销及已核销处方有效期非空。trg_flow_record_no_update 只拦截流转记录更新。
- 评价表的 uk_review_order 限制每单一评。最后的列检查应返回 13 行。图片文件在后端单独保存。
- 演示库可按[四角色账号](../../../../README.md#演示登录)登录。V1 和 V10 还提供手机号尾号 005 至 011 的医生账号。

## 联调样例

[会话和处方样例](seed/S2__dev_seed.sql)与[审核流转样例](seed/S3__review_seed.sql)按不同业务号组织。对应患者、医生和药师的手机号分别为 13800138001、13800138002、13800138003。样例表描述刚导入时的状态，已有记录经业务操作或过期扫描后可能不同。重复执行种子不等于重置数据。

| 业务号 | 状态 | 数据 |
|---|---|---|
| `SEED-S2-ORDER-001` | `IN_CONSULTATION` | 4 条文字消息，用于图文问诊 |
| `RXSEED20261207001` | `DRAFT` | 2 条明细（阿莫西林、氯雷他定），无流转记录 |
| `SEED-S2-ORDER-002` / `RXSEED20261207002` | `PENDING_REVIEW` | 2 条明细 + 1 条 SUBMIT 流转，用于药师待审队列 |
| `SEED-S2-ORDER-003` / `RXSEED20261207003` | `REJECTED` | 1 条明细 + SUBMIT/REJECT 流转，驳回理由 ≥10 字 |

明细通过 `drug.code` 取名称/规格/单价快照，和 V2 的 5 条药品种子一致。

| 业务号 | 状态 / 版本 | 流转记录 | 用途 |
|---|---|---|---|
| `SEED-S3-ORDER-001` / `RXSEED20261208001` | `PENDING_REVIEW` / v1 | SUBMIT（医生） | 药师待审队列、审核通过/驳回入口 |
| `SEED-S3-ORDER-002` / `RXSEED20261208002` | `REJECTED` / v2 | SUBMIT（医生）→ REJECT（药师，理由 30 字） | 医生查看驳回原因、修改重提 |
| `SEED-S3-ORDER-003` / `RXSEED20261208003` | `PENDING_REVIEW` / v3 | SUBMIT → REJECT → RESUBMIT（医生） | 重提后重新进入待审队列、时间线 |
| `SEED-S3-ORDER-004` / `RXSEED20261208004` | `PENDING_DISPENSING` / v2 | SUBMIT → APPROVE（药师） | 审核通过、`valid_until` = 通过时间 +3 天，可在有效期内核销 |

版本号与迁移次数一致：submit=1、reject=2、resubmit=3、approve=2。重提的处方 `reject_reason` 已清空，历史驳回理由只保留在 `prescription_flow_record.reason`。
