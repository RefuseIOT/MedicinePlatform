# 一键部署（Docker Compose）

## 前置

- Docker Desktop / Docker Engine + Compose v2
- 端口 `8088`（可通过 `WEB_PORT` 改）未被占用

## 启动

在 `deploy/` 目录：

```bash
cp .env.example .env
# 修改 .env 里的 MYSQL_ROOT_PASSWORD 和 JWT_SECRET
docker compose up --build -d
```

首次启动会：

1. 启动 MySQL 8.0，执行 `db/00-all.sql`（init + V1～V10 + S2/S3 联调种子）；
2. 构建后端 Jar（Maven + JDK 21）并等 `/api/v1/health` 通过；
3. 构建前端 dist 并用 Nginx 托管，反代 `/api` 到后端。

打开：

```text
http://localhost:8088
```

演示账号（密码均为 `123456`）：

| 角色 | 手机号 |
|---|---|
| 患者 | 13800138001 |
| 医生 | 13800138002 |
| 药师 | 13800138003 |
| 管理员 | 13800138004 |

## 重置演示数据

初始化 SQL 只在 MySQL 数据卷为空时执行。要完全重置：

```bash
docker compose down -v
docker compose up --build -d
```

## 查看状态/日志

```bash
docker compose ps
docker compose logs -f backend
curl http://localhost:8088/api/v1/health
```

## 说明

- MySQL 不映射宿主机 3306，避免和本机 MySQL 冲突；需要连库排障时临时加端口映射。
- 图片存 `backend-storage` 命名卷；重建容器不丢，`down -v` 会清空。
- 生产环境必须替换 `.env` 中的默认密码与 JWT 密钥。
