# 云诊方 API 接口规范

## 1 请求和响应

### 1.1 地址

所有业务路径使用 `/api/v1` 前缀，表中省略前缀。服务启动后可通过 `/swagger-ui.html` 检查请求模型。状态枚举和动作见[领域模型](../02-design/领域模型设计说明书.md)，业务边界见[需求规则](../01-requirements/需求规格说明书.md)。

### 1.2 调用方式与分页

- 除匿名接口外发送 `Authorization: Bearer <token>`。表中“患、医、药、管”分别代表 PATIENT、DOCTOR、PHARMACIST、ADMIN。“全部”指四种已登录角色。访问范围取路径授权与服务校验的交集。
- 默认使用 JSON。成功通常为 HTTP 200，表中注明其他状态。响应为 `{code, message, data, traceId}`，成功 code 为 0，Void 表示 data 为 null。HTTP 204 没有响应体。健康检查与图片文件直接返回。
- 路径参数置于花括号中。查询参数用等号给出默认值，问号表示可选。请求体按下方同名类型传对象。PageResponse 含 items、page、size、total，页码从 1 开始，每页通常为 1–100，total 为整数。
- 类型沿用服务端名称。响应的 Long、long 和 BigDecimal 为 JSON 字符串，包括 ID、金额、长整型计数和比率。Integer、int 为数字。LocalDateTime 表示服务端本地日期时间。枚举传大写名称。
- 修改时使用最近读取的 version。冲突时重新查询确认，不要直接递增旧版本后重发。

## 2 请求模型

表中请求体列对应下文的请求类型。对象传字段本身，不增加类型名包装。创建处方时 items 使用明细对象数组。时间区间和页码通过查询串传入。

## 3 状态与失败

请求失败优先检查 HTTP 状态、业务码和提示。401 需要重新登录，403 检查角色和归属。409 后先读取最新状态。错误码及请求示例见文末。

## 4 认证和健康检查

### 4.1 身份接口

| 方法及路径 | 身份 | 查询参数或请求体 | 成功结果 | 约束 |
|---|---|---|---|---|
| `GET /health` | 匿名 | — | `{status, database}` | 直接返回 status 和 database，数据库不可用时 503 |
| `POST /auth/login` | 匿名 | `LoginRequest` | `LoginResponse` | 校验手机号和密码，角色来自账号 |
| `GET /auth/me` | 全部 | — | `UserVO` | 当前用户，手机号脱敏 |
| `POST /auth/register` | 匿名 | `RegisterRequest` | `201 UserVO` | 注册为患者，重复手机号 40904 |
| `GET /auth/forgot-password` | 匿名 | — | `Boolean` | 返回演示开关，默认 false |
| `POST /auth/forgot-password` | 匿名 | `ForgotPasswordRequest` | `Void` | 仅启用患者，改写密码并记录审计 |
| `POST /auth/logout` | 全部 | — | `204 无响应体` | 服务端撤销当前令牌，客户端清理会话 |

### 4.2 注册和登录

注册后单独调用登录接口取得令牌。用户资料通过 phoneMasked 提供脱敏号码。

### 4.3 模拟重置

读取开关和提交新密码使用相同路径的 GET 和 POST。仅在隔离演示环境开启。

### 4.4 退出与会话

退出成功返回 204。其他独立登录不受影响。已撤销的令牌再次调用受保护接口会收到 40101。若网络中断、退出请求未送达，仅清理本地凭据不能保证服务端已撤销。

### 4.5 账号管理

| 方法及路径 | 身份 | 查询参数或请求体 | 成功结果 | 约束 |
|---|---|---|---|---|
| `GET /admin/users` | 管 | `role?,status?,keyword?,page=1,size=20` | `PageResponse<UserVO>` | 账号查询，手机号脱敏 |
| `POST /admin/users` | 管 | `AdminUserCreateRequest` | `201 UserVO` | 新建医生、药师或管理员 |
| `PATCH /admin/users/{id}/status` | 管 | `AdminUserStatusRequest` | `Void` | ACTIVE 或 DISABLED，不可停用自己 |
| `POST /admin/users/{id}/reset-password` | 管 | `AdminResetPasswordRequest` | `204 无响应体` | 管理员重置，独立于演示开关 |

## 5 业务接口

### 5.1 科室和医生

| 方法及路径 | 身份 | 查询参数或请求体 | 成功结果 | 约束 |
|---|---|---|---|---|
| `GET /departments` | 全部 | — | `List<Department>` | 科室目录 |
| `GET /doctors` | 全部 | `departmentId?,keyword?,title?,online?,hospitalLevel?,sort=comprehensive,page=1,size=20` | `PageResponse<Doctor>` | 姓名、擅长、科室、医院搜索和排序 |
| `GET /doctors/{doctorId}` | 全部 | — | `DoctorDetail` | 医生资料和评分，医生不可用时 404 |

### 5.2 订单与退款

| 方法及路径 | 身份 | 查询参数或请求体 | 成功结果 | 约束 |
|---|---|---|---|---|
| `GET /consultation-orders` | 患医管 | `status?,page=1,size=20` | `PageResponse<ConsultationOrderVO>` | 患者本人、指派医生或管理员全量 |
| `GET /consultation-orders/{id}` | 患医管 | — | `ConsultationOrderVO` | 按当前身份限定访问 |
| `POST /consultation-orders` | 患 | `CreateConsultationOrderRequest` | `ConsultationOrderVO` | 校验医生在线、启用和角色，保存价格快照。同一医患已存在待支付、待接诊或问诊中订单时返回 40903 |
| `POST /consultation-orders/{id}/pay` | 患 | `PayOrderRequest` | `ConsultationOrderVO` | 本人待支付订单，校验登录密码 |
| `POST /consultation-orders/{id}/accept` | 医 | `AcceptOrderRequest` | `ConsultationOrderVO` | 本人待接诊订单 |
| `POST /consultation-orders/{id}/refuse` | 医 | `RejectOrderRequest` | `ConsultationOrderVO` | 拒诊并进入待退款 |
| `GET /consultation-orders/{id}/prescription-completion-status` | 医 | — | `PrescriptionCompletionStatus` | 查询可用和阻塞处方 |
| `POST /consultation-orders/{id}/end` | 医 | `EndOrderRequest` | `ConsultationOrderVO` | 重新检查结束条件 |
| `POST /consultation-orders/{id}/cancel` | 患 | `CancelOrderRequest` | `ConsultationOrderVO` | 仅待支付或待接诊 |
| `POST /consultation-orders/{id}/refund` | 管 | `RefundOrderRequest` | `ConsultationOrderVO` | 已取消且待退款，登记已退款 |
| `GET /consultation-orders/refunds` | 管 | `status=PENDING,keyword=,page=1,size=10` | `PageResponse<ConsultationOrderVO>` | 仅查已取消订单，按退款状态和关键词筛选。此处 NONE 表示未支付取消 |
| `GET /consultation-orders/refunds/summary` | 管 | — | `RefundSummary` | 退款分布和待退款金额 |

### 5.3 药品

| 方法及路径 | 身份 | 查询参数或请求体 | 成功结果 | 约束 |
|---|---|---|---|---|
| `GET /drugs` | 医药管 | `keyword?,status?,page=1,size=20` | `PageResponse<DrugVO>` | 药品列表及状态过滤 |
| `POST /drugs` | 药管 | `CreateDrugRequest` | `201 DrugVO` | 编码为空时生成，重复编码 40905 |
| `PUT /drugs/{id}` | 药管 | `UpdateDrugRequest` | `DrugVO` | 修改名称、规格及处方药标记 |
| `PATCH /drugs/{id}/status` | 药管 | `ChangeDrugStatusRequest` | `DrugVO` | ENABLED 或 DISABLED |
| `PATCH /drugs/{id}/price` | 药管 | `ChangeDrugPriceRequest` | `DrugVO` | 单独调整单价 |
| `GET /drugs/{id}/safety` | 药管 | — | `DrugSafety` | 读取安全参数 |
| `PATCH /drugs/{id}/safety` | 药管 | `UpdateDrugSafetyRequest` | `DrugSafety` | 按版本写入安全参数 |

### 5.4 处方和药师队列

| 方法及路径 | 身份 | 查询参数或请求体 | 成功结果 | 约束 |
|---|---|---|---|---|
| `GET /pharmacy/prescriptions` | 药管 | `status?,page=1,size=20` | `PageResponse<PrescriptionVO>` | 默认待审核，药师另可选待核销或已驳回，管理员可指定任一状态 |
| `POST /consultation-orders/{orderId}/prescriptions` | 医 | `CreatePrescriptionRequest` | `PrescriptionVO` | 本人问诊中订单，新建草稿 |
| `PUT /prescriptions/{id}` | 医 | `UpdatePrescriptionRequest` | `PrescriptionVO` | 本人草稿或已驳回，替换明细 |
| `GET /prescriptions` | 医 | `status?,patientName?,orderId?,page=1,size=20` | `PageResponse<PrescriptionVO>` | 本人处方，按患者姓名、状态或订单筛选 |
| `GET /prescriptions/{id}` | 全部 | — | `PrescriptionVO` | 患者和医生检查归属 |
| `POST /prescriptions/{id}/submit` | 医 | `SubmitPrescriptionRequest` | `PrescriptionVO` | 草稿提交或驳回重提 |
| `POST /prescriptions/{id}/withdraw` | 医 | `SubmitPrescriptionRequest` | `PrescriptionVO` | 待审核撤回至草稿 |
| `POST /prescriptions/{id}/cancel` | 医 | `CancelPrescriptionRequest` | `PrescriptionVO` | 草稿作废或驳回后废弃 |
| `POST /prescriptions/{id}/approve` | 药 | `ApprovePrescriptionRequest` | `PrescriptionVO` | 待审核，红色风险须说明依据 |
| `GET /prescriptions/{id}/risks` | 全部 | — | `List<PrescriptionRisk>` | 按处方详情权限实时计算 |
| `POST /prescriptions/{id}/reject` | 药 | `RejectPrescriptionRequest` | `PrescriptionVO` | 仅待审核，填写理由 |
| `POST /prescriptions/{id}/dispense` | 药 | `DispensePrescriptionRequest` | `PrescriptionVO` | 有效期内核销，已核销返回已有结果 |
| `GET /consultation-orders/{orderId}/prescriptions` | 患医 | — | `PrescriptionVO` | 订单下最近一张，患者须满足可见状态 |
| `GET /prescriptions/{id}/timeline` | 全部 | — | `List<PrescriptionFlowRecordVO>` | 按处方详情权限，按时间升序 |

### 5.5 消息与图片

| 方法及路径 | 身份 | 查询参数或请求体 | 成功结果 | 约束 |
|---|---|---|---|---|
| `GET /consultation-orders/{orderId}/messages` | 患医 | `page=1,size=50` | `PageResponse<MessageVO>` | 订单参与人分页读取 |
| `GET /consultation-orders/{orderId}/messages/window` | 患医 | `cursor?,forward=false,size=50` | `List<MessageVO>` | cursor 为消息 ID，默认取较早窗口 |
| `POST /consultation-orders/{orderId}/messages/images` | 患医 | `file` | `{imagePath}` | 问诊中，multipart/form-data 的 file 字段 |
| `GET /consultation-orders/{orderId}/messages/images/{fileName}` | 患医 | — | `图片文件` | 参与者鉴权后返回图片 |
| `POST /consultation-orders/{orderId}/messages` | 患医 | `CreateMessageRequest` | `MessageVO` | 问诊中发送文字或图片 |

### 5.6 医生评价

| 方法及路径 | 身份 | 查询参数或请求体 | 成功结果 | 约束 |
|---|---|---|---|---|
| `POST /consultation-orders/{orderId}/review` | 患 | `CreateReviewRequest` | `201 DoctorReviewVO` | 本人已完成订单，一单一评 |
| `GET /consultation-orders/{orderId}/review` | 患医管 | — | `DoctorReviewVO` | 订单归属，隐藏记录仅管理员可见 |
| `GET /doctors/{doctorId}/reviews` | 全部 | `page=1,size=20` | `PageResponse<DoctorReviewVO>` | 仅可见评价，时间倒序 |
| `GET /doctors/{doctorId}/rating` | 全部 | — | `DoctorRatingVO` | 可见评价平均分和数量 |
| `PATCH /admin/reviews/{id}/status` | 管 | `UpdateReviewStatusRequest` | `DoctorReviewVO` | VISIBLE 或 HIDDEN，保留记录 |

### 5.7 统计与审计

| 方法及路径 | 身份 | 查询参数或请求体 | 成功结果 | 约束 |
|---|---|---|---|---|
| `GET /admin/stats/overview` | 管 | `from?,to?` | `StatsOverview` | 创建日期区间，汇总数量与比率 |
| `GET /admin/audit-logs` | 管 | `action?,actorRole?,from?,to?,page=1,size=20` | `PageResponse<OperationLogVO>` | 按动作、角色和日期分页 |

## 6 请求体字段

问号标记未声明非空校验的字段。条件必填、长度和业务范围见下节。数组中的处方明细使用 PrescriptionItemRequest。

| 类型 | 字段 |
|---|---|
| AcceptOrderRequest | `Integer version` |
| AdminResetPasswordRequest | `String newPassword` |
| AdminUserCreateRequest | `String phone, String password, String name, Role role, Long departmentId?, String title?, String specialty?, BigDecimal consultationFee?, String introduction?, Boolean online?` |
| AdminUserStatusRequest | `UserStatus status` |
| ApprovePrescriptionRequest | `Integer version, String comment?` |
| CancelOrderRequest | `String reason?, Integer version` |
| CancelPrescriptionRequest | `Integer version, String reason` |
| ChangeDrugPriceRequest | `BigDecimal unitPrice, Integer version` |
| ChangeDrugStatusRequest | `DrugStatus status, Integer version` |
| CreateConsultationOrderRequest | `Long doctorId, String illnessDescription` |
| CreateDrugRequest | `String code?, String name, String specification, BigDecimal unitPrice, Boolean prescriptionRequired` |
| CreateMessageRequest | `MessageType messageType, String content?, String imagePath?` |
| CreatePrescriptionRequest | `String diagnosis?, List<PrescriptionItemRequest> items` |
| CreateReviewRequest | `Integer rating, Map<String,Integer> dimensions?, List<String> tags?, String comment?, Boolean anonymous?` |
| DispensePrescriptionRequest | `Integer version, String voucherNo?` |
| EndOrderRequest | `Boolean noPrescription, Integer version` |
| ForgotPasswordRequest | `String phone, String newPassword, String confirmPassword` |
| LoginRequest | `String phone, String password` |
| PayOrderRequest | `String password, Integer version` |
| PrescriptionItemRequest | `Long drugId, Integer quantity, String dosage, Integer days, BigDecimal singleDose?, String doseUnit?, Integer frequencyPerDay?` |
| RefundOrderRequest | `Integer version` |
| RegisterRequest | `String phone, String password, String name` |
| RejectOrderRequest | `Integer version, String reason` |
| RejectPrescriptionRequest | `Integer version, String reason` |
| SubmitPrescriptionRequest | `Integer version` |
| UpdateDrugRequest | `String name, String specification, Boolean prescriptionRequired, Integer version` |
| UpdateDrugSafetyRequest | `Integer version, BigDecimal strength?, String doseUnit?, BigDecimal maxDailyDose?, Integer maxDays?, String allergen?, String antibioticLevel?` |
| UpdatePrescriptionRequest | `String diagnosis?, Integer version, List<PrescriptionItemRequest> items` |
| UpdateReviewStatusRequest | `ReviewStatus status` |

## 7 关键校验与调用顺序

### 账号

- 注册和管理员开户使用 11 位手机号，首位为 1、第二位为 3–9，姓名非空且最多 50 字，密码 6–64 位。医生还需 departmentId、title、specialty、consultationFee，online 省略时为 false。注册返回 UserVO，客户端接着调用登录。登录返回 expiresIn，单位为秒。
- 忘记密码入口先 GET 查询开关。POST 提交 phone、newPassword、confirmPassword，新密码 6–64 位且两次一致。关闭或账号不适用返回 403，输入不一致为 400，成功返回 200 和空 data。此操作真实修改密码，未核验号码持有人，限隔离演示。管理员重置只传 newPassword。
- 管理员重置、患者自助重置和账号状态变更均使该账号的原有 JWT 失效，重新启用也不会恢复旧令牌。Web 和小程序访问 401 后需要恢复登录。

### 订单、消息与评价

- 医生排序支持 comprehensive、priceAsc、priceDesc 和 ratingDesc，其余回落综合排序。病情描述 10–500 字。支付需要登录密码。拒诊理由去除首尾空格后为 5–255 字，订单与审计记录同一份理由，患者取消原因可空且最多 255 字。结束问诊先获取完成情况，有阻塞处方时不能结束。
- 退款状态有 NONE、PENDING、REFUNDED。退款登记只提交版本，唯一作用是记录待退款订单已处理。退款金额取订单快照。
- 加载消息窗口不传 cursor 且 forward=false 时取最近一批。向前翻页传最旧消息 ID，增量拉取传最新消息 ID 并设 forward=true。窗口按时间正序返回，同一时间按 ID 排序。
- TEXT 使用 content，长度 1–1000。IMAGE 先上传单个不超过 5 MB 的 JPEG、PNG 或 WebP，再以返回的 imagePath 发送，路径最多 500 字。下载也需要授权头。
- 评价总分和可选维度均为 1–5 的整数。维度名为 patience、clarity、professionalism、medicationGuidance、purchaseConvenience、helpfulness、efficacy。最多 5 个标签，每个最多 20 字，评语最多 500 字。响应不含患者姓名或患者 ID。

### 药品、处方与统计

- 药品编码可空，最长 50 字。安全参数 strength 和 maxDailyDose 最小 0.001，整数最多 7 位、小数最多 3 位，前者不能高于后者。doseUnit 最长 10 字，maxDays 为 1–365，allergen 最长 32 字，antibioticLevel 取 NONE、RESTRICTED 或 SPECIAL，空值按 NONE 处理。
- 草稿 diagnosis 最多 500 字，items 必传，可为空数组，提交时需诊断和 1–5 种启用药品。明细 quantity 为 1–999，dosage 非空且最多 255 字，days 为 1–30。singleDose 最小 0.001，最多 3 位小数，doseUnit 最长 10 字，frequencyPerDay 为 1–6。服务端可按剂量重新计算数量。
- 通过意见最多 255 字，有红色风险时至少 5 字。驳回理由 10–500 字，作废原因 2–255 字。核销凭证号可选，最多 64 字。重复核销已成功的处方返回原结果。
- 患者按订单查询处方时仅可返回待核销、已核销或因 EXPIRED 作废的最近一张。患者按处方 ID 查询详情、风险和时间线也校验归属与上述可见状态，不符合时返回 40301。队列查询和单张处方查询的权限范围不同。
- 管理员审计查询按账号 ID 关联当前姓名 operatorName，可为空。operatorId、actorRole 来自日志，系统任务及模拟重置可返回空操作人 ID 和 SYSTEM 角色。action 和 actorRole 的筛选参数使用编码。
- 统计与审计 from、to 为 yyyy-MM-dd，包含首尾日。to 默认今天，from 默认为 to 减 29 天，含首尾共 30 个自然日。显式传入相同日期时只查一天。比率为小数，展示百分比时由客户端换算。

## 8 响应数据字段

| 类型 | 字段 |
|---|---|
| LoginResponse | `String token, int expiresIn, UserVO user` |
| UserVO | `Long id, String name, Role role, String phoneMasked, UserStatus status` |
| Department | `Long id, String name, Integer sort` |
| Doctor | `Long id, String name, Long departmentId, String departmentName, String title, String specialty, String hospital, String hospitalLevel, BigDecimal consultationFee, boolean online, BigDecimal ratingAverage, long ratingCount` |
| DoctorDetail | `Long id, String name, Long departmentId, String departmentName, String title, String specialty, String introduction, String hospital, String hospitalLevel, BigDecimal consultationFee, boolean online, BigDecimal ratingAverage, long ratingCount` |
| ConsultationOrderVO | `Long id, String orderNo, OrderStatus status, BigDecimal consultationFee, Long doctorId, Long patientId, String doctorName, String patientName, String illnessDescription, String cancelReason, RefundStatus refundStatus, boolean noPrescription, int version, LocalDateTime paidAt, LocalDateTime acceptedAt, LocalDateTime completedAt, LocalDateTime createdAt` |
| RefundSummary | `long pending, long refunded, long none, BigDecimal pendingAmount` |
| MessageVO | `Long id, Long orderId, Long senderId, MessageType messageType, String content, String imagePath, LocalDateTime sentAt` |
| DrugVO | `Long id, String code, String name, String specification, BigDecimal unitPrice, boolean prescriptionRequired, DrugStatus status, int version, BigDecimal strength, String doseUnit` |
| PrescriptionVO | `Long id, String prescriptionNo, Long orderId, Long doctorId, Long patientId, String doctorName, String patientName, String diagnosis, PrescriptionStatus status, String rejectReason, String cancelReason, LocalDateTime submittedAt, LocalDateTime validUntil, LocalDateTime dispensedAt, int version, LocalDateTime createdAt, LocalDateTime updatedAt, BigDecimal totalAmount, List<PrescriptionItemVO> items` |
| PrescriptionItemVO | `Long drugId, String drugNameSnapshot, String specificationSnapshot, BigDecimal unitPriceSnapshot, int quantity, String dosage, int days, int sortNo, BigDecimal subtotal, BigDecimal singleDose, String doseUnit, Integer frequencyPerDay` |
| PrescriptionCompletionStatus | `PrescriptionSummary usablePrescription, List<PrescriptionSummary> blockingPrescriptions` |
| PrescriptionFlowRecordVO | `PrescriptionAction action, PrescriptionStatus fromStatus, PrescriptionStatus toStatus, Long operatorId, String reason, LocalDateTime createdAt` |
| PrescriptionRisk | `String code, RiskLevel level, String message` |
| DoctorReviewVO | `Long id, Long orderId, Long doctorId, int rating, Map<String, Integer> dimensions, List<String> tags, String comment, boolean anonymous, ReviewStatus status, LocalDateTime createdAt` |
| DoctorRatingVO | `Long doctorId, BigDecimal average, long count` |
| StatsOverview | `long orderTotal, Map<String, Long> orderStatusCounts, long prescriptionTotal, Map<String, Long> prescriptionStatusCounts, BigDecimal rejectionRate, BigDecimal dispenseRate` |
| OperationLogVO | `Long id, String action, String targetType, Long targetId, Long operatorId, String operatorName, String actorRole, OperationResult result, Map<String, Object> detail, String clientIp, LocalDateTime createdAt` |
| PrescriptionSummary | `String id, String status, String rejectReason, LocalDateTime dispensedAt` |
| DrugSafety | `id, name, strength, doseUnit, maxDailyDose, maxDays, allergen, antibioticLevel, version`，Map 查询，空列可能省略 |

## 9 错误与联调

业务异常按业务码整除 100 得到 HTTP 状态。错误信息可由具体业务覆盖。参数绑定、权限过滤与服务器异常也可能在进入业务方法前返回。记录 HTTP 状态、code、message 和 traceId，勿记录密码和令牌。

| 业务码 | 名称 | 默认消息 |
|---|---|---|
| 40001 | BAD_REQUEST | 参数校验失败 |
| 40002 | INVALID_ARGUMENT | 业务参数不合法 |
| 40003 | WRONG_PASSWORD | 密码错误 |
| 40101 | UNAUTHORIZED | 未登录或登录已过期 |
| 40301 | FORBIDDEN | 无权限访问 |
| 40401 | NOT_FOUND | 资源不存在 |
| 40901 | CONFLICT | 资源状态已变化，请刷新后重试 |
| 40902 | VERSION_CONFLICT | 版本冲突，请刷新后重试 |
| 40903 | DUPLICATE_OPERATION | 操作已处理，请勿重复提交 |
| 40904 | DUPLICATE_PHONE | 该手机号已注册 |
| 40905 | DUPLICATE_DRUG_CODE | 药品编码已存在 |
| 50000 | INTERNAL_ERROR | 服务器内部错误 |

### 请求示例

查询演示开关，无需令牌。关闭时的响应示例为

```json
{"code":0,"message":"ok","data":false,"traceId":"0123456789abcdef"}
```

登录后向本人问诊中的订单发送文字，使用 `POST /api/v1/consultation-orders/{orderId}/messages`。

```json
{"messageType":"TEXT","content":"补充一下昨天的情况。"}
```

药师已完成人工核对后调用 `POST /api/v1/prescriptions/{id}/dispense`，以下假设查询得到的当前版本为 3。

```json
{"version":3}
```
