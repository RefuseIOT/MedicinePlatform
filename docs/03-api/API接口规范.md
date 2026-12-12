# MedicinePlatform API 接口规范

版本：v1.0；服务基址：`/api/v1`；时区：`Asia/Shanghai`。

## 1 总则

### 1.1 协议与数据类型

- 使用 HTTPS（开发环境可 HTTP）和 UTF-8 JSON；上传使用 `multipart/form-data`。
- ID、`Long`、金额 `BigDecimal` 均以 JSON 字符串传输；时间使用带时区 ISO 8601。
- 枚举使用稳定英文编码；角色统一为 `PATIENT/DOCTOR/PHARMACIST/ADMIN`。
- 角色不符、资源归属不符一律按 403 处理（ADR-012），提示语统一为「无权访问或资源不存在」，
  不区分「别人的」与「不存在」；归属条件直接进 SQL，不先查全量再比较。
  药师、管理员等本身有全量可见性的角色，查不到才是真正的 404。状态/并发冲突按 409 处理。

### 1.2 分页

请求参数为 `page`（从 1 开始）和 `size`（默认 20，最大 100）。

```json
{"items":[],"page":1,"size":20,"total":0}
```

### 1.3 并发与幂等

状态迁移请求携带 `version`。后端使用 `WHERE id=? AND status=? AND version=?` 条件更新；影响行数为 0 返回 40902（版本冲突）。支付、提交、审方、核销接口以当前状态作为幂等保护，不自动重试写操作。

## 2 认证

除注册、登录和健康检查外，所有接口要求：

```http
Authorization: Bearer <JWT>
```

JWT 采用 HS256，有效期 2 小时。认证过滤器解析用户 ID、角色和 token 版本；接口层校验角色，应用层校验资源归属，领域层校验状态。

## 3 错误码

错误响应仍使用统一响应结构。前端处理原则：401 清理登录态；403 跳无权限页；404 显示资源不可用；409 保留输入并刷新数据。

| code | HTTP | 含义 |
|---:|---:|---|
| 40001 | 400 | 参数校验失败 |
| 40002 | 400 | 格式或枚举非法 |
| 40003 | 400 | 支付确认密码错误 |
| 40101 | 401 | token 缺失、失效或过期 |
| 40102 | 401 | 登录凭据错误 |
| 40301 | 403 | 角色不符或归属不符，统一提示「无权访问或资源不存在」 |
| 40401 | 404 | 有权范围内资源不存在 |
| 40901 | 409 | 当前状态不允许操作 |
| 40902 | 409 | 乐观锁版本冲突 |
| 40903 | 409 | 重复操作，已处理过 |
| 40904 | 409 | 手机号已注册 |
| 40905 | 409 | 药品编码已存在 |
| 42901 | 429 | 操作过于频繁 |
| 50000 | 500 | 系统内部错误 |

## 3.1 健康检查

`GET /api/v1/health`：匿名可访问；数据库可用返回 200 `{"status":"UP","database":"UP"}`，数据库不可用返回 503。供 Docker Compose / Nginx 健康检查使用。

## 4 认证接口

| 编号 | 方法与路径 | 权限 | 请求 | 响应/说明 |
|---|---|---|---|---|
| 4.1 | `POST /auth/register` | 匿名 | phone、password、name | 患者账号摘要；手机号重复 40902 |
| 4.2 | `POST /auth/login` | 匿名 | phone、password | token、expiresIn、user |
| 4.3 | `GET /auth/me` | 已登录 | - | 当前用户摘要，不返回密码字段 |
| 4.4 | `POST /auth/logout` | 已登录 | - | 204；客户端必须删除 token 与缓存 |

### 4.4 注销

本期采用无状态 JWT，不维护服务端黑名单。注销成功返回 204，客户端必须立即删除 token、用户信息和权限缓存并跳转登录页。账号禁用或密码重置后的即时失效由后续 `token_version` 机制实现。

登录成功示例：

```json
{"code":0,"message":"success","data":{"token":"...","expiresIn":7200,"user":{"id":"1001","phone":"13800138001","name":"患者甲","role":"PATIENT","status":"ENABLED"}},"traceId":"9f25d11be5b84c1a"}
```

## 5 基础数据

### 5.1 科室

`GET /departments`：已登录用户可访问，返回 `[{id,name,sortNo}]`，按 `sortNo,id` 排序。

### 5.2 医生

`GET /doctors?departmentId=&keyword=&title=&online=&hospitalLevel=&sort=&page=&size=`：返回医生姓名、科室、职称、擅长、医院、医院等级、问诊价、在线状态与评分汇总字段。问诊价为字符串。

- `keyword`：姓名/擅长/科室/医院模糊搜索；
- `title`：职称精确筛选（主任医师/副主任医师/主治医师）；
- `online`：`true/false`；
- `hospitalLevel`：医院等级（三甲/三乙/互联网医院）；
- `sort`：`comprehensive`（默认）/`ratingDesc`/`priceAsc`/`priceDesc`。

`GET /doctors/{id}`：医生详情，返回姓名、科室、职称、擅长、简介、医院、医院等级、问诊价、在线状态、平均分与评价数；停用医生返回 40401。

### 5.3 药品

| 方法与路径 | 权限 | 说明 |
|---|---|---|
| `GET /drugs?keyword=&status=&page=&size=` | DOCTOR/PHARMACIST/ADMIN | 搜索药品；`status` 取 ENABLED/DISABLED |
| `POST /drugs` | PHARMACIST/ADMIN | 新增药品 |
| `PUT /drugs/{id}` | PHARMACIST/ADMIN | 修改名称、规格和处方药标记，带 version |
| `PATCH /drugs/{id}/status` | PHARMACIST/ADMIN | 启用/停用；历史快照不变 |
| `PATCH /drugs/{id}/price` | PHARMACIST/ADMIN | 调价，带 version |
| `GET /drugs/{id}/safety` | PHARMACIST/ADMIN | 机器预审用安全参数（剂量/疗程上限、成分标记、抗菌药分级），含 version |
| `PATCH /drugs/{id}/safety` | PHARMACIST/ADMIN | 维护安全参数，带 version；旧版本 40902 |

## 6 问诊订单

| 编号 | 方法与路径 | 权限 | 说明 | 主要错误 |
|---|---|---|---|---|
| 6.1 | `POST /consultation-orders` | PATIENT | 创建待支付订单 | 40001、40401 |
| 6.2 | `GET /consultation-orders` | PATIENT | 本人订单分页 | - |
| 6.3 | `GET /consultation-orders/{id}` | 参与者/ADMIN | 订单详情 | 40301（非参与者）、40401（管理员查不到） |
| 6.4 | `POST /consultation-orders/{id}/pay` | 所属 PATIENT | 密码确认支付 | 40003、40301、40901/3 |
| 6.5 | `POST /consultation-orders/{id}/accept` | 指定 DOCTOR | 接诊 | 40301、40901/3 |
| 6.6 | `POST /consultation-orders/{id}/refuse` | 指定 DOCTOR | 拒诊，reason 必填 | 40001、40901/3 |
| 6.7 | `POST /consultation-orders/{id}/cancel` | 所属 PATIENT | 待支付/待接诊取消 | 40901/3 |
| 6.8 | `POST /consultation-orders/{id}/end` | 指定 DOCTOR | 结束问诊；存在待提交、待审核或已驳回处方时拒绝。没有未决处方时，未过期的待核销或已核销处方与 `noPrescription=true` 必须二选一 | 40001、40901/2 |
| 6.8a | `GET /consultation-orders/{id}/prescription-completion-status` | 指定 DOCTOR | 返回一张可用处方 `usablePrescription`（可为 `null`）和整单未决处方 `blockingPrescriptions`，摘要含 `id`、`status`、`rejectReason`、`dispensedAt` | 40301 |
| 6.10a | `GET /consultation-orders/refunds?status=&keyword=&page=&size=` | ADMIN | 已取消订单分页，按退款状态及订单号、患者、医生、取消原因检索 | 40301 |
| 6.10b | `GET /consultation-orders/refunds/summary` | ADMIN | 全部已取消订单的 pending、refunded、none 笔数及 pendingAmount 金额 | 40301 |
| 6.10 | `POST /consultation-orders/{id}/refund` | ADMIN | 退款登记：待退款 → 已退款 | 40301、40401、40901 |

创建请求：

```json
{"doctorId":"1002","illnessDescription":"头痛两天，伴轻微发热。"}
```

结束请求为 `{"noPrescription":false,"version":3}`。存在处方时不要求已核销；无处方时必须明确 `noPrescription=true`。

## 7 会话消息

| 方法与路径 | 权限 | 说明 |
|---|---|---|
| `GET /consultation-orders/{id}/messages?page=&size=` | 订单双方 | 分页获取消息，按 sentAt、id 升序；结束后仍可读 |
| `GET /consultation-orders/{id}/messages/window?cursor=&forward=&size=` | 订单双方 | 返回按发送时间、ID 升序的消息数组，每次最多 100 条。默认取最新一批；传入消息 ID 时取该条之前的消息，forward=true 时取之后的消息，均不含游标本身。 |
| `POST /consultation-orders/{id}/messages` | 订单双方 | 仅问诊中发送文字/图片消息；病情描述通过订单详情查看；文字含手机号/微信号/QQ/外链返回 40002 |
| `POST /consultation-orders/{id}/messages/images` | 订单双方 | multipart 上传 jpg/png/webp，最大 5 MB；返回 `{"imagePath":"<uuid>.png"}` |
| `GET /consultation-orders/{id}/messages/images/{fileName}` | 订单双方 | 鉴权读取图片；非参与者 403 |

服务端生成 UUID 文件名并按文件头校验真实图片类型（不信任客户端 Content-Type），禁止客户端路径参与文件系统拼接。

## 8 处方

| 编号 | 方法与路径 | 权限 | 状态约束 | 说明 |
|---|---|---|---|---|
| 8.1 | `POST /consultation-orders/{id}/prescriptions` | 所属 DOCTOR | 订单问诊中 | 创建 DRAFT，允许 0～5 条明细 |
| 8.2 | `PUT /prescriptions/{id}` | 开方 DOCTOR | DRAFT/REJECTED | 编辑诊断与 0～5 条明细 |
| 8.3 | `POST /prescriptions/{id}/submit` | 开方 DOCTOR | DRAFT/REJECTED | T1 提交或 T5 重提，要求诊断和 1～5 条有效明细 |
| 8.4 | `POST /prescriptions/{id}/withdraw` | 开方 DOCTOR | PENDING_REVIEW | T2 撤回 |
| 8.5 | `POST /prescriptions/{id}/approve` | PHARMACIST | PENDING_REVIEW | T3 通过，有效期 +3 天；命中机器预审红线（RED）时必须带 `comment` 放行理由（≥5 字），否则 40001 |
| 8.6 | `POST /prescriptions/{id}/reject` | PHARMACIST | PENDING_REVIEW | T4 驳回，理由 ≥10 字 |
| 8.7 | `POST /prescriptions/{id}/cancel` | 开方 DOCTOR | DRAFT/REJECTED | T6/T7 作废，理由 2～255 字 |
| 8.8 | `POST /prescriptions/{id}/dispense` | PHARMACIST | PENDING_DISPENSING 且未过期 | T8 核销；已核销重复提交返回首次结果（幂等），可带 `voucherNo` 记入审计 |
| 8.9 | `GET /prescriptions/{id}` | 相关四角色 | - | 详情、明细、版本。药师查看详情时额外返回患者手机号后四位 `patientPhoneSuffix` |
| 8.10 | `GET /prescriptions/{id}/timeline` | 相关四角色 | - | 按时间展示流转记录 |
| 8.11 | `GET /prescriptions/{id}/risks` | 相关四角色 | - | 机器预审风险项（规则码、级别、依据） |
| 8.12 | `GET /pharmacy/prescriptions?status=&page=&size=` | PHARMACIST/ADMIN | - | 待审/待核销队列；药师限三个工作状态，管理员可查任意状态 |
| 8.13 | `GET /consultation-orders/{orderId}/prescriptions` | 患者/开方 DOCTOR | - | 按订单查最近一张处方，用于问诊结束后的电子处方 |
| 8.14 | `GET /prescriptions?patientName=&status=&orderId=&page=&size=` | 开方 DOCTOR | - | 医生本人处方列表，支持按患者姓名/状态/订单筛选；更新时间倒序，替代「只能记住处方 ID」的查询方式 |

> 「驳回后重提」没有独立接口：医生先 `PUT /prescriptions/{id}`（REJECTED 可编辑，带 version），再 `POST /prescriptions/{id}/submit`。

处方写请求均携带 `version`。药品名称、规格和单价在明细中保存快照；药品后续调整不改变历史处方。

结构化剂量换算：明细的 `singleDose + doseUnit + frequencyPerDay + days` 会按药品 `strength / dose_unit` 折算成最小单位数作为 `quantity`（例如 0.25 g/粒的药品：0.5 g = 500 mg = 2 粒），总额按「单价 × 最小单位数」计算。医生在克/毫克/粒之间切换单位时，等价剂量的总量与金额保持一致；缺少可换算的含量、单位不兼容或结构化字段不完整时保留手填数量。

## 9 管理

| 方法与路径 | 权限 | 说明 |
|---|---|---|
| `GET /admin/users?page=&size=` | ADMIN | 账号分页 |
| `POST /admin/users` | ADMIN | 创建医生/药师账号；医生同时创建档案 |
| `PATCH /admin/users/{id}/status` | ADMIN | 启停账号，不能停用自己 |
| `POST /admin/users/{id}/reset-password` | ADMIN | 重置密码并使旧 token 失效 |
| `GET /pharmacy/prescriptions?status=` | ADMIN | 处方监管：管理员可查任意状态（与药师队列同一接口） |

## 10 统计与日志

`GET /admin/stats/overview?from=&to=` 返回订单量、处方量、各状态分布、驳回率和核销率。驳回率=`驳回次数/审方总次数`，核销率=`已核销处方数/审核通过处方数`；日期缺省为最近 30 天。

`GET /admin/audit-logs?action=&actorRole=&from=&to=&page=&size=` 返回操作审计分页（按 createdAt 倒序，detail 为 JSON）；不得返回密码、token 或完整聊天内容。

## 11 医生评价

| 方法与路径 | 权限 | 说明 |
|---|---|---|
| `POST /consultation-orders/{id}/review` | 所属 PATIENT | 仅 `COMPLETED` 订单；一单一评；rating 1～5；dimensions 可选；tags≤5；comment≤500；anonymous 可选 |
| `GET /consultation-orders/{id}/review` | 患者本人/订单医生/ADMIN | 隐藏评价只有管理员可见；未评价返回 40401 |
| `GET /doctors/{id}/reviews?page=&size=` | 已登录 | 只返回 VISIBLE，按时间倒序 |
| `GET /doctors/{id}/rating` | 已登录 | 平均分（两位小数）与可见评价数 |
| `PATCH /admin/reviews/{id}/status` | ADMIN | `VISIBLE`/`HIDDEN`，不物理删除，写审计 |

评价分类键：`patience`（耐心亲和）、`clarity`（解答易懂）、`professionalism`（方案专业）、
`medicationGuidance`（用药指导）、`purchaseConvenience`（购药便捷）、`helpfulness`（建议有帮助）、
`efficacy`（疗效）。分类值 1～5，可为空。

## 附录 A OpenAPI

机器可读契约见同目录 `openapi.yaml`。实现阶段由 springdoc 生成后与本文校对；本文用于解释权限、状态守卫和业务语义，OpenAPI 用于联调和前端类型生成。
