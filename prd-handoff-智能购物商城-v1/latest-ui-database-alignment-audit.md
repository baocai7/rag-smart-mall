# 最新 UI 与数据库/后端契约对齐审计

> 审计日期：2026-09-14  
> UI 基线：`/Users/ahs/Documents/毕设/mall-ui-prototype/`（当前 Apple 风格 HTML 高保真稿）  
> 后端基线：本目录 v1.1 交接包、`ui-database-backend-review-v1.1.md`、`data-model.md`、`backend-owner-database-design.md`、`backend-role-function-business-logic.md`、`plan.md`、`contracts/` 和 `rag_smart_mall_schema.sql`。  
> 说明：页面是高保真设计/本地 Mock；“页面存在”不等于 API、数据库迁移或业务代码已完成。

## 1. 结论先行

| 范围 | 对齐结论 | 说明 |
|---|---|---|
| 核心购物闭环 | 基本对齐 | 首页、分类、搜索、商品、购物车、结算、订单、物流有对应主表和契约。 |
| AI/RAG | 结构对齐，事件协议需统一 | 会话、消息、引用、Trace、检索命中、MCP 调用均有表；前端原型与 SSE 契约字段仍有漂移。 |
| 支付 | 未完成对齐 | UI 需要处理中/成功/失败/过期/重试，目标契约是 Intent/Attempt/Callback 三层；当前 SQL 仍只有 `mall_payment`。 |
| 推荐与隐私 | UI 超前 | UI 已展示个性化推荐、行为记忆和清除行为，但 `mall_user_behavior` 尚未进入当前 SQL。 |
| 账户扩展 | 只能作为演示占位 | 优惠券、积分、收藏、浏览记录没有正式表和接口。 |
| 售后 | 部分不一致 | UI 有“换货”，当前 `mall_after_sale.type` 只有 `RETURN_REFUND`、`REFUND_ONLY`。 |
| 后台治理 | 大体对齐，个别页面与基线冲突 | MCP 页面为 4 个工具，权威基线为 3 个只读工具；模型页把未关闭的模型选择显示成确定事实。 |
| 交付状态 | 尚未冻结 | `design-gate.json.approved=false`，OQ-01/OQ-02/OQ-05 仍开放。 |

## 2. 判定口径

- **已匹配**：当前 SQL/目标迁移、页面状态和契约可以一一映射。
- **部分匹配**：主数据可以承接，但页面状态、权限、事件或字段还需要补齐。
- **UI 超前**：页面表达了当前表和契约尚未承诺的能力，只能显示为 Mock、规划中或降级态。
- **冲突**：页面、权威契约和 SQL 对同一业务对象给出了不同定义，必须先统一再写后端。
- 本文只审计“设计与数据/契约是否能对上”，不声称 `mall-ui-prototype` 的按钮已经连接后端。

## 3. C 端逐页矩阵

| 页面 | UI 主要功能 | 对应表/事实源 | 契约与状态要求 | 判定 | 必须处理 |
|---|---|---|---|---|---|
| C01 首页 `index.html` | 分类、搜索、为你精选、AI 入口、新品 | `mall_category`、`mall_product`、`mall_sku`、ES `product_read`；推荐接口 | 商品只展示 `ON_SALE`；推荐需标来源和降级 | 部分匹配 | 个性化推荐未同意时改为热门/规则；`mall_user_behavior` 迁移前不得采集。 |
| C02 分类 `category.html` | 分类树、筛选、排序、分页、无结果 | `mall_category`、`mall_brand`、`mall_attribute`、ES | 过滤字段白名单；无结果和 ES 降级可恢复 | 已匹配 | 保证筛选条件与 `catalog-search.md` 同名。 |
| C03 搜索 `search.html` | BM25/kNN/混合结果、建议、无结果 | `mall_search_log`（P1）、ES `product_read` | 记录两路耗时、stale 标记；ES 不可用不得静默扫 MySQL | 已匹配 | 搜索分析页 B26 仍应明确为 P1 Optional。 |
| C04 商品详情 `product.html` | SPU/SKU、价格、媒体、库存、AI 问答、加购 | `mall_product`、`mall_sku`、`mall_product_media`、库存表、`sys_file_object` | 价格/库存回 MySQL；下架、禁用、缺货、陈旧态必须有 UI | 已匹配 | 不把 ES 展示价当结算事实。 |
| C05 购物车 `cart.html` | 加购、选中、数量、失效项、摘要 | `mall_cart`、`mall_cart_item`、`mall_sku`、`mall_inventory` | 游客设备车、登录合并、涨价/下架/缺货逐行处理 | 部分匹配 | 游客合并冲突规则要落到接口错误和 UI 动作；失效项为 P1 能力要标清。 |
| C06 结算 `checkout.html` | 地址、商品快照、订单备注、金额、提交 | `sys_user_address`、`mall_cart_item`、`mall_order*`、库存 | `previewToken` 10 分钟；服务端重算；幂等建单 | 部分匹配 | 当前 SQL/目标设计需补 `mall_order.remark`；前端不提交可信金额。 |
| C07 支付 `pay-result.html` | 成功、失败、处理中、重复支付、重试 | 目标 `mall_payment_intent`、`mall_payment_attempt`、`mall_payment_callback`；当前只有 `mall_payment` | Intent/Attempt/Callback 与订单状态分开；回调幂等 | 冲突 | 先做支付三表迁移，再冻结 UI 状态字典；增加过期、回调处理中、重试中显示。 |
| C08 订单列表 `orders.html` | 状态筛选、分页、取消入口、查看详情 | `mall_order`、`mall_order_status_log` | owner 过滤；取消仅 `PENDING_PAYMENT`，取消本身为 P1 | 部分匹配 | 页面保留取消按钮时必须受状态机控制，不能按 Mock 状态直接显示。 |
| C09 订单详情 `order-detail.html` | 状态时间线、商品/地址/支付快照、物流、售后 | `mall_order*`、`mall_shipment*`、`mall_after_sale*`、支付目标表 | 状态驱动按钮；地址/商品为不可变快照 | 已匹配 | 支付状态不能仅从订单 `PAID` 推断支付尝试详情。 |
| C10 售后 `after-sale.html` | 选订单项、退货退款/仅退款/换货、附件、预计退款 | `mall_after_sale`、`mall_after_sale_item`、附件/事件、`sys_file_object` | 原因、窗口、金额和附件校验；售后事件追加 | 冲突 | 增加 `EXCHANGE` 与换货规则，或在 UI 明确“规划中/暂不支持”。 |
| C11 AI 全页 `assistant.html` | 会话历史、知识问答、引用、动态事实、拒答、降级、人工边界 | `ai_chat_session`、`ai_chat_message`、`ai_message_citation`、`ai_trace`、`ai_retrieval_hit`、`ai_mcp_call` | 外部 Chat API；引用快照；无证据 `REFUSED`；工具结果带 source/timestamp | 部分匹配 | 统一 `contracts/assistant-chat.md` 的 `status/token/citations/toolCalls/done`，不要继续使用旧事件名。 |
| C12 AI 抽屉（商品详情入口） | 商品上下文问答、比较、加购回跳 | 同 C11 + `mall_product`/`mall_sku` | `productIds` 和 `mode` 进入请求；不允许直接下单/支付 | 已匹配 | 详情页上下文只作为输入，不改变知识证据和权限边界。 |
| C13 个人中心 `account.html` | 订单待办、地址、会话、推荐偏好、优惠券/积分/收藏/浏览数 | `sys_user`、地址、订单、会话；扩展资产目前无表 | 推荐同意门；账户聚合查询；未实现数据应显示占位 | UI 超前 | 优惠券、积分、收藏、浏览记录改为“规划中/演示数据”，或新增正式表后再接入。 |
| C14 地址 `addresses.html` | 新增、编辑、删除、默认地址 | `sys_user_address` | PII 加密/HMAC；默认地址唯一；订单创建复制快照 | 已匹配 | 前端不回显密文；删除被结算引用的地址返回明确错误。 |
| C15 会话历史 `sessions.html` | 列表、历史引用、反馈 | `ai_chat_session`、`ai_chat_message`、`ai_message_citation`、反馈表 | owner/device 隔离；会话消息追加写；反馈关联 trace | 部分匹配 | 当前反馈表存在但页面/契约需明确反馈提交和脱敏规则。 |
| C16 隐私 `privacy.html` | 登录保护、个性化推荐开关、偏好记忆、导出、清除、注销 | `sys_user`、`sys_file_object(EXPORT)`、审计；目标 `mall_user_behavior` | 同意版本、撤回立即停止采集、导出/注销生命周期 | 部分匹配 | 行为表和 consent 记录迁移前只能演示；导出/注销要标 P2，不伪装成已完成。 |

## 4. 后台逐页矩阵

| 页面 | 对应表/能力 | 判定与注意事项 |
|---|---|---|
| B00 `admin/login.html` | `sys_user`、`sys_auth_session`、限流/审计 | 已匹配；账号状态、401/403、锁定和 refresh family 必须由后端实现。 |
| B01 `admin/index.html` 工作台 | `ops_*`、订单、知识、告警、Trace 聚合 | 基本匹配；不同角色只能看到授权聚合，局部依赖失败不能白屏。 |
| B02 `catalog.html` | `mall_category`、`mall_brand`、`mall_attribute`、映射表 | 已匹配；有商品关联的分类/品牌/属性不可直接删除。 |
| B03 `products.html` | `mall_product`、`mall_sku`、版本、索引任务 | 已匹配；发布按钮必须由前置校验和权限控制。 |
| B04 `product-edit.html` | 商品、SKU、媒体、`sys_file_object`、Outbox | 已匹配；文件先入对象存储再写元数据，发布发版本事件。 |
| B05 `index-sync.html` | `ops_outbox_event`、`ops_index_job`、ES alias | 已匹配；校验 count/hash/version 后才能切 alias。 |
| B06 `knowledge.html` | `ai_knowledge_source/version` | 已匹配；来源、产品绑定、状态必须与权限范围一致。 |
| B07 `knowledge-jobs.html` | `ai_knowledge_chunk`、`ops_index_job`、MinIO | 已匹配；解析/分块/Embedding/索引/校验阶段分别显示，可重试。 |
| B08 `knowledge-versions.html` | `ai_knowledge_version`、ES alias、审计 | 已匹配；ACTIVE 单版本、回滚生成新索引任务。 |
| B09 `fulfillment.html` | `mall_order`、库存、履约任务 | 已匹配；只处理授权仓库且只接收 `PAID`。 |
| B10 `shipping.html` | `mall_shipment*`、订单状态日志 | 已匹配；事件追加，`PICKING -> SHIPPED` 受状态机约束。 |
| B11 `inventory.html` | `mall_inventory`、`mall_inventory_log`、仓库授权 | 已匹配；乐观锁、不可负库存、调整原因和审计必需。 |
| B12 `exceptions.html` | `mall_order_exception`、订单/物流 | 已匹配；异常状态 `OPEN/PAUSED/RESOLVED`，客服只看脱敏摘要。 |
| B13 `returns.html` | `mall_after_sale*`、库存流水 | 部分匹配；“换货”若启用，退货入库和新发货链路必须补业务规则。 |
| B14 `inbox.html` | `cs_ticket`、`cs_ticket_event` | 已匹配；活动工单唯一，列表脱敏。 |
| B15 `takeover.html` | 工单事件、AI 会话/Trace | 已匹配；接管后 AI 自动回复暂停，人工回复追加事件。 |
| B16 `faq.html` | `ai_faq`、`ai_faq_version`、索引任务 | 已匹配；FAQ 发布必须触发版本化索引。 |
| B17 `feedback.html` | `ai_message_feedback`、`ai_quality_issue`、Trace | 已匹配；反馈、质量问题和 trace 可追溯，原文需脱敏。 |
| B18 `quality.html` | `ai_eval_run/result`、黄金集、Trace | 已匹配；无运行数据显示空态，不伪造指标。 |
| B19 `golden-set.html` | `ai_eval_dataset/case/source` | 已匹配；数据集版本冻结，运行结果可复现。 |
| B20 `users.html` | `sys_user`、角色、仓库授权、审计 | 已匹配；不能禁用最后管理员，状态变更即时生效。 |
| B21 `settings.html` | `sys_config`、审计 | 已匹配；配置版本化，敏感值不进页面和日志。 |
| B22 `models.html` | `ai_model_profile`、Prompt 表、健康检查 | 部分匹配；DeepSeek/1024/“已配置使用中”不能在 OQ-01/OQ-02 未关闭时写死。 |
| B23 `mcp.html` | `ai_mcp_tool/version/role/call` | 冲突；UI 的 4 工具与权威基线 3 工具不一致，应统一为 `getProductRealtimeInfo`、`getOrderStatus`、`estimateDelivery`，或先修改契约和 seed。 |
| B24 `health.html` | `ops_maintenance_job`、`ops_alert_event`、组件健康 | 已匹配；MySQL/ES/Redis/MinIO/模型 API 的失败、重试、告警要分开。 |
| B25 `audit.html` | `sys_audit_log` | 已匹配；只读、追加、按主体/动作/trace 查询，敏感字段脱敏。 |
| B26 `analytics.html` | `mall_search_log`、点击/转化事件 | P1 Optional；当前可以设计页面，但无数据时必须明确空态，不能视为 P0 闭环。 |

## 5. 当前 SQL 与目标模型差异

### 必须先迁移的 P0 阻断项

1. **支付三表**：新增 `mall_payment_intent`、`mall_payment_attempt`、`mall_payment_callback`。按 expand/contract 分阶段：建表和回填 → 双写/读适配 → 验证重复回调和金额校验 → 切换 → 旧 `mall_payment` 只读。
2. **订单备注**：`mall_order.remark VARCHAR(100)` 可空，服务端长度/敏感词校验，不能由客户端金额或订单状态覆盖。
3. **模型配置**：保留 `EXTERNAL_API` 边界，provider/model/base URL/超时/重试/预算/维度配置化；密钥只来自环境变量。OQ-01/OQ-02 未关闭前不得创建正式向量索引。

### P1/P1-Optional 迁移项

4. **行为事实表**：`mall_user_behavior(user_id/device_hash, item_id, event_type, source, occurred_at, consent_version, retention_policy)`，追加写、可按保留策略删除/匿名化。Redis 只能做候选缓存，不能替代事实表。
5. **账户扩展实体**：若要把 C13 的优惠券、积分、收藏、浏览记录做成真实功能，应新增独立表和契约；在此之前只能是 Mock/占位，不应从订单表推导不存在的资产。
6. **售后换货**：若保留 UI “换货”，增加 `EXCHANGE` 类型及换货订单/库存规则；否则将 UI 标记为规划中。

## 6. AI/SSE 对齐要求

当前数据库的 `ai_chat_message.sequence_no`、`trace_id` 和 `ai_message_citation` 足以保存会话事实，但不能单独解决 SSE 重连。正式联调前必须统一：

| 层 | 统一要求 |
|---|---|
| 请求 | `sessionId`、`message`、`productIds`、`mode`；受保护请求从认证上下文取 owner。 |
| 事件 | 以 `contracts/assistant-chat.md` 为准：`status`、`token`、`citations`、`toolCalls`、`done`。 |
| 重连 | 使用 `Last-Event-ID`/事件序号，最多 3 次重连，重复事件去重，终态只落一次。 |
| 状态 | `ANSWERED`、`REFUSED`、`DEGRADED` 必须分别映射到 UI 文案和恢复动作。 |
| 持久化 | 流完成后保存 message/citation/trace；重试不能重复消息。 |

## 7. 推荐与隐私对齐要求

- C01/C13 的“为你精选”“浏览与偏好推荐”只能在同意状态明确后启用个性化行为采集。
- 默认未同意或撤回同意：使用热门/规则/冷启动候选，不写 `VIEW/CART/BUY` 行为事实。
- C16 的“导出个人数据”“清除推荐行为”“注销”应分别有任务状态、审计记录、保留/匿名化规则；不能用前端 toast 代替后端结果。
- `mall_user_behavior` 完成迁移、同意版本写入和删除演练后，才能开放 ItemCF；之前只展示 Stub/规则推荐。

## 8. 交付顺序与验收门

| 阶段 | 先完成 | 页面联调 |
|---|---|---|
| S1-S2 | 认证/RBAC、Flyway、商品/分类/SKU/媒体 | B00-B04、C01-C04 |
| S3-S4 | ES 商品索引、购物车、地址、结算预览 | B05、C05-C06 |
| S5-S6 | 订单、库存预占、支付三表/模拟支付、履约 | C07-C09、B09-B13 |
| S7-S8 | 知识入库、Embedding、RAG、SSE、引用 | B06-B08、C11-C12 |
| S9 | 模型/Prompt、审计、健康、任务 | B21-B25 |
| S10 | 三个只读 MCP 工具 | C11/C12、B23 |
| S11-S12 | 导购、同意门、行为表、客服/评测 | C01/C13/C15、B14-B19 |

每个页面至少要有成功、加载、空态、无权限、依赖失败和可恢复动作；静态 HTML 中的本地 Mock 数据只能作为视觉验收材料，不能作为接口完成证据。

## 9. 最终判断

最新 UI 与最新交接包的**核心方向是一致的**，但还不能说“数据库和 UI 已完全对应”。真正阻断开发的不是页面布局，而是三个数据/契约问题：支付三表、推荐行为与同意门、AI SSE 事件协议。其次是四个页面超前或冲突点：账户资产、售后换货、MCP 工具数量、模型配置确定性。

因此建议当前项目状态写成：

```text
核心购物闭环：可进入工程实现准备
AI/RAG：结构可实现，SSE 契约待统一
支付：迁移前禁止生成最终代码
推荐/隐私：P1，行为表和同意门完成后再开采集
账户扩展：Mock/规划中，不计入已完成能力
交接包：Accept with rework，design-gate 未批准
```

