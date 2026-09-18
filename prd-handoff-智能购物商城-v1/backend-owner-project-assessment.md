# 《智能购物商城》后端负责人项目安排评估

> 评估视角：后端负责人
>
> 评估依据：当前 PRD 交接包、数据库设计、领域图、业务逻辑、接口契约、数据治理和 14 周 Delivery Plan。
>
> 使用的后端方法：Spring Boot 分层与事务模式、Node/服务端后端模式、REST API 设计规范。

> 联合评审补充：UI、数据库与后端排期的逐页映射见 [`ui-database-backend-review-v1.1.md`](./ui-database-backend-review-v1.1.md)。本文件与该联合评审均以本目录 v1.1 交接包为准。

## 1. 结论摘要

当前项目的后端技术方向总体合理，已经具备进入工程底座建设和 P0 实现准备的条件，但还不适合直接按照 S1-S12 全量并行开发。

当前状态建议标记为：

```text
架构方向：GREEN
需求与契约：AMBER
交易一致性：RED
外部模型配置：RED
数据库迁移准备：AMBER/RED
整体可开发性：AMBER
```

项目的主要问题不是技术选型错误，而是几个关键前置条件还没有完全锁定：

1. 外部 Chat API、Embedding API 和向量维度尚未最终确认。
2. 当前 SQL 与目标支付模型存在差异，旧的单表 `mall_payment` 不能直接满足新契约。
3. `mall_user_behavior` 仍属于目标迁移对象，不能提前接入正式推荐链路。
4. 统一错误模型、traceId、幂等、权限测试和 Outbox 基础设施不能等到后期补充。
5. 订单、库存和支付必须先作为一个完整交易闭环验证，不能只按页面功能拆开开发。
6. `design-gate.json` 仍为 `approved=false`，因此当前交接包还不是最终冻结基线。

## 2. 当前后端架构判断

建议继续采用模块化单体，而不是在毕业设计周期内拆分微服务。

```text
Identity / RBAC
        ↓
Catalog / Search
        ↓
Cart / Checkout / Order / Payment
        ↓
Inventory / Fulfillment / After-sale

Knowledge / Ingest
        ↓
RAG / SSE / Citation
        ↓
AI Guide / Read-only MCP / Recommendation

Governance / Audit / Jobs / Monitoring
```

### 2.1 推荐的代码分层

```text
api
  Controller、Request/Response DTO、参数校验

application
  用例编排、事务边界、权限上下文、幂等协调

domain
  聚合根、值对象、状态机、领域规则、不变量

infrastructure
  MyBatis-Plus PO/Mapper、ES、Redis、MinIO、外部 API 适配器
```

必须保持以下边界：

- PO 不等于领域 Entity。
- Controller 不直接访问 Mapper。
- Repository 只访问本域表。
- 跨域协作通过 Application Service 或 Outbox 事件完成。
- 订单、支付、库存、RAG、MCP 复杂逻辑禁止由代码生成器生成。

### 2.2 数据源职责

| 能力 | 权威来源 | 后端约束 |
|---|---|---|
| 用户、角色、地址、审计 | MySQL `sys_*` | 受保护接口只能从认证上下文获取主体 |
| 商品、SKU、购物车、订单、库存、履约 | MySQL `mall_*` | 价格、库存、订单状态必须回 MySQL 确认 |
| 商品搜索和知识召回 | Elasticsearch | 只作为可重建读模型，不能作为交易事实源 |
| 知识原文件和附件 | MinIO + `sys_file_object` | 先对象存储和 hash，再写业务元数据 |
| 会话、引用、Trace、评测 | MySQL `ai_*` | 会话消息追加写，引用保留快照 |
| 短期会话、限流、结算预览 | Redis | 必须有 TTL，丢失不能破坏交易事实 |
| 推荐行为 | `mall_user_behavior` | 需用户同意，Redis 不能作为行为事实源 |
| 异步任务和索引状态 | `ops_*` | 必须支持重试、失败、死信和幂等消费 |

## 3. 身份、RBAC 与数据范围评估

### 3.1 当前方案评价

身份和权限规则是当前交接包中比较成熟的部分。已经明确游客、消费者、客服、商品运营、仓储履约、平台管理员和 AI 助手之间的边界，也明确了资源所有权和仓库数据范围。

每个受保护接口必须保持以下顺序：

```text
认证校验
→ 账号状态校验
→ 角色/权限校验
→ 数据范围校验
→ 对象存在性与状态校验
→ 字段、金额、数量、版本校验
→ 事务执行
```

### 3.2 必须落实的规则

- 不能信任请求体中的 `userId`、`ownerId`、订单金额或支付状态。
- 订单、地址、会话、工单查询必须在 Repository 条件中带 owner/scope。
- 仓储人员必须在查询和更新时带授权 `warehouseId`。
- 越权查询使用统一资源隐藏策略，避免泄露资源是否存在。
- `ACTIVE`、`LOCKED`、`DISABLED`、`PENDING_DELETE` 必须成为统一账号状态机。
- Refresh Token 使用 family 轮换；检测到重放后撤销整个 family。
- 手机号、收件人和地址使用应用层加密；精确查询使用 HMAC-SHA-256。
- 敏感字段不能出现在普通日志、DTO 和 Swagger 模型中。
- 审计日志只追加，不能由普通管理员物理删除。

### 3.3 S1 必须补齐的基础设施

S1 不能只做登录页面和几个权限注解，至少应交付：

- `CurrentPrincipal` 或等价认证上下文。
- 统一认证过滤器和账号状态校验。
- 角色、权限、数据范围的组合判断。
- owner/scope Repository 查询模板。
- 全局异常处理和统一错误响应。
- 权限拒绝、越权查询、锁定账号、刷新令牌重放测试。
- traceId 贯穿 HTTP、数据库、异步任务和外部调用。

## 4. 数据库和迁移评估

### 4.1 正确的数据库原则

当前数据库设计中以下原则应继续保留：

- MySQL 8.0 + InnoDB + `utf8mb4`。
- 时间统一使用 UTC 和 `DATETIME(3)`。
- 主键使用应用生成的 `BIGINT UNSIGNED`，对外使用独立业务号。
- 金额使用 `DECIMAL(12,2)`，支付内部同时保存 `amount_minor`。
- 状态使用 `VARCHAR(32)` + `CHECK`，不使用数据库 `ENUM`。
- 聚合根使用 `version` 乐观锁。
- 订单、支付、库存流水、引用、审计和行为日志禁止物理删除。
- JSON 只用于扩展属性和供应商原始响应摘要，不能替代核心关联列。

### 4.2 当前 SQL 与目标模型的差异

| 差异 | 当前状态 | 必须动作 |
|---|---|---|
| 支付模型 | 当前存在单表 `mall_payment` | 通过 Flyway 拆为 Intent/Attempt/Callback，或提供等价父子表方案 |
| 推荐行为 | `mall_user_behavior` 尚未落地 | P1 新增，并包含 consent/source/retention 字段 |
| 模型供应商 | 历史种子中仍有 Ollama | 迁移为外部 API 配置，密钥只来自环境变量 |
| Embedding 维度 | 当前建议 1024，但尚未冻结 | 建索引前确认，改变维度时新建 index 和 alias |
| 生成代码 | 目标表可能还未全部迁移 | 先迁移、再生成，禁止根据旧表直接生成最终代码 |

### 4.3 生成器使用边界

继续采用 MyBatis-Plus FastAutoGenerator 3.5.17，但只生成：

- PO/Entity。
- Mapper 接口。
- Mapper XML 基础映射。
- 少量字段常量和状态常量。

不得生成：

- Controller。
- DTO。
- Application Service。
- Domain Entity 和状态机。
- 订单、库存、支付、RAG、MCP 业务流程。

推荐工作流：

```text
Flyway migration
→ 空库迁移验证
→ FastAutoGenerator
→ PO/Mapper 编译检查
→ 手写 application/domain/api
→ Testcontainers 集成测试
```

## 5. 订单、库存和支付评估

这是整个项目的最高风险路径，应按 RED 级别管理。

### 5.1 订单创建不变量

创建订单必须满足：

```text
用户 ACTIVE
AND 商品 ON_SALE
AND SKU ENABLED
AND 服务端价格有效
AND 授权仓库库存足够
AND 购物车项属于当前用户或当前设备
AND previewToken 未过期
```

客户端提交的金额、商品名称、库存、用户 ID 和订单状态全部只能作为输入提示，不能作为事实来源。

### 5.2 交易事务边界

订单创建事务内完成：

1. 校验结算项归属。
2. 重新读取 SKU、价格、状态和库存。
3. 按 `sku_id` 升序锁定库存。
4. 使用条件更新防止超卖。
5. 写订单主表。
6. 写地址快照。
7. 写订单项快照。
8. 写订单状态日志。
9. 写库存流水。
10. 保存订单幂等结果。

ES、Redis、MinIO、模型 API、MCP 和外部支付回调处理不能进入建单长事务。

### 5.3 支付模型

支付应保持三层语义：

| 对象 | 语义 |
|---|---|
| PaymentIntent | 某订单的一次支付生命周期和应付金额 |
| PaymentAttempt | 一次具体支付尝试，失败后可新建下一次 |
| PaymentCallback | 外部事件的追加记录，按 provider/event_id 去重 |

必须覆盖以下测试：

- 同一 `Idempotency-Key` 重复 10 次只创建一个 PaymentAttempt。
- 同一支付回调重复 10 次只推进一次订单。
- 篡改金额、币种、订单归属和过期 intent 均失败。
- 支付失败不覆盖历史 attempt。
- 支付超时关闭订单时，库存释放必须幂等。
- 未知、重复和越级状态迁移统一返回 409。

### 5.4 需要统一的状态命名

当前文档中订单异常状态同时出现了 `CANCELLED` 和 `PAYMENT_FAILED` 等语义，建议在编码前确定唯一规范：

```text
PENDING_PAYMENT
→ PAID
→ PICKING
→ SHIPPED
→ COMPLETED

PENDING_PAYMENT
→ PAYMENT_FAILED / CANCELLED
```

如果 `PAYMENT_FAILED` 只是支付结果而不是订单终态，应将其留在 PaymentIntent/Attempt 层，订单仍按 `CANCELLED` 或专门的订单异常状态处理，避免一个状态字段承载两套语义。

## 6. 搜索、知识库和 RAG 评估

### 6.1 搜索

当前“ES 负责召回，MySQL 负责事实确认”的边界正确。

必须保证：

- 商品未发布或已下架时不进入公开索引。
- ES 故障时返回明确的 `DEPENDENCY_UNAVAILABLE`，不静默全表扫描 MySQL。
- 搜索结果使用稳定排序，建议增加 `createdAt + id` 作为 tie-breaker。
- `pageSize` 设置上限，防止大分页拖垮 ES。
- 商品列表中的库存和价格提示必须定义刷新预算，不能套用统一缓存 TTL。
- 索引写入必须携带版本，旧事件不得覆盖新版本。

### 6.2 知识入库

知识流程应保持：

```text
UPLOADED
→ PARSING
→ INDEXING
→ ACTIVE
```

失败进入 `FAILED`，并记录可重试原因。

原文件流程：

```text
MinIO 保存对象
→ 记录 SHA-256、类型、大小和创建者
→ 解析和分块
→ Embedding
→ 写入版本化 ES index
→ 数量/hash/version 校验
→ 切换 active alias
```

只有校验通过的 ACTIVE 版本才能被 RAG 召回。

### 6.3 RAG 与 SSE

RAG 需要同时保存：

- sessionId。
- message seq。
- traceId。
- provider/model/modelVersion。
- promptVersion。
- indexVersion。
- citations 快照。
- 最终 outcome。

SSE 事件应保持：

```text
status(RETRIEVING)
→ status(GENERATING)
→ token*
→ citations/toolCalls
→ done
```

每个事件包含 `id`、`seq`、`traceId` 和 `data`。重连使用 Last-Event-ID 或等价游标，重复事件不能重复落库。

模型、ES 或 MCP 故障时只能返回 `DEGRADED` 或 `REFUSED`，不能用模型猜测动态事实。

## 7. MCP、推荐与数据治理评估

### 7.1 MCP

MCP 必须遵守：

- 只读白名单。
- 服务端执行 Schema 校验。
- 工具权限继承真实调用者，不由模型决定。
- 每个工具拥有独立超时、限流和审计。
- 结果必须带 `source` 和 `timestamp`。
- 不允许任意 SQL、写订单、支付、改库存或改权限。
- 超时和越权结果不能进入事实性 Prompt 上下文。

### 7.2 推荐

建议将 S11 拆成两条：

- S11A：AI 导购，属于 P1-Required。
- S11B：行为埋点和 ItemCF，属于 P1-Optional，依赖 consent gate 和行为表迁移。

无个性化同意时，只能使用热门、规则或非个性化召回；撤回同意后立即停止新采集。

### 7.3 数据治理

需要补齐：

- 地址和手机号的密钥管理方式。
- 数据导出、删除、匿名化流程。
- 注销用户对进行中订单和售后的处理规则。
- 行为数据保留期限。
- 日志脱敏和 Trace 数据保留期限。
- 被引用知识文件的归档和删除策略。

## 8. API 设计评估

当前接口资源划分基本合理，但在前后端联调前应统一一次契约。

### 8.1 建议统一的 API 规范

- 冻结是否使用 `/api/v1` 版本前缀。
- 资源名使用复数和 kebab-case。
- 创建资源使用 `201`，删除使用 `204`。
- 参数格式错误返回 `400`。
- 语义校验失败返回 `422`。
- 状态冲突、版本冲突和重复迁移返回 `409`。
- 未认证返回 `401`，已认证但无权限返回 `403`。
- 依赖不可用返回 `503` 或统一业务错误码。

建议统一成功响应：

```json
{
  "data": {},
  "meta": {},
  "traceId": "..."
}
```

建议统一错误响应：

```json
{
  "error": {
    "code": "ORDER_STOCK_CONFLICT",
    "message": "库存发生变化，请重新结算",
    "details": []
  },
  "traceId": "..."
}
```

错误消息不得包含密码、完整手机号、完整地址、API Key 或内部 SQL。

### 8.2 当前尚需补充的接口规则

- 游客临时购物车登录后的合并接口和冲突规则。
- `Idempotency-Key` 的作用域、过期时间和重放语义。
- 订单列表的分页上限和稳定排序。
- SSE 重连时客户端使用的游标字段。
- 404 资源隐藏策略的统一范围。
- ES、模型、MCP 故障时各接口的降级响应格式。

## 9. 异步、Outbox 与可观测性评估

异步能力不应只在 S9 作为后台页面出现，必须在 S1 建立后端基础。

### 9.1 Outbox 最小能力

- 业务事务内写入 Outbox 事件。
- Worker 使用锁或 `SKIP LOCKED` 抢占任务。
- 事件状态至少包含待处理、处理中、成功、失败、死信。
- 记录尝试次数、下次重试时间和最后错误。
- 消费者按 aggregate/version 幂等。
- 旧版本事件不能覆盖新版本索引。
- 支持人工重试和失败任务查询。

### 9.2 可观测性基线

所有切片都应具备：

- HTTP traceId。
- 结构化日志。
- 敏感字段脱敏。
- 关键事务耗时。
- 库存冲突计数。
- 幂等命中计数。
- Outbox 延迟、失败和死信计数。
- ES、模型、MinIO、MCP 调用耗时和失败率。
- SSE 首 token 延迟和重连次数。

S9 可以补齐管理页面和告警策略，但不能把这些基础字段留到 S9 才设计。

## 10. 对 S1-S12 排期的评估与重排

### 10.1 当前排期的主要问题

1. S9 才集中处理审计、健康和任务治理，时间偏晚。
2. S7 依赖 S3，但知识解析、分块和文件入库可以更早开始。
3. S4/S5 的交易风险高于普通功能切片，原计划时间偏紧。
4. S11 同时承载 AI 导购、行为埋点和 ItemCF，范围混杂。
5. OQ-01/OQ-02 没有作为独立的 S0 前置切片体现。

### 10.2 推荐排期

| 阶段 | 建议内容 | 说明 |
|---|---|---|
| S0 | 关闭模型、维度、支付迁移、API 版本和 Gate 决策 | 在 S1 前完成，不计入业务开发周 |
| S1 | 工程底座、认证、RBAC、错误模型、traceId、幂等、Flyway、Testcontainers | 建立所有后续模块共享的基础设施 |
| S2 | 分类、品牌、商品、SKU、媒体、商品发布校验 | 先打通 MySQL 事实模型 |
| S3 | 商品 Outbox、ES product index、关键词/语义搜索 | 搜索只返回公开读模型 |
| S4 | 购物车、地址、结算预览 | previewToken 只作短期校验，不能作交易事实 |
| S5 | 订单、库存预占、支付 Intent/Attempt/Callback | 与 S4 视为一个交易垂直切片，增加并发测试 |
| S6 | 履约、发货、物流 Mock、库存调整 | 明确 reserved/onHand 的扣减时机 |
| S7A | MinIO、文件 hash、解析、分块和知识版本 | 可在 S2 后开始，不必等待完整搜索 |
| S7B | Embedding、知识 ES index、数量/hash 校验和 alias 切换 | 依赖 OQ-02 和 ES 基础能力 |
| S8 | Spring AI RAG、SSE、引用、拒答和重连 | 依赖 S7B 和外部 Chat API |
| S9 | 模型/Prompt/MCP 管理、任务管理、告警、审计后台 | 后端基础在 S1 已存在，S9 交付管理面板 |
| S10 | 三个只读 MCP 工具 | 继承真实用户授权上下文，不赋予 AI 写权限 |
| S11A | AI 导购 | P1-Required，模型失败时降级为筛选表单 |
| S11B | Consent gate、行为埋点、ItemCF | P1-Optional，目标表迁移完成后再做 |
| S12 | 客服接管、FAQ、反馈、黄金集评测、答辩材料 | 最终验证和演示闭环 |

### 10.3 依赖关系调整

```text
S0
 ↓
S1 ──→ S2 ──→ S3 ──→ S4 ──→ S5 ──→ S6
 │       │      │
 │       └────→ S7A ──→ S7B ──→ S8
 │                              ↓
 └────→ S9 ───────────────→ S10 ──→ S11A
                                  └→ S11B
S8 + S9 ───────────────────────────────→ S12
```

## 11. 后端 P0/P1/P2 重排建议

### P0-Core

- 工程底座和环境启动。
- 认证、账号状态、RBAC、数据范围。
- Flyway 和目标数据库迁移。
- 统一错误、traceId、审计和幂等。
- 分类、品牌、商品、SKU、媒体。
- ES 商品索引和搜索。
- 购物车、地址、结算预览。
- 订单、库存、模拟支付。
- MinIO、知识入库、Embedding、知识索引。
- RAG、SSE、引用和拒答。

### P1-Required

- 履约、物流 Mock、库存调整。
- 模型和 Prompt 管理。
- 只读 MCP。
- AI 导购。
- 客服接管和 FAQ。
- 反馈、黄金集和质量评测。

### P1-Optional

- `mall_user_behavior`。
- ItemCF。
- 更复杂的个性化推荐。

### P2-Out

- 真实支付和退款。
- 真实物流面单。
- 复杂促销和营销规则引擎。
- 多智能体自主决策。
- 自动下单、自动退款。
- 生产级 A/B 实验平台。

## 12. 后端负责人下一步 10 项动作

- [ ] 关闭 OQ-01：确定 Chat API provider、model、限额、区域和保留政策。
- [ ] 关闭 OQ-02：确定 Embedding provider、model、语言支持和 dimension。
- [ ] 关闭 OQ-03：确认 MCP 是否只连接本地业务 Mock 且首期只读。
- [ ] 清理旧 SQL 和种子中的 Ollama 配置。
- [ ] 编写支付 Intent/Attempt/Callback Flyway migration。
- [ ] 增加 `mall_user_behavior` 的 P1 迁移设计。
- [ ] 冻结 API 版本、成功响应、错误响应和错误码命名。
- [ ] 冻结 `CurrentPrincipal`、权限和数据范围模型。
- [ ] 建立订单、库存、支付状态机和并发测试。
- [ ] 建立 Outbox、任务重试、死信、健康检查和 trace 指标。

## 13. 后端验收门槛

在宣布 P0 完成前，至少需要以下证据：

### 13.1 工程与迁移

- 新环境可通过 Docker Compose 启动。
- 空 MySQL 可完整执行 Flyway migration。
- 生成器连接错误数据库、缺少 migration 或目标文件已存在时会失败。
- MyBatis-Plus PO/Mapper 可编译，且不包含业务 Controller/Service。

### 13.2 身份与安全

- 过期 access token 返回 401。
- 有效登录但无权限返回 403。
- 他人订单、地址、会话无法读取。
- 未授权仓库库存无法读取或修改。
- 刷新令牌重放会撤销 family。
- 日志和 DTO 中不存在密码、完整手机号、地址和 API Key。

### 13.3 交易

- 重复建单只产生一个订单。
- 并发扣库存时库存不为负。
- 订单金额等于服务端重算结果。
- 地址和订单项快照不会受后续资料修改影响。
- 重复支付回调不会重复推进订单或扣减库存。
- 支付超时释放库存可重复执行且结果一致。

### 13.4 搜索和 AI

- 下架商品不出现在公开索引。
- 旧版本索引事件不能覆盖新版本。
- 失败知识版本不进入 active alias。
- 引用能够定位到 source/version/page/quote。
- 无证据问题返回拒答或澄清。
- SSE 重连不重复落库。
- 模型、ES 或 MCP 故障时进入明确降级状态。

### 13.5 评测和观测

- 商品不少于 500 条，知识分片不少于 2,000 条，演示容量可复现。
- 搜索 p95、RAG 首 token p95、并发搜索和 SSE 并发均有记录。
- 黄金集至少 20 条，并固定模型、Prompt、索引版本和 Top-K。
- Outbox 失败、重试和死信可查询。
- 关键请求可通过 traceId 串起 HTTP、数据库、异步任务和外部调用。

## 14. 已解决事项与待确认事项

### 已基本解决

- 模块化单体方向。
- MySQL、Elasticsearch、Redis、MinIO 的职责边界。
- RBAC、owner 和仓库数据范围原则。
- 订单快照、库存预占、支付幂等设计。
- RAG 的 ACTIVE 门禁、引用和拒答策略。
- SSE 事件和重连语义。
- MyBatis-Plus FastAutoGenerator 的生成边界。
- P0/P1/P2 的主要范围。

### 仍需项目负责人或指导教师确认

- Chat API 供应商、模型、限额和区域。
- Embedding API 供应商、模型和维度是否锁定为 1024。
- 是否在 Maven 工程中正式加入 MyBatis-Plus、MySQL Driver 和 Flyway。
- 生成代码放入 `src/main/generated` 还是独立 `backend-codegen` 模块。
- `mall_payment` 的兼容迁移方案。
- 目标迁移表是否已经真正落地。
- 是否统一采用 `Long + Instant + BigDecimal + JsonNode` 映射基线。
- 是否将 API 统一升级为 `/api/v1`。
- `design-gate.json` 何时由负责人或指导教师批准。

## 15. 最终判断

这个项目的后端规划已经足够支撑：

- 建立 Spring Boot 工程底座。
- 完成身份、权限和数据库迁移准备。
- 进入商品、搜索、购物车和订单 P0 开发。

但在以下事项完成前，不建议宣布“全量开发已锁定”：

```text
身份基线
+ 数据库迁移基线
+ 订单/库存/支付一致性
+ 外部模型配置
+ 可观测性和异步任务基线
```

建议当前项目阶段正式标记为：

> 后端实现准备阶段：允许开始 S0/S1 和 P0 基础设施；交易与 RAG 主链路需在关键决策关闭后进入开发；P1/P2 不提前侵入 P0。
