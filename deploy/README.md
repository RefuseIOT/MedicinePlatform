# Docker Compose 部署

Docker Engine 或 Docker Desktop 需要支持 Compose v2。默认使用宿主机 8088 端口，数据库和后端不单独映射端口。微信小程序按[小程序运行说明](../miniprogram/README.md)独立编译。

## 启动

进入 deploy 目录。首次使用时复制 .env.example 为 .env，填写 MYSQL_ROOT_PASSWORD 和至少 32 字节的随机 JWT_SECRET，按需修改 WEB_PORT。不要提交本地 .env 文件。

```sh
docker compose up --build -d
docker compose ps
docker compose logs -f backend
```

MySQL 8 在空数据卷上运行 [db/00-all.sql](db/00-all.sql)，其中含结构、基础账号和两组联调样例。数据库健康后启动 Spring Boot，后端健康后启动 Nginx。打开 [Web](http://localhost:8088) 或[健康检查](http://localhost:8088/api/v1/health)，自定义端口时替换 8088。登录见[演示账号](../README.md#演示登录)。

Nginx 保留 /api/v1 前缀，将 /api/ 请求反代至 backend:8080。小程序在本机模拟器连接此部署时可设置 VITE_API_BASE_URL 为 http://127.0.0.1:8088/api/v1，真机使用设备可访问的地址。

## 数据维护

- mysql-data 存储数据库，backend-storage 挂载到 /app/storage 保存图片。普通 `docker compose down` 保留命名卷。**附加 -v 会同时删除数据库和图片**，仅在确认要彻底重置隔离环境时使用。
- 已有数据卷在重新构建后不会自动运行初始化 SQL。先备份，再按[脚本清单](../src/main/resources/db/README.md)核对缺失版本。可在 deploy 目录将单个增量复制进容器，用容器内 mysql 客户端执行。
- 下面只演示已完成 V10、缺少 V11 时的命令。请在升级后端前执行，确认 revoked_jwt 表已创建。旧令牌需重新登录。

```sh
docker compose cp ../src/main/resources/db/V11__revoked_jwt.sql mysql:/tmp/revoked-jwt.sql
docker compose exec mysql mysql -uroot -p --default-character-set=utf8mb4 medicine -e "source /tmp/revoked-jwt.sql"
```

初始化数据包含公开演示密码，仅适合隔离环境。应用的模拟重置开关默认关闭。
