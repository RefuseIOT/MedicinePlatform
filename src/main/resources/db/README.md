# 数据库脚本使用说明

本目录按 Sprint 增量维护数据库脚本，完整设计见 [`docs/02-design/数据库设计说明书.md`](../../../../docs/02-design/数据库设计说明书.md)。

## 脚本清单

| 顺序 | 脚本 | Sprint | 内容 |
|---:|---|---|---|
| 1 | `init.sql` | S0 | `sys_user` + 四角色种子账号（由 S0 后端骨架引入） |
| 2 | `V1__s1_catalog_consultation.sql` | S1 | `department`、`doctor_profile`、`consultation_order`；`sys_user` 补 `last_login_at/version`；科室/医生种子 |
| 3 | `V2__s2_prescription.sql` | S2 | `drug`、`consultation_message`、`prescription`、`prescription_item`、`prescription_flow_record`；药品种子 |
| 4 | `V4__s4_operation_log.sql` | S4 | `operation_log` |

> V3 不新增主表（S3 只补索引与种子，已并入 V2/V4），因此没有 `V3__*.sql`。

## 执行方式

### 1. 建库

```bat
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS medicine DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
```

### 2. 按顺序执行

```bat
cd /d D:\path\to\MedicinePlatform\src\main\resources\db
mysql -uroot -p --default-character-set=utf8mb4 medicine < init.sql
mysql -uroot -p --default-character-set=utf8mb4 medicine < V1__s1_catalog_consultation.sql
mysql -uroot -p --default-character-set=utf8mb4 medicine < V2__s2_prescription.sql
mysql -uroot -p --default-character-set=utf8mb4 medicine < V4__s4_operation_log.sql
```

PowerShell 不支持 `<` 重定向，请用 `cmd /c` 或在 MySQL 客户端执行 `source`；不要用 `Get-Content | mysql`，避免编码变化。路径含中文时，建议先把脚本复制到 ASCII 路径再执行；命令中的 `--default-character-set=utf8mb4` 用于保证中文种子不乱码。

> V1 使用 `DELIMITER` 与存储过程补列，这是 mysql 命令行客户端语法；JDBC/Flyway 不能直接执行该脚本。本项目未接 Flyway，请按上面的 mysql CLI 方式执行。

### 3. 验证

```sql
-- 10 张表（干净库；只统计本项目表，避免旧库其他表干扰）
SELECT COUNT(*) FROM information_schema.tables
WHERE table_schema = 'medicine'
  AND table_name IN ('sys_user', 'department', 'doctor_profile', 'consultation_order',
                     'consultation_message', 'drug', 'prescription', 'prescription_item',
                     'prescription_flow_record', 'operation_log');
-- 应为 10

-- 处方 6 状态、订单 5 状态
SELECT status, COUNT(*) FROM prescription GROUP BY status;
SELECT status, COUNT(*) FROM consultation_order GROUP BY status;

-- 种子数据
SELECT COUNT(*) FROM sys_user;        -- 6
SELECT COUNT(*) FROM department;      -- 6
SELECT COUNT(*) FROM doctor_profile;  -- 3
SELECT COUNT(*) FROM drug;            -- 5
```

## 幂等与升级

1. 所有建表语句使用 `CREATE TABLE IF NOT EXISTS`；
2. 种子数据使用 no-op 的 `ON DUPLICATE KEY UPDATE`（或 `INSERT IGNORE`），重复执行不产生重复行，也不会把已修改的 `status`/价格/在线状态重置回种子值；
3. `V1` 给 `sys_user` 补列时使用 `sp_add_column_if_missing` 存储过程，重复执行不报 `Duplicate column`；
4. **已执行的脚本不要修改**；结构变更新建 `V5__*.sql`；
5. `CREATE TABLE IF NOT EXISTS` 不会给旧表补列，升级必须写显式 `ALTER`。

## 回滚

- 测试库/演示库：`DROP DATABASE medicine;` 后按上文重建；
- 单 Sprint 回滚：先删子表再删父表，顺序为
  `operation_log` → `prescription_flow_record` → `prescription_item` → `prescription`
  → `consultation_message` → `consultation_order` → `doctor_profile` → `drug` → `department`；
- `sys_user` 是 S0 表，回滚 S1 时不要删，医生账号停用即可；V1 还给 `sys_user` 加了 `last_login_at`、`version` 两列，如需完全回滚 S1，用 `ALTER TABLE sys_user DROP COLUMN ...` 删除（或保留）。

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
- `prescription_flow_record`、`operation_log` 只允许 INSERT。
