# 需求基线 UML 图

需求阶段的 UML 图以 PlantUML 为**单一图源**，全部图使用 `.puml` 维护，`需求规格说明书` 中嵌入的是同一份源码；不再维护第二份 Mermaid 副本，避免两套图源不一致（参见 ADR-011）。

## 1 工具

需求 UML 图使用 PlantUML 维护，源文件为 `.puml`。使用任意支持 PlantUML 的工具查看或导出即可。

GitHub 不原生渲染 PlantUML；如需在网页展示，可导出图片后提交。

## 2 图目录

| 文件 | 类型 | 用途 | 对应章节 |
|---|---|---|---|
| `use-case-consultation.puml` | 用例图 | 问诊模块：注册登录、浏览医生、下单、支付、接诊、图文、结束、在线状态、取消 | 图 2-1 |
| `use-case-prescription.puml` | 用例图 | 处方模块：药品维护、开方、提交/撤回、审方、驳回、重提、核销、查看 | 图 2-2 |
| `use-case-admin.puml` | 用例图 | 管理模块：登录、账号与基础数据、查看、统计日志、退款登记 | 图 2-3 |
| `activity-consultation.puml` | 活动图 | 问诊主流程：支付、取消、接诊/拒诊、处方、结束 | 图 2-4 |
| `activity-payment.puml` | 活动图 | 支付问诊费：密码、30 分钟时限、并发、审计 | 图 2-5 |
| `activity-prescription.puml` | 活动图 | 处方流转：机器预审、驳回、重提、核销、过期 | 图 2-6 |
| `domain-model.puml` | 类图 | 领域模型：9 个分析类、关联、多重性、关联类 | 图 2-7 |
| `object-diagram-consultation.puml` | 对象图 | 域模型验证：一次已审核处方的对象快照 | 图 2-8 |
| `state-prescription.puml` | 状态图 | 处方 6 状态、T1–T9 迁移、三类作废原因 | 图 A-1 |
| `state-order.puml` | 状态图 | 问诊订单 5 状态、O1–O8 迁移、退款状态 | 图 B-1 |
| `user-story-map.puml` | 思维导图 | 用户故事地图：6 个业务活动与 21 个故事 | §1.5.2 |

## 3 维护规则

1. **单一图源**：只改 `.puml`，不要手工改导出的 SVG/PNG；导出物如提交，视为构建产物。
2. **与文档同步**：图的编号、用例编号、状态名、类名必须与《需求规格说明书》《用例规约》一致；改图时同步改正文。
3. **用例图语义**：`<<include>>` 只用于“每次执行主用例都必然执行”的公共行为；`<<extend>>` 只用于“满足条件才发生的可选行为”。先后顺序用前置条件表达，不要画成依赖。
4. **领域模型**：只表达业务概念、职责与关系，不表达数据库表；字段的完整定义在实验二的数据库设计中给出。
5. **状态图**：状态名用“等待某个动作”的范式；迁移标签写“动作 + 守卫条件”，副作用用 `/` 开头。
6. **中文与可读性**：图内使用中文业务名；技术标识（DRAFT、PENDING_REVIEW 等）放在括号或第二行，便于与代码对照。
7. **检查**：提交前检查图源语法；语法错误不得进入主线。

## 4 与代码的对照

| 图 | 代码中的权威实现 |
|---|---|
| 处方状态图 | `PrescriptionStateMachine`、`PrescriptionStatus`、`PrescriptionAction` |
| 订单状态图 | `ConsultationOrder`、`OrderStatus`、`RefundStatus` |
| 机器预审 | `PrescriptionRiskChecker`、`PrescriptionRiskService` |
| 领域模型 | `identity`、`catalog`、`consultation`、`prescription` 四个业务模块的领域类 |
| 权限边界 | `Role`、`Permission`、`RolePermissionRegistry`、各应用服务的归属校验 |

> 图是需求/分析模型，代码是实现模型；二者出现差异时，先判断是“需求变更”还是“实现偏差”，再按《需求规格说明书》§4.4 的变更流程处理。
