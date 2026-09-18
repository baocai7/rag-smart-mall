# 后端开发业务逻辑总览

## 0. 文档目的与使用方式

本文件把 `PRD.md` 的功能需求、`backend-owner-database-design.md` 的数据规则、`backend-owner-domain-diagrams.md` 的领域图统一为后端开发可执行的业务逻辑基线。

后端负责人开发时应按以下顺序使用：

1. 先确认请求主体、角色、数据范围和对象状态。
2. 再确认当前操作是否满足前置条件，以及需要推进哪些状态。
3. 在同一 MySQL 事务内完成事实写入；外部 API、ES、Redis、MinIO 和异步任务放在事务外。
4. 记录状态日志、审计日志和幂等结果。
5. 对失败、重复请求、并发冲突和降级路径编写可复现测试。

本文件不是代码实现说明，也不改变 PRD 的 P0/P1/P2 范围。`rag_smart_mall_schema.sql` 是当前数据库事实基线，实际包含 75 张表和 155 个外键关系；`mall_payment_intent`、`mall_payment_attempt`、`mall_payment_callback` 和 `mall_user_behavior` 是目标迁移对象，不代表当前 SQL 已经存在。

## 1. 系统边界和事实来源

| 数据或能力 | 权威来源 | 后端规则 |
|---|---|---|
| 用户、角色、地址、审计 | MySQL `sys_*` | 所有受保护接口从认证上下文取得主体；不能相信请求体中的 `userId` |
| 商品、SKU、购物车、订单、库存、履约、售后 | MySQL `mall_*` | ES 只用于展示和召回；结算、金额、库存和订单状态必须回 MySQL |
| 商品和知识读模型 | Elasticsearch | 由 Outbox + `ops_index_job` 异步构建；旧版本事件不得覆盖新版本 |
| 知识原文件和附件 | MinIO + `sys_file_object` | 先保存对象和 hash，再写元数据；被引用文件不能直接物理删除 |
| 知识版本、分片、会话、引用、Trace、评测 | MySQL `ai_*` | 只有 ACTIVE 且校验通过的知识版本可进入 active alias |
| 推荐行为 | 目标 MySQL `mall_user_behavior` | 需用户同意；追加写入，可重算 ItemCF；Redis 不是行为事实源 |
| 短期会话、限流、结算预览、推荐候选 | Redis | 必须有 TTL、失效策略和重建方式；丢失不能破坏交易事实 |
| Chat/Embedding | 外部 API | 通过 Spring AI adapter 调用；密钥只来自环境变量；本期不使用 Ollama |

## 2. 角色、功能和权限边界

### 2.1 角色清单

| 角色 | 身份来源 | 可负责的业务目标 | 不允许的行为 |
|---|---|---|---|
| 游客 | 无登录主体，使用设备临时标识 | 浏览已上架商品、关键词/语义搜索、公开知识问答、注册 | 创建正式订单、查看他人数据、使用个性化行为推荐 |
| 注册用户/消费者 | `sys_user`，状态必须为 `ACTIVE` | 维护本人资料和地址、购物车、结算、模拟支付、订单、售后、评价、AI 导购和反馈 | 修改商品/库存；查看他人订单、地址或会话；伪造支付成功 |
| 客服/智能运营专员 | 用户 + 客服角色 | 查看脱敏咨询队列、接管会话、回复工单、维护 FAQ、标记 AI 质量问题 | 直接改订单金额、支付状态、库存事实；查看完整收货地址 |
| 商品/内容运营 | 用户 + 商品/知识角色 | 分类、品牌、属性、SPU、SKU、媒体、商品发布、知识上传、版本发布 | 修改已完成订单快照；绕过审核发布缺少 SKU/媒体的商品 |
| 仓储/履约专员 | 用户 + 仓储角色 + 仓库范围 | 查看授权仓库库存、拣货、发货、物流事件、库存调整、退货入库 | 操作未授权仓库；直接修改订单支付状态；负库存调整 |
| 平台管理员 | 用户 + 管理员角色 | RBAC、用户状态、模型/Prompt/MCP、系统配置、任务、告警、审计 | 删除审计记录；禁用最后一个管理员；绕过高风险操作确认 |
| AI 助手 | 内部服务身份 | 意图识别、检索、生成、引用、拒答、只读 MCP、推荐编排 | 直接下单、支付、改库存、改权限；把无证据内容当事实 |
| 外部服务 | 服务凭据/网络边界 | 提供 Chat、Embedding、ES、MinIO 或 Mock 查询能力 | 未经授权访问业务库；将外部结果直接视为已校验业务事实 |

### 2.2 权限判定顺序

每个后端接口按以下顺序拒绝非法请求，顺序不可省略：

```text
请求进入
  -> 认证校验（缺失/过期 = 401）
  -> 账号状态校验（LOCKED/DISABLED/PENDING_DELETE = 403）
  -> 角色/权限校验（无操作权限 = 403）
  -> 数据范围校验（本人、授权仓库、工单范围）
  -> 对象存在性与状态校验（不存在 = 404；状态不允许 = 409）
  -> 字段、金额、数量和版本校验（格式或业务值错误 = 422）
  -> 执行事务
```

越权查询不应通过错误信息泄露资源是否存在。对于订单、地址、会话和工单，优先使用 `ownerId`、`userId`、`warehouseId` 和授权角色在 Repository 查询条件中完成隔离，而不是查询后再在 Controller 判断。

### 2.3 角色到功能串联

```mermaid
flowchart LR
    V[游客] --> DISCOVER[浏览/搜索/公开问答]
    DISCOVER --> REGISTER[注册并登录]
    REGISTER --> BUYER[消费者能力]
    BUYER --> CART[购物车/结算]
    CART --> ORDER[订单/模拟支付]
    ORDER --> FULFILL[仓储履约]
    FULFILL --> AFTER[售后/评价]
    BUYER --> GUIDE[AI 导购/推荐]
    GUIDE --> DISCOVER

    OP[商品/内容运营] --> CATALOG[商品与 SKU]
    OP --> KNOWLEDGE[知识与 FAQ]
    CATALOG --> DISCOVER
    KNOWLEDGE --> RAG[RAG 检索与回答]

    CS[客服/智能运营] --> TICKET[工单/人工接管]
    TICKET --> QUALITY[质量问题]
    QUALITY --> KNOWLEDGE

    ADMIN[平台管理员] --> GOVERN[权限/模型/Prompt/任务/审计]
    RAG --> GOVERN
    FULFILL --> GOVERN
```

## 3. 统一状态和可操作性规则

### 3.1 用户和会话

| 对象 | 当前状态 | 允许的关键操作 | 禁止操作 |
|---|---|---|---|
| `sys_user` | `ACTIVE` | 登录、购物、问答、下单 | 无 |
| `sys_user` | `LOCKED` | 仅等待解锁；不能登录或交易 | 创建订单、支付、写地址 |
| `sys_user` | `DISABLED` | 管理员启用 | 登录、交易、后台操作 |
| `sys_user` | `PENDING_DELETE` | 执行隐私清理流程 | 新建交易；恢复普通购物 |
| `ai_chat_session` | `ACTIVE` | 发消息、SSE 重连、反馈、转人工 | 已关闭会话继续追加业务消息 |
| `ai_chat_session` | `CLOSED` | 只读历史、重新创建会话 | 继续写入原会话 |
| `ai_chat_message` | `PENDING/STREAMING` | 由服务端推进到完成/失败/取消 | 客户端直接修改生成状态 |

### 3.2 商品、SKU 和可购买条件

商品被购买必须同时满足以下全部条件：

```text
用户主体存在且 sys_user.status = ACTIVE
  AND 商品 mall_product.status = ON_SALE
  AND SKU mall_sku.status = ENABLED
  AND SKU.product_id = 商品.id
  AND SKU 当前价格 >= 0
  AND 至少一个授权仓库存在足够可售库存
  AND 购物车项属于当前用户或当前设备临时购物车
  AND 结算时重新读取的商品、SKU、价格、库存仍然有效
```

以下任一情况均不得创建订单：商品为 `DRAFT`、`PENDING_REVIEW` 或 `OFF_SALE`；SKU 为 `DISABLED`；库存可售量不足；商品或 SKU 不存在；用户被锁定/禁用；购物车项不属于当前主体；结算预览已过期；价格或库存版本发生冲突。

商品发布前必须满足：分类和品牌有效、必填属性完整、至少一个 `ENABLED` SKU、主图/必要媒体有效、审核条件通过。商品下架只阻止新购物，不删除历史订单和订单快照；已有待支付订单必须按取消/超时规则处理。

### 3.3 购物车、结算和订单状态

```mermaid
stateDiagram-v2
    [*] --> CART_ACTIVE
    CART_ACTIVE --> CART_ABANDONED: 用户放弃或过期
    CART_ACTIVE --> CART_CHECKED_OUT: 订单创建成功

    [*] --> PENDING_PAYMENT
    PENDING_PAYMENT --> PAID: 金额/归属校验通过的支付成功回调
    PENDING_PAYMENT --> CANCELLED: 用户取消或支付超时
    PAID --> PICKING: 仓储开始拣货
    PICKING --> SHIPPED: 发货信息和商品明细完整
    SHIPPED --> COMPLETED: 用户确认收货或自动完成
    PAID --> AFTER_SALE: 售后申请通过
    SHIPPED --> AFTER_SALE: 售后申请通过
    AFTER_SALE --> COMPLETED: 售后处理结束且订单保留
    AFTER_SALE --> CANCELLED: 退款/退货完成
```

订单状态迁移必须由后端状态机统一执行，并追加 `mall_order_status_log`。任何未知迁移、重复迁移或越级迁移返回 409；状态日志不能被覆盖。

### 3.4 支付状态

当前 SQL 的 `mall_payment` 状态为 `INIT/PROCESSING/SUCCESS/FAILED/CANCELLED`。目标契约拆成三种语义：

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PROCESSING: 创建一次 PaymentAttempt
    PROCESSING --> SUCCEEDED: 回调金额/归属/签名校验通过
    PROCESSING --> FAILED: 明确失败
    PROCESSING --> EXPIRED: 超时
    CREATED --> CANCELED: 主动取消
    FAILED --> PROCESSING: 新建下一次 attempt
```

- `PaymentIntent` 固定订单应付金额和当前支付生命周期。
- `PaymentAttempt` 是一次模拟支付尝试，失败后可创建新尝试，历史结果不可覆盖。
- `PaymentCallback` 是追加型外部事件，以 `(provider,event_id)` 去重。
- 支付成功只能把当前订单从 `PENDING_PAYMENT` 推进到 `PAID`，不能重复扣库存、重复创建订单或由客户端直接提交“已支付”。

## 4. 各角色的详细功能与业务逻辑

### 4.1 游客

| 功能 | 前置条件 | 后端处理 | 结果/限制 |
|---|---|---|---|
| 浏览分类和商品 | 商品为 `ON_SALE` | 从 ES 读取展示字段，必要时返回同步状态 | 只返回公开字段；ES 不可用返回明确降级 |
| 搜索商品 | 查询长度、过滤字段合法 | BM25、kNN、RRF 和结构化过滤 | 不全表扫描 MySQL；动态库存需实时查询 |
| 公开问答 | 会话使用设备 hash 或临时 session | 仅召回 ACTIVE 知识；无证据则拒答/澄清 | 不返回订单、个人资料或未发布知识 |
| 注册 | 登录标识未占用 | BCrypt 哈希密码，创建 `ACTIVE` 用户并写审计 | 重复注册 409；不创建半成品数据 |

游客可以把商品加入临时购物车，但不能提交正式订单；登录后只能在明确提示下合并，合并后重新校验 SKU、数量、价格和库存。

### 4.2 注册用户/消费者

#### 账户和地址

- 只能修改本人非敏感资料；敏感字段脱敏返回。
- 地址新增、编辑、删除和默认设置必须带 `user_id` 条件；默认地址同一用户最多一个。
- 订单创建时将联系人、电话、地区和详细地址写入 `mall_order_address` 快照；后续地址修改不得影响历史订单。
- 账号注销前检查进行中的订单和售后；注销后停止新交易，并按数据治理规则脱敏或删除非必要数据。

#### 购物车到订单

1. 加购：校验商品 `ON_SALE`、SKU `ENABLED`、数量范围和购物车归属。
2. 查看购物车：重新读取 MySQL 的价格、上下架状态和库存，标记涨价、下架、缺货等失效原因。
3. 结算预览：校验选中项属于当前用户，读取地址、SKU、库存和价格，生成 10 分钟 `previewToken`。
4. 提交订单：校验 token 和 `Idempotency-Key`；同一 `user_id + idempotency_key` 只返回一个订单。
5. 预占库存：按 `sku_id` 升序锁定库存，条件更新 `reserved + quantity <= on_hand`；任一 SKU 失败则整体回滚。
6. 写入事实：同一事务写订单、地址快照、订单项快照、状态日志、库存流水；客户端金额、商品名称和库存全部不可信。
7. 支付：创建 PaymentIntent/模拟支付；回调按 provider 和 event_id 幂等处理。
8. 订单后续：支付成功进入 `PAID`，仓储处理后进入 `PICKING -> SHIPPED -> COMPLETED`；取消或超时必须幂等释放预占量。

#### 消费者可以购买什么

消费者可以买：当前可见、已上架商品中的 `ENABLED` SKU，且授权仓库存在足够库存。

消费者不能买：草稿/审核中/已下架商品、禁用 SKU、缺货 SKU、已失效购物车项、价格或库存校验失败的 SKU、属于他人的购物车项。

### 4.3 商品/内容运营

#### 商品发布链路

```mermaid
sequenceDiagram
    participant O as 商品运营
    participant API as Catalog API
    participant DB as MySQL
    participant OB as Outbox
    participant J as Index Job
    participant ES as Elasticsearch

    O->>API: 创建/编辑分类、商品、SKU、媒体
    API->>DB: 校验权限、字段、版本和关联关系
    O->>API: 提交审核/发布
    API->>DB: 校验 ON_SALE 前置条件
    API->>DB: 更新 product + 写 PRODUCT_UPSERT
    API-->>O: 返回商品版本
    OB->>J: 投递未发布事件
    J->>DB: 读取最新商品事实
    J->>ES: 写 product_v{n}
    J->>DB: 记录 count/version/status
```

发布前置条件：分类和品牌未停用、必填属性完整、至少一个 `ENABLED` SKU、展示媒体有效、审核状态允许发布。运营可以下架商品，但不得删除被订单引用的 SKU、商品快照或已引用知识。

#### 知识和 FAQ

- 原文件先进入 MinIO，记录文件类型、大小、SHA-256 和创建者。
- 知识版本流程为 `UPLOADED -> PARSING -> INDEXING -> ACTIVE`，任何解析、Embedding、ES 或 hash 校验失败进入 `FAILED`。
- 只有 ACTIVE 版本切换到 `knowledge_active` alias；草稿、失败和旧版本不得召回。
- FAQ 采用主记录 + 版本记录；同一 FAQ 同时只能有一个 ACTIVE 版本。
- 发布、回滚、停用和索引重建都必须写审计并记录操作者。

### 4.4 仓储/履约专员

| 操作 | 前置状态/权限 | 事务规则 |
|---|---|---|
| 查看库存 | 仓库属于用户授权范围 | 只返回授权仓库；可售量 = `on_hand - reserved` |
| 开始拣货 | 订单 `PAID` | 订单推进到 `PICKING`，写状态日志 |
| 发货 | 订单 `PICKING`，商品明细、承运商和单号完整 | 扣减/确认库存，创建 Shipment 和事件，推进 `SHIPPED` |
| 物流事件 | Shipment 存在且未关闭 | 事件只追加，不覆盖历史轨迹 |
| 库存调整 | 有仓库权限，原因必填，版本匹配 | 乐观锁/条件更新，写前后数量、操作者和原因；余额不得为负 |
| 退货入库 | 售后已审核通过 | 入库动作与售后事件关联；未审核不得入库 |
| 异常处理 | 订单/物流异常存在 | `OPEN -> PAUSED -> RESOLVED/CLOSED`；必要时转客服 |

仓储人员不能改变支付结果、订单金额、用户权限或未授权仓库的库存。

### 4.5 客服/智能运营专员

```mermaid
flowchart TD
    Q[用户问题或低置信度回答] --> DECIDE{需要人工?}
    DECIDE -->|否| AI[继续 RAG 回答]
    DECIDE -->|是| CREATE[创建 CS Ticket]
    CREATE --> PAUSE[会话 ai_paused=1]
    PAUSE --> HANDLE[客服接管并追加 Ticket Event]
    HANDLE --> REPLY[发送脱敏人工回复]
    REPLY --> CLOSE{问题解决?}
    CLOSE -->|否| HANDLE
    CLOSE -->|是| RESOLVE[工单 RESOLVED/CLOSED]
    AI --> FEEDBACK[用户反馈/Trace]
    FEEDBACK --> ISSUE[AI Quality Issue]
    ISSUE --> FAQ[修订知识、FAQ、Prompt 或工具]
    FAQ --> EVAL[黄金集回归评测]
```

- 客服只能读取工单关联的最小脱敏订单摘要，不能读取完整地址、支付凭证或修改订单事实。
- 接管时必须暂停当前会话 AI，避免 AI 与人工同时回复。
- 客服回复写入 `cs_ticket_event` 和会话消息时间线，不能覆盖历史消息。
- 用户负反馈、引用错误、工具失败和过期知识可以创建 `ai_quality_issue`，由客服/管理员分配、解决并回归评测。
- FAQ 发布仍需版本状态控制，客服的编辑行为不能直接替换 ACTIVE 版本。

### 4.6 平台管理员

管理员负责平台治理，不代表可以绕过领域规则：

- 用户和角色：分配角色、启停账号、重置凭证；不能禁用最后一个管理员。
- 模型和 Prompt：维护外部 Chat/Embedding API 配置、模型档案和 Prompt 版本；密钥不得落库明文。
- MCP 工具：启用工具、发布工具 schema、绑定角色；首期只允许只读工具。
- 索引任务：查看失败、重试、全量重建和切换 alias；高风险任务需要确认文本和审计。
- 系统运维：健康检查、告警、备份/恢复、缓存清理；不能把运维操作当成业务状态迁移。
- 审计：只能追加审计记录，不能删除或覆盖历史记录。

### 4.7 AI 助手和外部服务

AI 请求必须经过以下路由：

```mermaid
flowchart TD
    Q[用户问题] --> AUTH{会话/主体有效?}
    AUTH -->|否| ANON[游客隔离会话]
    AUTH -->|是| USERCTX[加载 ownerId/角色/会话上下文]
    ANON --> INTENT[意图识别]
    USERCTX --> INTENT
    INTENT --> ROUTE{问题类型}
    ROUTE -->|稳定知识| HYBRID[BM25 + kNN + RRF]
    ROUTE -->|商品选购| GUIDE[槽位提取/澄清/商品检索]
    ROUTE -->|价格库存订单配送| MCP[授权只读 MCP]
    HYBRID --> POLICY[证据策略]
    GUIDE --> POLICY
    MCP --> POLICY
    POLICY -->|证据充分| CHAT[外部 Chat API]
    POLICY -->|证据不足/工具失败| REFUSE[拒答/澄清/降级]
    CHAT --> OUTPUT[回答 + 引用 + trace]
    REFUSE --> OUTPUT
```

AI 不能执行下单、支付、改库存、改权限、删除知识等命令。动态事实必须来自当前业务查询或只读 MCP；静态知识回答必须带 source/version/page/quote 等引用快照。模型超时、ES 故障或工具失败时返回可理解的降级结果，并记录 trace，不得编造结果。

## 5. 关键业务流程串联

### 5.1 购买完整链路

```mermaid
sequenceDiagram
    autonumber
    participant U as 消费者
    participant API as Commerce API
    participant DB as MySQL
    participant PAY as 模拟支付
    participant W as 仓储

    U->>API: 浏览/搜索并选择 SKU
    API->>DB: 校验 ON_SALE、ENABLED、用户/购物车归属
    U->>API: 结算预览
    API->>DB: 读取价格、地址、可售库存
    API-->>U: previewToken（10 分钟）
    U->>API: 提交订单 + Idempotency-Key
    API->>DB: 重复键查询
    API->>DB: 按 sku_id 顺序锁库存
    API->>DB: 写订单、快照、库存流水、状态日志
    DB-->>API: commit
    API-->>U: PENDING_PAYMENT
    U->>API: 创建支付/确认支付
    API->>PAY: PaymentIntent + Attempt
    PAY-->>API: 可重复 Callback
    API->>DB: provider + event_id 幂等处理
    API->>DB: PENDING_PAYMENT -> PAID
    W->>API: 开始拣货/发货
    API->>DB: PICKING -> SHIPPED -> COMPLETED
    U->>API: 售后/评价
```

关键不变量：金额和库存只从 MySQL 读取；重复建单返回原订单；任一 SKU 预占失败全部回滚；支付回调只推进一次；取消/超时释放预占一次；订单项和地址快照创建后不可被商品或地址编辑覆盖。

### 5.2 商品变更到搜索可见

```text
运营写商品事实
  -> MySQL product/SKU/version 更新
  -> 同一事务追加 PRODUCT_UPSERT 或 PRODUCT_DELETE Outbox
  -> ops_index_job 领取任务
  -> 装配最新商品文档
  -> 写入 product_v{n}
  -> 校验版本和文档数量
  -> 切换 product_active alias
  -> 记录成功/失败、耗时和重试
```

ES 尚未同步时，后台显示 stale 状态；商品交易仍以 MySQL 为准。订单和支付状态不写入当前商品 ES 读模型。

### 5.3 知识入库到 RAG 回答

```text
运营上传文件/FAQ
  -> MinIO 原文件 + source/version 元数据
  -> 解析、切分、hash
  -> 外部 Embedding API
  -> knowledge_chunk_v{n}
  -> 数量/hash/维度校验
  -> 切换 knowledge_active alias
  -> RAG 检索 ACTIVE 分片
  -> evidence policy 过滤
  -> Chat API 生成或拒答
  -> SSE 输出 answer_delta/citation/done
  -> 保存消息、引用快照、trace、retrieval hits
```

### 5.4 推荐链路

```mermaid
flowchart LR
    CONSENT{用户同意个性化?}
    CONSENT -->|否| RULE[热门/规则推荐]
    CONSENT -->|是| EVENT[view/click/cart/purchase/search]
    EVENT --> BEHAVIOR[(mall_user_behavior 目标 P1)]
    BEHAVIOR --> ITEMCF[ItemCF 离线计算]
    ITEMCF --> CACHE[(Redis cf:item:{itemId})]
    NEED[自然语言需求] --> SLOT[槽位提取]
    SLOT --> CONF{置信度足够?}
    CONF -->|否| ASK[最多 5 轮澄清]
    CONF -->|是| SEMANTIC[语义检索 + 结构化过滤]
    ASK --> SLOT
    CACHE --> MERGE[合并、去重、排序]
    SEMANTIC --> MERGE
    RULE --> MERGE
    MERGE --> FACT[回 MySQL 校验 ON_SALE/库存]
    FACT --> RESULT[推荐结果 + 理由 + fallback 标记]
```

关闭个性化后停止新行为采集；没有行为表迁移完成前，推荐只能使用规则或 Stub，不得把点击日志直接写入 Redis 作为正式事实。

## 6. 数据表与功能映射

| 功能链路 | 主要当前表 | 写入时机 | 关键关系/约束 |
|---|---|---|---|
| 登录与权限 | `sys_user`、`sys_role`、`sys_permission`、`sys_user_role`、`sys_auth_session` | 注册、登录、刷新、退出、授权 | 用户状态、角色状态、refresh 轮换和审计 |
| 地址 | `sys_user_address`、`mall_order_address` | 地址维护、建单 | 地址归属；订单地址不可变快照 |
| 商品 | `mall_category`、`mall_brand`、`mall_attribute`、`mall_product`、`mall_sku`、`mall_product_media` | 草稿、审核、发布、下架 | Product-SKU 一对多；公开只读仅 ON_SALE |
| 购物车 | `mall_cart`、`mall_cart_item` | 加购、改数量、勾选、合并 | Cart 属于用户/设备；结算前重新校验 |
| 订单 | `mall_order`、`mall_order_item`、`mall_order_status_log` | 建单、状态迁移 | 幂等键唯一；订单项/金额/地址快照 |
| 支付当前实现 | `mall_payment` | 模拟支付和兼容回调 | 当前单表；不能误当三层支付目标模型 |
| 支付目标迁移 | `mall_payment_intent`、`mall_payment_attempt`、`mall_payment_callback` | Flyway V3 | Intent/Attempt/Callback 分离，回调追加幂等 |
| 库存履约 | `mall_warehouse`、`mall_inventory`、`mall_inventory_log`、`mall_shipment`、`mall_shipment_item`、`mall_shipment_event` | 预占、释放、发货、物流 | 仓库范围；可售量不得为负；事件追加 |
| 售后评价 | `mall_order_exception`、`mall_after_sale*`、`mall_product_review`、`mall_review_media` | 异常、申请、审核、退货、评价 | 订单项归属、窗口、审核状态和附件权限 |
| 知识/RAG | `ai_knowledge_source`、`ai_knowledge_version`、`ai_knowledge_chunk`、`ai_chat_*`、`ai_message_citation`、`ai_trace`、`ai_retrieval_hit` | 入库、问答、引用、评测 | ACTIVE 门禁；引用快照；trace 可重放 |
| MCP/治理 | `ai_mcp_tool*`、`ai_mcp_call`、`ai_model_profile`、`ai_prompt_*`、`sys_audit_log` | 配置、调用、审计 | 只读 allowlist；工具 schema 和角色校验 |
| 客服/质量 | `cs_ticket`、`cs_ticket_event`、`ai_quality_issue` | 接管、回复、反馈、修复 | 同一会话活动工单唯一；消息和事件追加 |
| 异步索引/运维 | `ops_outbox_event`、`ops_index_job`、`ops_maintenance_job`、`ops_alert_event` | 事务后投递、重试、告警 | 当前 Outbox 只允许 PRODUCT/KNOWLEDGE 聚合 |

## 7. 后端分层和跨模块调用规则

```text
api
  -> application
      -> domain
          -> repository（本域表）
      -> integration（ES/Redis/MinIO/外部 API/MCP）
  -> event/worker（Outbox、索引、超时任务）
```

- Controller 只负责协议、认证上下文和参数格式，不承载状态机和事务业务。
- Application Service 编排用例、权限、事务和跨域调用顺序。
- Domain Service 负责商品可购买、库存预占、订单迁移、证据策略等规则。
- Repository 只访问本域表；跨域通过 Application Service、领域事件或只读查询协作。
- 外部系统调用使用 adapter，必须设置超时、重试上限、幂等键和降级结果。
- 生成器只生成 PO、Mapper、基础 CRUD 和 DTO 骨架；订单、库存、支付、RAG、权限和状态机逻辑必须人工实现。

## 8. 错误、幂等和并发统一规则

| 场景 | 返回/处理 | 必须保证 |
|---|---|---|
| 未认证 | 401 | 不泄露资源信息 |
| 无权限/越权 | 403 或资源隔离后的 404 | 服务端强制校验，不依赖前端隐藏 |
| 字段格式/范围错误 | 422 | 不写入半成品数据 |
| 状态不允许、库存冲突、预览过期 | 409 | 返回稳定业务错误码，可安全重试或提示用户 |
| ES/模型/MinIO 超时 | 503 或降级结果 | 记录 trace；不伪造库存/价格/引用 |
| 重复建单 | 返回原订单 | `user_id + idempotency_key` 唯一 |
| 重复支付回调 | 返回原处理结果 | `(provider,event_id)` 唯一，订单只推进一次 |
| 重复取消/释放库存 | 原操作幂等成功 | 库存流水和状态日志不重复扣减 |
| Outbox 重复消费 | 忽略旧版本或返回已处理 | 消费者按事件 ID/聚合版本幂等 |
| SSE 断线 | 使用 `Last-Event-ID` 重放未确认事件 | 事件序列稳定，终态只发送一次 |

## 9. 后端实现顺序和交付检查

### 9.1 推荐实现顺序

1. V1：用户、RBAC、文件、地址和审计。
2. V2：分类、品牌、属性、商品、SKU、仓库和库存。
3. V3：购物车、订单快照、状态日志、支付兼容/目标迁移、履约。
4. V4：知识源、版本、分片、模型档案、Prompt、索引任务。
5. V5：会话、消息、引用、Trace、Hybrid 检索、SSE 和 Outbox。
6. V6：MCP、推荐行为、客服接管、质量问题、黄金集和运维告警。

### 9.2 每个接口完成前的检查

- 是否明确主角色、数据范围和 ownerId？
- 是否明确对象允许的当前状态和目标状态？
- 是否重新从 MySQL 读取关键事实？
- 是否定义幂等键、并发控制和重复请求结果？
- 是否在正确的事务边界内写入状态、快照、流水和审计？
- 是否避免把外部 API、ES、Redis、MinIO 放进交易长事务？
- 是否定义 401、403、404、409、422、503 和降级结果？
- 是否为失败、超时、重试、补偿和死信提供可观测记录？
- 是否与当前 SQL 表、外键和迁移状态一致？
- 是否有对应的单元、集成、并发或端到端验收场景？

### 9.3 P0 完成判定

后端至少必须稳定复现以下闭环：

```text
注册/登录
  -> 浏览/搜索已上架且有库存的商品
  -> 选择有效 SKU 加入购物车
  -> 结算预览和服务端重算金额
  -> 幂等建单并预占库存
  -> 模拟支付和幂等回调
  -> PAID -> PICKING -> SHIPPED -> COMPLETED
```

同时必须稳定复现：

```text
运营上传知识
  -> 解析/切分/Embedding
  -> ES 版本索引和 alias 校验
  -> Hybrid 检索
  -> 有引用回答或无证据拒答
  -> SSE 重连和 Trace 审计
```

任何会导致库存为负、重复建单、越权订单读取、客户端伪造支付成功、草稿商品可购买、无证据回答动态事实的实现，都不能视为完成。

## 10. 与关联文档的关系

- 产品范围和需求编号：[`PRD.md`](PRD.md)
- 领域图、ER 图和关键时序：[`backend-owner-domain-diagrams.md`](backend-owner-domain-diagrams.md)
- 表结构、迁移和事务边界：[`backend-owner-database-design.md`](backend-owner-database-design.md)
- 数据所有权和缓存边界：[`data-model.md`](data-model.md)
- 角色权限矩阵：[`permission-matrix.md`](permission-matrix.md)
- 接口契约：[`contracts/checkout-order.md`](contracts/checkout-order.md)、[`contracts/payment.md`](contracts/payment.md)、[`contracts/knowledge-ingest.md`](contracts/knowledge-ingest.md)、[`contracts/assistant-chat.md`](contracts/assistant-chat.md)、[`contracts/recommendation.md`](contracts/recommendation.md)
- 当前 SQL：[`../rag_smart_mall_schema.sql`](../docs/08-数据库脚本/rag_smart_mall_schema.sql)

