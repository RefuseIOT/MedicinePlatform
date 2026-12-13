# 云诊方患者微信小程序

使用 uni-app、Vue 3 和 Pinia。患者 Web 端和小程序共用 Spring Boot 的 `/api/v1` 接口、患者账号和 MySQL 数据。已有系统可直接复用，首次搭建按[仓库说明](../README.md)和[数据库脚本说明](../src/main/resources/db/README.md)准备后端。

## 本地运行

准备 Node.js 22.12 或更高版本、npm 和微信开发者工具。先从仓库根目录启动后端，在另一个终端执行以下命令。

```sh
cd miniprogram
npm ci
npm run dev:mp-weixin
```

- 本地接口默认使用 `http://127.0.0.1:8080/api/v1`。如果端口不同，将 `.env.example` 复制为 `.env.local`，把 `VITE_API_BASE_URL` 中的端口改为仓库根目录 `application-local.yml` 的 `server.port`。小程序直接调用后端，地址需要包含 `/api/v1`。
- 在微信开发者工具导入 `miniprogram/dist/dev/mp-weixin`。默认使用游客 AppID，可在模拟器中联调。使用自己的小程序时，在 `.env.local` 填写 `VITE_WEIXIN_APPID`。修改环境变量后重启编译，再导入生成目录。
- 真机调试需配置手机可访问的后端地址。发布前使用自己的 AppID 和 HTTPS 服务，在微信后台配置 request、uploadFile 和 downloadFile 合法域名。
- 本地环境文件、依赖和编译产物由仓库的 Git 忽略规则排除。请只在环境变量里放可公开的客户端配置。

在 `miniprogram` 目录运行 `npm test` 检查请求、身份、订单状态和会话处理。运行 `npm run build:mp-weixin` 生成一次性构建，导入目录为 `dist/build/mp-weixin`。

## 联调流程

如需演示“忘记密码？”，按[模拟重置患者密码](../README.md#模拟重置患者密码)启动后端，重新进入登录页。重置成功后手机号会保留，输入新密码登录即可。

1. 用患者手机号和密码登录，或注册患者账号。在“找医生”按科室或在线状态筛选，查看详情后填写 10–500 字病情描述并下单。
2. 在订单详情用登录密码确认模拟支付。待支付和待接诊订单可以取消，已支付订单取消后查看退款状态。
3. 在医生 Web 工作台接诊。患者从“消息”或问诊详情进入会话，发送文字和图片，检查两端是否同步。单张图片限 5 MB，支持 JPG、PNG 和 WebP。
4. 医生开方并经药师审核后，从问诊详情查看电子处方。药师核销后下拉刷新。问诊结束后会话只读，可以从“我的问诊”提交一次评价。
5. 在“我的”退出登录。小程序只持久化登录令牌，重新启动时通过 `/auth/me` 校验。草稿按订单保存在运行内存中，退出登录时清除。

会话页在前台每 3 秒拉取新消息，切回页面时立即同步。支付使用现有模拟流程。底部导航图标来源及授权见 [NOTICE.txt](NOTICE.txt)。
