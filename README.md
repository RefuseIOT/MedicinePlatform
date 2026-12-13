# 云诊方 · 在线问诊与处方流转平台

患者可在 Web 或微信小程序找医生、模拟支付、图文问诊、查看电子处方并评价医生。医生、药师和管理员使用 Web 工作台。两个客户端共用一个 Spring Boot 服务和 MySQL 数据库。请使用虚构演示数据。

[需求与规则](docs/01-requirements/需求规格说明书.md) · [系统设计](docs/02-design/系统设计规格说明书.md) · [需求设计追踪](docs/02-design/需求设计追踪矩阵.md) · [API](docs/03-api/API接口规范.md) · [技术决策](docs/adr) · [部署](deploy/README.md)

## 功能演示

> **全角色截图入口：[患者端 / 医生端 / 药师端 / 管理员端](docs/showcase/README.md)**

| 患者端 | 医生端 | 药师端 | 管理员端 |
|---|---|---|---|
| [![患者端](docs/showcase/患者/找医生.png)](docs/showcase/README.md) | [![医生端](docs/showcase/医生/接诊工作台.png)](docs/showcase/README.md) | [![药师端](docs/showcase/药师/审方队列.png)](docs/showcase/README.md) | [![管理员端](docs/showcase/管理员/统计.png)](docs/showcase/README.md) |

完整流程、状态流转、筛选搜索、退款与审计截图见 **[docs/showcase/README.md](docs/showcase/README.md)**。

## 快速启动

本地开发使用 JDK 21、Maven 3.9.x、MySQL 8 和 npm。两个客户端共用 Node.js 时可选 22.18 及以上的 22.x，或 24.12 及以上。以下命令从仓库根目录开始。也可直接按 [Docker Compose 部署说明](deploy/README.md)启动数据库、后端和 Web。

### 后端运行

1. 按[数据库脚本说明](src/main/resources/db/README.md)初始化或补齐已有数据库。新库需执行到 V11。已有 V10 库请先补 [V11](src/main/resources/db/V11__revoked_jwt.sql)，再启动新版后端。升级前的登录令牌需重新登录。
2. 复制 [application-local.example.yml](application-local.example.yml) 为根目录的 `application-local.yml`，修改数据库连接和后端端口。本地配置不提交。JWT 密钥可用环境变量 `JWT_SECRET` 指定。
3. 运行以下命令，默认端口为 8080。

```sh
mvn spring-boot:run
```

访问[健康检查](http://localhost:8080/api/v1/health)，确认服务和数据库均返回 UP。接口调试见 [Swagger UI](http://localhost:8080/swagger-ui.html)。更换端口后同步调整访问地址。

### Web 前端运行

另开终端执行以下命令，访问 Vite 输出的地址。开发代理读取根目录本地配置中的后端端口，详见 [Web 说明](frontend/README.md)。

```sh
cd frontend
npm ci
npm run dev
```

### 患者微信小程序运行

先完成[数据库初始化和升级](src/main/resources/db/README.md)并启动后端。若后端端口不是 `8080`，将 `miniprogram/.env.example` 复制为 `miniprogram/.env.local`，把 `VITE_API_BASE_URL` 的端口改为后端的 `server.port`。

在仓库根目录打开新终端，使用 Node.js 22.12 或更高版本运行以下命令。

```bash
cd miniprogram
npm ci
npm run dev:mp-weixin
```

编译完成后，用微信开发者工具导入仓库下的 `miniprogram/dist/dev/mp-weixin`。AppID 配置和真机调试见[小程序说明](miniprogram/README.md)。

## 演示登录

使用手机号和密码登录，系统根据账号确定角色。以下初始化账号的密码均为 `123456`，微信小程序仅接受患者账号。

| 患者 | 医生 | 药师 | 管理员 |
|---|---|---|---|
| 13800138001 | 13800138002 | 13800138003 | 13800138004 |

### 模拟重置患者密码

此功能默认关闭。使用隔离的演示库时，可用以下命令启动后端。

```sh
mvn spring-boot:run "-Dspring-boot.run.arguments=--demo.password-reset-enabled=true"
```

Web 和微信小程序登录页会显示“忘记密码？”。输入患者手机号并两次填写新密码即可重置。演示流程跳过手机号归属验证，会实际修改已启用患者账号的密码，两端共用新密码。

## 验证

在仓库根目录运行 `mvn test`。分别在 frontend 和 miniprogram 目录运行 `npm test`。构建命令见各客户端说明。跨角色流程可按[用户故事与验收条件](docs/01-requirements/用户故事与产品Backlog.md)检查。
