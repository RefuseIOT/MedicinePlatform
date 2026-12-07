# 智慧医疗平台前端

Vue 3 + Vite + Vue Router + Pinia。前端以仓库中的 Spring Boot 接口、数据库迁移和领域状态机为契约，不使用模拟业务数据。

## 启动

先启动后端，再在本目录执行（后端端口自动读取仓库根目录 `application-local.yml` 的 `server.port`，缺省 `8080`）：

```powershell
npm install
npm run dev
```

Vite 会把 `/api` 代理到后端。需要连接其他地址时可设置 `VITE_API_BASE_URL`。

## 开发账号

数据库初始化脚本提供以下账号，密码均为 `123456`：

| 角色 | 手机号 |
|---|---|
| 患者 | `13800138001` |
| 医生 | `13800138002` |
| 药师 | `13800138003` |
| 管理员 | `13800138004` |

S1 数据库迁移还会添加医生账号 `13800138005`、`13800138006`。

## 数据约定

- JWT 和用户摘要只写入 `sessionStorage`，关闭会话后清除。
- `BIGINT` ID 与 `DECIMAL` 金额始终按字符串处理，避免 JavaScript 精度损失。
- 统一响应体由请求层解包；401 清理会话，其他错误保留业务错误码和 `traceId`。
- 角色值与后端一致：`PATIENT`、`DOCTOR`、`PHARMACIST`、`ADMIN`。

## 检查

```powershell
npm run build
npm run lint:eslint
```

若 Windows 应用控制策略阻止 oxlint 的原生模块，可单独运行 ESLint；这不影响 Vite 构建。
