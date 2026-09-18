# 智能购物商城 UI、数据库与后端计划联合评审（v1.1）

> 评审日期：2026-09-14  
> 评审基线：本目录 `HANDOFF.md`、`backend-owner-project-assessment.md`、`backend-owner-database-design.md`、`data-model.md`、`plan.md`、`contracts/`，以及最新 C 端 UI/前端源码。  
> 版本原则：交接包优先于根目录旧版 `rag_smart_mall_*` 文档；旧文档中的 Ollama、固定本地模型和单表支付仅作为历史材料，不得作为实现依据。

## 1. 使用的评审技能

| 技能 | 用途 | 评审结论 |
|---|---|---|
| `ui-ux-pro-max` | 检查页面信息架构、异步状态、可访问性、响应式和 UI 数据入口 | C01-C16、B00-B26 的页面骨架可实现；加载/空态/错误/降级必须与 API 状态一致。 |
| `springboot-patterns` | 检查 Controller → Application → Domain → Infrastructure 分层、事务、缓存、异步任务和 SSE | 采用模块化单体合理；订单、库存、支付、RAG 不得由生成器或 Controller 直接编排。 |
| `database-migrations` | 检查 DDL 演进、expand/contract、回滚、空库迁移和版本漂移 | 旧 SQL 不能直接作为最终生产基线，必须先完成支付拆表和模型配置迁移。 |
| `api-design` | 检查资源命名、状态码、分页、错误格式、幂等和版本策略 | 统一 `/api/v1`、错误码、分页和 `Idempotency-Key`；SSE 按专用契约处理。 |

UI 技能的本地检索对 Vue 专用结果未命中，因此 Vue 实现遵循项目现有 Vue 3 + Element Plus 约定，并采用通用 UX 结果：异步操作必须显示 loading、空态必须给出下一步、提交期间禁用重复点击。

## 2. 最新 UI 与数据能力核对

| UI 页面/入口 | 当前应依赖的后端能力 | 数据事实/存储 | 当前判断 |
|---|---|---|---|
| 首页、分类、搜索、商品详情（C01-C04） | 商品列表、筛选、分页、可售状态、搜索读模型 | MySQL `mall_product/mall_sku`；ES `product_read` | P0 可实现；价格和库存必须回 MySQL/MCP，不信任 ES 快照。 |
| 购物车、结算、支付（C05-C07） | 失效项提示、服务端预览、幂等建单、处理中/成功/失败 | `mall_cart*`、`mall_order*`、PaymentIntent/Attempt/Callback | P0；旧 `mall_payment` 单表必须迁移，订单需补 `remark`。 |
| 订单列表/详情、物流（C08-C09） | owner 校验、快照、状态时间线、模拟履约 | `mall_order*`、`mall_shipment*`、`mall_order_status_log` | P0；按钮由状态机驱动，不能只按页面显示。 |
| AI 全页/抽屉（C11-C12） | `message/productIds/mode` 请求、SSE 重连、引用、拒答、实时工具状态 | `ai_chat_*`、`ai_message_citation`、`ai_trace`、ES、外部模型 API | P0；前端旧 `question/citation/tool_result` 契约需统一到 `contracts/assistant-chat.md`。 |
| 个人中心/地址（C13-C14） | 订单待办、地址密文、默认地址切换 | `sys_user`、`sys_user_address`、订单聚合查询 | 页面 P0；优惠券、积分、收藏、浏览记录若无表和 API 只能标注演示占位。 |
| 会话历史/隐私（C15-C16） | 会话列表、反馈、同意、导出/注销 | `ai_chat_*`、P1 `mall_user_behavior`、治理记录 | 会话历史 P1；详细隐私操作 P2，不能在 P0 宣称已支持。 |
| 后台商品/知识/履约（B02-B13） | RBAC、数据范围、异步任务、版本和重试 | `mall_*`、`ai_knowledge_*`、`ops_index_job` | 与最新交接包一致；需要角色化聚合 API。 |
| 后台客服/治理（B14-B26） | 接管、FAQ、评测、模型/Prompt/MCP、健康和审计 | `cs_*`、`ai_eval_*`、`ai_model_profile`、`sys_audit_log` | P1/P2 分批；模型 API 密钥只来自环境变量。 |

## 3. 数据库适配结论

### 3.1 保留的正确设计

- MySQL 是订单、库存、价格、权限、会话和审计的事实源；ES 是可重建读模型；Redis 只存短期状态/缓存；MinIO 只存对象。
- 订单创建、库存预占、订单项/地址快照、状态日志和 Outbox 在一个短事务内完成。
- 金额使用服务端重算和最小货币单位，状态使用 `VARCHAR + CHECK`，聚合根使用乐观锁。
- PII 使用应用层加密和 HMAC 查询键；引用保存快照，保证历史回答可复核。

### 3.2 必须完成的迁移

1. **支付拆表**：由旧 `mall_payment` 迁移到 `mall_payment_intent`、`mall_payment_attempt`、`mall_payment_callback`。采用 expand/contract：先建新表并回填，再切换读写，最后将旧表置为只读。
2. **订单备注**：在 `mall_order` 增加可空 `remark VARCHAR(100)`，服务端限制长度并拒绝敏感信息；与结算 UI 和前端类型保持一致。
3. **推荐行为（P1）**：新增 `mall_user_behavior`，至少包含 user/device、item、event_type、source、occurred_at、consent_version、retention_policy；撤回同意后停止采集。
4. **模型档案**：`ai_model_profile.provider` 使用 `EXTERNAL_API`，模型名、base URL、上下文、超时、重试、预算和维度配置化；密钥不进 SQL。维度在 OQ-02 关闭前不能写成不可变业务事实。
5. **迁移流程**：Flyway V1-V5 分批验证，空库、重复执行、失败回滚和 Testcontainers 集成测试通过后，才能运行代码生成器。

## 4. 后端实施计划评审

### 4.1 采用的排期

以交接包 `plan.md` 和最新负责人评估为准，执行 14 周主计划 + 2 周缓冲：

| 周次 | 交付重点 | 页面联调 |
|---:|---|---|
| 1-2 | 冻结 P0、模型/API/SSE/支付契约；Flyway 和安全底座 | A01/A02、壳层和错误态 |
| 2-6 | 商品、搜索、购物车、结算、订单、库存、模拟支付 | C01-C09 |
| 7-10 | 知识上传、解析、分块、外部 Embedding、ES、RAG-only、SSE、引用 | B06-B08、C11-C12 |
| 11 | P0 联调、权限/幂等/故障和性能验证 | 全部 P0 页面 |
| 12-13 | 只选定的 P1：MCP、AI 导购、客服/评测 | C10/C15、B14-B19 |
| 14 | 部署、论文、演示和答辩证据 | 主流程冻结 |
| 15-16 | 缓冲和缺陷修复 | 不新增 P2 |

### 4.2 不能再沿用的旧内容

- 不再使用 Ollama、`qwen2.5:7b-instruct`、`bge-m3` 或本地 `ollama:11434` 作为实施依赖。
- 不把 Embedding 固定为 1024；1024 只能作为当前候选兼容值，首次建索引前由模型契约锁定。
- 不以旧单表 `mall_payment` 生成最终支付代码。
- 不让首页“为你精选”、优惠券、积分、收藏和浏览记录在没有真实表/API 时伪装成 P0 已实现能力。

## 5. 代码联调前的阻断项

| 优先级 | 阻断项 | 关闭标准 |
|---|---|---|
| P0 | 模型供应商、模型名、Embedding 维度、限额未锁定 | `contracts/model-provider.md` 完成 OQ-01/OQ-02，配置和健康检查可复现。 |
| P0 | 支付双模型并存 | 迁移脚本、状态机、重复回调测试和代码生成表清单统一。 |
| P0 | AI 前端/后端 SSE 字段漂移 | Mock、TypeScript 类型、`assistant-chat.md`、`sse-reconnect.md` 使用同一事件集合。 |
| P0 | 旧 DDL 与最新计划不一致 | 空库 Flyway 通过；`mall_order.remark`、模型 provider 和新支付表可查询。 |
| P1 | 推荐行为与隐私同意未落地 | 行为表、consent_version、保留策略和撤回测试完成后再开启埋点。 |
| P1 | 后台页面 API 缺口 | 每个 B 页面在进入联调前具备 OpenAPI、权限点、分页和错误场景。 |

## 6. 最终结论

数据库主干方向合适，但当前旧 SQL 不能直接开工；需要完成支付拆表、订单备注、外部模型配置和 Flyway 分阶段迁移。后端计划总体合理，采用 14 周主计划 + 2 周缓冲，先完成商城交易和 RAG-only，再做 MCP/推荐/客服等 P1。最新实施基线不使用 Ollama，所有计划、种子、健康检查、前端 Mock 和代码生成表清单必须保持这一点一致。
