# 云诊方 Web 工作台

Vue 3、Vite、Vue Router、Pinia 和 Ant Design Vue 4。页面和角色入口见[前端设计规范](../docs/02-design/前端设计规范.md)。

## 本地运行

先按[仓库说明](../README.md)启动数据库和后端。使用 Node.js 22.18 及以上的 22.x，或 24.12 及以上。在本目录执行以下命令。

```sh
npm ci
npm run dev
```

访问 Vite 输出的地址。开发代理将 /api 请求转发给本机后端，启动时从根目录 application-local.yml 读取 server.port，缺省 8080。直连其他地址时，设置 VITE_API_BASE_URL 为包含 /api/v1 的完整接口前缀，重启开发服务。

## 账号和数据

[演示账号](../README.md#演示登录)按角色进入对应工作区。注册只创建患者，客户端随后自动调用登录。登录状态保存在 sessionStorage，恢复会话时通过 /auth/me 读取用户。医生搜索历史使用 localStorage。请求层解包业务响应，401 时清理登录状态，ID 和金额保留服务端字符串。

## 检查与构建

```sh
npm test
npm run build
npx eslint .
```

构建输出到 dist。项目的 npm run lint 和 npm run lint:eslint 带自动修复参数，执行后需检查差异。
