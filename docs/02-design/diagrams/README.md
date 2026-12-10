# 设计基线 UML 图注册表

设计图以 PlantUML 为**单一图源**，全部图使用 `.puml` 维护。使用任意支持 PlantUML 的工具查看或导出即可；导出的 PNG 不入库（见 `.gitignore`），只在本地预览或报告中生成。不再维护第二份 Mermaid 副本，避免两套图源不一致（参见 ADR-011）。

图号以《系统设计规格说明书》为准；本表是图号、文件名、类型、所属章节/用例与状态的唯一注册表。

| 图号 | 文件 | 类型 | 所属章节/用例 | 状态 |
|---|---|---|---|---|
| 2-1 | `context-map.puml` | 上下文映射 | 2.1.2 逻辑架构 | 更新 |
| 2-2 | `architecture-package.puml` | 包图 | 2.1.2 逻辑架构 | 更新 |
| 2-3 | `package-layers.puml` | 包图 | 2.1.2 模块内四层 | 更新 |
| 2-4 | `architecture-deployment.puml` | 部署图 | 2.1.3 物理架构 | 更新 |
| 2-5 | `domain-class-model.puml` | 类图 | 2.2.1 设计类模型 | 更新 |
| 2-6 | `class-design-order.puml` | 类图 | 2.2.1 订单设计类 | 更新 |
| 2-7 | `class-design-prescription.puml` | 类图 | 2.2.1 处方设计类 | 更新 |
| 2-8 | `class-design-catalog.puml` | 类图 | 2.2.1 基础数据设计类 | 新建 |
| 2-9 | `class-design-identity-admin.puml` | 类图 | 2.2.1 账号与审计设计类 | 新建 |
| 2-10 | `permission-model.puml` | 逻辑模型 | 5.2 权限模型 | 复用 |
| 2-11 | `sequence-login.puml` | 序列图 | UC-01 登录 | 更新 |
| 2-12 | `sequence-authorization.puml` | 序列图 | 5.6 归属越权 | 更新 |
| 2-13 | `state-order.puml` | 状态图 | 2.2.2 订单 O1–O8 | 更新 |
| 2-14 | `prescription-state.puml` | 状态图 | 2.2.2 处方 T1–T9 | 更新 |
| 3-1 | `database-er.puml` | ER 图 | 3.1 数据库表设计 | 更新 |
| 2-16 | `robustness-uc01.puml` | 鲁棒图 | UC-01 | 新建 |
| 2-17 | `sequence-uc01-register.puml` | 序列图 | UC-01 注册 | 新建 |
| 2-18 | `robustness-uc02.puml` | 鲁棒图 | UC-02 | 更新 |
| 2-19 | `sequence-uc02.puml` | 序列图 | UC-02 | 更新 |
| 2-20 | `robustness-uc03.puml` | 鲁棒图 | UC-03 | 新建 |
| 2-21 | `sequence-uc03.puml` | 序列图 | UC-03 | 新建 |
| 2-22 | `robustness-uc04.puml` | 鲁棒图 | UC-04 | 新建 |
| 2-23 | `sequence-uc04.puml` | 序列图 | UC-04 | 新建 |
| 2-24 | `robustness-uc05.puml` | 鲁棒图 | UC-05 | 新建 |
| 2-25 | `sequence-uc05.puml` | 序列图 | UC-05 | 新建 |
| 2-26 | `robustness-uc06.puml` | 鲁棒图 | UC-06 | 更新 |
| 2-27 | `sequence-uc06.puml` | 序列图 | UC-06 | 更新 |
| 2-28 | `robustness-uc07.puml` | 鲁棒图 | UC-07 | 更新 |
| 2-29 | `sequence-uc07.puml` | 序列图 | UC-07 | 更新 |
| 2-30 | `robustness-uc08.puml` | 鲁棒图 | UC-08 | 更新 |
| 2-31 | `sequence-uc08.puml` | 序列图 | UC-08 | 新建 |
| 2-32 | `robustness-uc09.puml` | 鲁棒图 | UC-09 | 更新 |
| 2-33 | `sequence-uc09.puml` | 序列图 | UC-09 | 新建 |
| 2-34 | `robustness-uc10.puml` | 鲁棒图 | UC-10 | 更新 |
| 2-35 | `sequence-uc10.puml` | 序列图 | UC-10 | 更新 |
| 2-36 | `robustness-uc11.puml` | 鲁棒图 | UC-11/12 共用 | 更新 |
| 2-37 | `sequence-uc11.puml` | 序列图 | UC-11 | 更新 |
| 2-38 | `sequence-uc12.puml` | 序列图 | UC-12 | 更新 |
| 2-39 | `robustness-uc13.puml` | 鲁棒图 | UC-13 | 新建 |
| 2-40 | `sequence-uc13.puml` | 序列图 | UC-13 | 新建 |
| 2-41 | `robustness-uc14.puml` | 鲁棒图 | UC-14 | 更新 |
| 2-42 | `sequence-uc14.puml` | 序列图 | UC-14 | 更新 |
| 2-43 | `robustness-uc15.puml` | 鲁棒图 | UC-15 | 更新 |
| 2-44 | `sequence-uc15.puml` | 序列图 | UC-15 | 更新 |
| 2-45 | `robustness-uc16.puml` | 鲁棒图 | UC-16 | 新建 |
| 2-46 | `sequence-uc16.puml` | 序列图 | UC-16 | 新建 |
| 2-47 | `robustness-uc17.puml` | 鲁棒图 | UC-17 | 新建 |
| 2-48 | `sequence-uc17.puml` | 序列图 | UC-17 | 新建 |
| 2-49 | `robustness-uc18.puml` | 鲁棒图 | UC-18 | 新建 |
| 2-50 | `sequence-uc18.puml` | 序列图 | UC-18 | 新建 |
| 2-51 | `robustness-uc19.puml` | 鲁棒图 | UC-19 | 新建 |
| 2-52 | `sequence-uc19.puml` | 序列图 | UC-19 | 新建 |
| 2-53 | `robustness-uc20.puml` | 鲁棒图 | UC-20 | 新建 |
| 2-54 | `sequence-uc20.puml` | 序列图 | UC-20 | 新建 |
| 2-55 | `activity-order-create.puml` | 活动图 | 下单 | 新建 |
| 2-56 | `activity-payment.puml` | 活动图 | 支付 | 更新 |
| 2-57 | `activity-order-cancel.puml` | 活动图 | 取消订单 | 新建 |
| 2-58 | `activity-refund.puml` | 活动图 | 退款登记 | 新建 |
| 2-59 | `activity-drug-safety.puml` | 活动图 | 药品安全参数 | 新建 |
| 2-60 | `activity-prescription-submit.puml` | 活动图 | 提交处方 | 更新 |
| 2-61 | `activity-review.puml` | 活动图 | 审方/机器预审 | 更新 |
| 2-62 | `activity-prescription-resubmit.puml` | 活动图 | 重提/废弃 | 新建 |
| 2-63 | `activity-dispense.puml` | 活动图 | 核销 | 更新 |
| 2-64 | `activity-finish-consultation.puml` | 活动图 | 结束问诊 | 更新 |
| 2-65 | `activity-online-status.puml` | 活动图 | 医生在线状态 | 新建 |

## 维护规则

1. **单一图源**：只改 `.puml`；导出的 PNG 视为构建产物，不手工修改。
2. **编号唯一**：图号只在主文档分配；`.puml` 的 `title` 只写图名，不写全局图号。
3. **与文档同步**：用例编号、状态名、类名、表名必须与《系统设计规格说明书》《用例规约》《需求设计追踪矩阵》一致。
4. **用例图语义**：`<<include>>` 只用于每次执行主用例都必然执行的公共行为；`<<extend>>` 只用于满足条件才发生的可选行为；先后顺序用前置条件表达。
5. **状态图**：状态名用“等待某个动作”的范式；迁移标签写“动作 + 守卫条件”，副作用用 `/` 开头。
6. **检查**：提交前检查图源语法；语法错误不得进入主线。

## 与代码的对照

| 图 | 代码中的权威实现 |
|---|---|
| 订单状态图 | `ConsultationOrder`、`OrderStatus`、`RefundStatus`、`OrderTimeoutTask` |
| 处方状态图 | `PrescriptionStateMachine`、`PrescriptionStatus`、`PrescriptionAction` |
| 机器预审 | `PrescriptionRiskChecker`、`PrescriptionRiskService`、`DrugSafety` |
| 领域模型 | `identity`、`catalog`、`consultation`、`prescription` 四个业务模块的领域类 |
| 权限边界 | `Role`、`Permission`、`RolePermissionRegistry`、各应用服务的归属校验 |

> 图是设计/分析模型，代码是实现模型；二者出现差异时，先判断是“设计变更”还是“实现偏差”，再按《需求规格说明书》§4.4 的变更流程处理。
