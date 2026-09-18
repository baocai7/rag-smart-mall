# 后端负责人：功能关系、ER 图与业务逻辑图（v1.1）

> 本文件把 PRD 的功能模块、后端表结构和关键业务事务放在同一组图中。图按阅读任务拆分：先看全局功能依赖，再看交易/AI 分域 ER，最后看下单、知识入库、RAG 和推荐流程。

## 0. 图与数据基线

- MySQL 是用户、商品、库存、购物车、订单、支付、知识元数据和审计的事实源。
- Elasticsearch 只保存商品和知识分片的可重建读模型；Redis 只保存短期状态和缓存；MinIO 保存原始文件。
- 当前 SQL 中支付表仍是 `mall_payment` 单表；PRD v1.1 的目标契约是 `PaymentIntent`、`PaymentAttempt`、`PaymentCallback` 三种语义，需通过后续 Flyway 迁移拆分或提供等价父子表，不能在图中误认为已经完成。
- `mall_user_behavior` 是 P1 推荐行为表，当前 SQL 尚未建表，图中以“目标表”标注；未完成迁移前只能使用 Stub，不得把行为写入正式推荐缓存。

## 1. 全局功能与数据流

```mermaid
flowchart LR
    U[普通用户] --> AUTH[认证与权限 M01]
    A[管理员/运营] --> ADMIN[运营后台与治理 M10/M11]

    AUTH --> CAT[商品目录 M02]
    CAT --> SEARCH[关键词/语义搜索 M03]
    SEARCH --> ES_P[(ES product_read)]
    CAT --> OUTBOX[(ops_outbox_event)]
    OUTBOX --> INDEXJOB[ops_index_job Worker]
    INDEXJOB --> ES_P
    CAT --> CART[购物车与结算 M04]
    CART --> TRADE[订单与支付 M04]
    TRADE --> INV[库存与履约 M05]
    TRADE --> AFTERSALE[售后与评价 M05]
    AFTERSALE --> CS[客服工单与人工接管 M09]

    ADMIN --> CAT
    ADMIN --> KB[知识库与版本 M06]
    ADMIN --> GOV[审计、健康、任务]
    KB --> OUTBOX

    KB --> MINIO[(MinIO 原文件)]
    INDEXJOB --> EMBED[外部 Embedding API]
    EMBED --> ES_K[(ES knowledge_active)]
    U --> RAG[RAG 问答 M07]
    RAG --> SEARCH
    RAG --> ES_K
    RAG --> CHAT[外部 Chat API]
    RAG --> MCP[只读 MCP M08]
    MCP --> LIVE[价格/库存/订单实时业务查询]
    RAG --> SSE[SSE + 引用 + trace]
    RAG --> CS

    U --> BEHAVIOR[行为采集 M12]
    BEHAVIOR --> REC[AI 导购/ItemCF 推荐 M12]
    REC --> CAT

    AUTH -.-> DB[(MySQL 事实库)]
    CAT -.-> DB
    CART -.-> DB
    TRADE -.-> DB
    INV -.-> DB
    KB -.-> DB
    RAG -.-> DB
    REC -.-> DB
    GOV -.-> DB
    CS -.-> DB
    RAG -.-> REDIS[(Redis 短期状态/缓存)]
    CART -.-> REDIS
```

### 1.1 功能依赖解释

| 上游功能 | 下游功能 | 依赖原因 | 不能绕过的事实 |
|---|---|---|---|
| M01 认证 | M04 订单、M10 后台 | 需要主体、角色和 ownerId | 任何受保护接口从认证上下文取主体，不能相信客户端 userId |
| M02 商品 | M03 搜索、M04 购物车、M06 知识 | 商品是搜索、交易和知识关联的主键 | 展示可读 ES，成交必须回 MySQL |
| M03 搜索 | M04 购物车、M07 RAG | 搜索返回候选商品或知识分片 | ES 故障不得静默全表扫描 MySQL |
| M04 订单 | M05 库存/履约 | 建单时预占库存，状态推进驱动履约 | 金额、SKU、库存以 MySQL 为准 |
| M05 售后 | M09 客服/质量 | 售后、异常订单和 AI 接管形成可追踪工单 | 工单不能直接绕过订单与库存状态机 |
| M06 知识入库 | M07 RAG | 只有 ACTIVE 且 VERIFY 通过的分片可召回 | 草稿、失败和旧版本不得进入 active alias |
| M07 RAG | M08 MCP | 动态事实不能由静态文档回答 | 价格、库存、订单、配送必须调用授权工具 |
| M12 行为 | M12 推荐 | ItemCF 需要同意后的行为事件 | 关闭个性化后停止采集，Redis 不是行为事实源 |
| 商品/知识 Outbox | ES/异步任务 | 商品和知识事务与可重建读模型同步解耦 | 当前 SQL 只允许 `PRODUCT/KNOWLEDGE` 聚合；订单不写 ES，消费者必须幂等 |

## 2. 核心交易 ER 图

```mermaid
erDiagram
    SYS_USER ||--o{ SYS_USER_ROLE : has
    SYS_ROLE ||--o{ SYS_USER_ROLE : grants
    SYS_ROLE ||--o{ SYS_ROLE_PERMISSION : owns
    SYS_PERMISSION ||--o{ SYS_ROLE_PERMISSION : contains
    SYS_USER ||--o{ SYS_AUTH_SESSION : refreshes
    SYS_USER ||--o{ SYS_USER_ADDRESS : owns

    MALL_CATEGORY ||--o{ MALL_PRODUCT : classifies
    MALL_BRAND |o--o{ MALL_PRODUCT : brands
    MALL_PRODUCT ||--|{ MALL_SKU : contains
    MALL_PRODUCT ||--o{ MALL_PRODUCT_MEDIA : displays
    SYS_FILE_OBJECT ||--o{ MALL_PRODUCT_MEDIA : stores

    SYS_USER ||--o{ MALL_CART : owns
    MALL_CART ||--o{ MALL_CART_ITEM : contains
    MALL_SKU ||--o{ MALL_CART_ITEM : selected

    SYS_USER ||--o{ MALL_ORDER : places
    MALL_ORDER ||--|| MALL_ORDER_ADDRESS : snapshots
    MALL_ORDER ||--|{ MALL_ORDER_ITEM : contains
    MALL_PRODUCT ||--o{ MALL_ORDER_ITEM : snapshots
    MALL_SKU ||--o{ MALL_ORDER_ITEM : snapshots
    MALL_ORDER ||--o{ MALL_ORDER_STATUS_LOG : records
    SYS_USER |o--o{ MALL_ORDER_STATUS_LOG : operates

    MALL_ORDER ||--o{ MALL_PAYMENT : pays_current_schema
    MALL_WAREHOUSE ||--o{ MALL_INVENTORY : stores
    MALL_SKU ||--o{ MALL_INVENTORY : stocked
    MALL_ORDER |o--o{ MALL_INVENTORY_LOG : changes
    MALL_SKU ||--o{ MALL_INVENTORY_LOG : logs
    MALL_WAREHOUSE ||--o{ MALL_INVENTORY_LOG : logs

    MALL_ORDER ||--o{ MALL_SHIPMENT : fulfills
    MALL_WAREHOUSE ||--o{ MALL_SHIPMENT : dispatches
    MALL_SHIPMENT ||--|{ MALL_SHIPMENT_ITEM : contains
    MALL_ORDER_ITEM ||--o{ MALL_SHIPMENT_ITEM : ships
    MALL_SHIPMENT ||--o{ MALL_SHIPMENT_EVENT : tracks

    MALL_ORDER ||--o{ MALL_ORDER_EXCEPTION : raises
    SYS_USER |o--o{ MALL_ORDER_EXCEPTION : owns
    MALL_ORDER ||--o{ MALL_AFTER_SALE : requests
    SYS_USER ||--o{ MALL_AFTER_SALE : submits
    MALL_AFTER_SALE ||--|{ MALL_AFTER_SALE_ITEM : contains
    MALL_ORDER_ITEM ||--o{ MALL_AFTER_SALE_ITEM : references
    MALL_AFTER_SALE ||--o{ MALL_AFTER_SALE_ATTACHMENT : attaches
    SYS_FILE_OBJECT ||--o{ MALL_AFTER_SALE_ATTACHMENT : stores
    MALL_AFTER_SALE ||--o{ MALL_AFTER_SALE_EVENT : records
    SYS_USER |o--o{ MALL_AFTER_SALE_EVENT : operates

    MALL_ORDER_ITEM ||--o| MALL_PRODUCT_REVIEW : verifies
    SYS_USER ||--o{ MALL_PRODUCT_REVIEW : writes
    MALL_PRODUCT ||--o{ MALL_PRODUCT_REVIEW : receives
    MALL_PRODUCT_REVIEW ||--o{ MALL_REVIEW_MEDIA : contains
    SYS_FILE_OBJECT ||--o{ MALL_REVIEW_MEDIA : stores
```

### 2.1 交易关键字段关系

```mermaid
flowchart TB
    USER[sys_user.id] --> CART[mall_cart.user_id]
    CART --> CI[mall_cart_item.cart_id]
    CI --> SKU[mall_sku.id]
    SKU --> INV[mall_inventory.sku_id + warehouse_id]
    USER --> ORDER[mall_order.user_id + idempotency_key]
    ORDER --> OA[mall_order_address 快照]
    ORDER --> OI[mall_order_item 商品/SKU/价格快照]
    OI --> LOG[mall_inventory_log.order_id]
    ORDER --> PAY[mall_payment 当前单表]
    ORDER --> STATUS[mall_order_status_log]
    ORDER --> SHIP[mall_shipment]
    SHIP --> SHIP_ITEM[mall_shipment_item]

    CHECK[结算] -->|重新读取| SKU
    CHECK -->|条件更新 reserved <= on_hand| INV
    CHECK -->|同一事务写入| ORDER
    CHECK -->|同一事务写入| OI
    CHECK -->|同一事务写入| LOG
```

### 2.2 支付目标 ER 图（迁移后，不是当前 SQL）

```mermaid
erDiagram
    MALL_ORDER ||--o| MALL_PAYMENT_INTENT : has
    MALL_PAYMENT_INTENT ||--o{ MALL_PAYMENT_ATTEMPT : retries
    MALL_PAYMENT_INTENT ||--o{ MALL_PAYMENT_CALLBACK : receives
    MALL_PAYMENT_ATTEMPT |o--o{ MALL_PAYMENT_CALLBACK : correlates
```

- `PaymentIntent` 表达“这个订单要支付多少钱”，同一订单首期最多一个有效意图。
- `PaymentAttempt` 表达一次调用渠道的尝试；相同幂等键返回原尝试，失败后允许创建新 attempt。
- `PaymentCallback` 是追加型外部事件，以 `(provider,event_id)` 去重，只有校验金额、归属和当前状态后才推进 Intent 和订单。
- 当前 SQL 的 `mall_payment` 只能作为旧数据来源或兼容视图，不能同时承担上述三类生命周期。

## 3. AI、知识与 RAG ER 图

```mermaid
erDiagram
    MALL_PRODUCT |o--o{ AI_KNOWLEDGE_SOURCE : relates
    SYS_USER ||--o{ AI_KNOWLEDGE_SOURCE : creates
    AI_KNOWLEDGE_SOURCE ||--|{ AI_KNOWLEDGE_VERSION : versions
    SYS_FILE_OBJECT |o--o{ AI_KNOWLEDGE_VERSION : originals
    AI_MODEL_PROFILE |o--o{ AI_KNOWLEDGE_VERSION : embeds
    AI_KNOWLEDGE_VERSION ||--o{ AI_KNOWLEDGE_CHUNK : splits
    AI_KNOWLEDGE_SOURCE ||--o{ AI_KNOWLEDGE_CHUNK : traces

    AI_FAQ ||--|{ AI_FAQ_VERSION : versions
    AI_KNOWLEDGE_VERSION |o--o{ AI_FAQ_VERSION : publishes

    SYS_USER |o--o{ AI_CHAT_SESSION : owns
    MALL_PRODUCT |o--o{ AI_CHAT_SESSION : scopes
    AI_CHAT_SESSION ||--|{ AI_CHAT_MESSAGE : contains
    AI_CHAT_MESSAGE ||--o{ AI_MESSAGE_CITATION : cites
    AI_KNOWLEDGE_SOURCE |o--o{ AI_MESSAGE_CITATION : source
    AI_KNOWLEDGE_VERSION |o--o{ AI_MESSAGE_CITATION : version
    AI_KNOWLEDGE_CHUNK |o--o{ AI_MESSAGE_CITATION : chunk
    AI_CHAT_MESSAGE ||--o| AI_MESSAGE_FEEDBACK : receives

    AI_CHAT_SESSION |o--o{ AI_TRACE : traces
    AI_CHAT_MESSAGE |o--o{ AI_TRACE : produces
    AI_MODEL_PROFILE |o--o{ AI_TRACE : uses
    AI_PROMPT_TEMPLATE ||--|{ AI_PROMPT_VERSION : versions
    AI_PROMPT_VERSION |o--o{ AI_TRACE : prompts
    AI_TRACE ||--o{ AI_RETRIEVAL_HIT : records
    AI_KNOWLEDGE_CHUNK |o--o{ AI_RETRIEVAL_HIT : retrieves
    AI_TRACE |o--o{ AI_MCP_CALL : invokes
    AI_MCP_TOOL ||--o{ AI_MCP_CALL : tool
    AI_MCP_TOOL_VERSION ||--o{ AI_MCP_CALL : schema

    AI_EVAL_DATASET ||--|{ AI_EVAL_CASE : contains
    AI_EVAL_CASE ||--o{ AI_EVAL_CASE_SOURCE : expects
    AI_KNOWLEDGE_SOURCE ||--o{ AI_EVAL_CASE_SOURCE : expected_source
    AI_EVAL_DATASET ||--o{ AI_EVAL_RUN : runs
    AI_EVAL_RUN ||--|{ AI_EVAL_RESULT : results
    AI_EVAL_CASE ||--o{ AI_EVAL_RESULT : scores
    AI_TRACE |o--o{ AI_EVAL_RESULT : evidence
```

### 3.1 客服与 AI 质量闭环 ER 图

```mermaid
erDiagram
    AI_CHAT_SESSION ||--o{ CS_TICKET : escalates
    MALL_ORDER |o--o{ CS_TICKET : concerns
    SYS_USER |o--o{ CS_TICKET : requests
    SYS_USER |o--o{ CS_TICKET : handles
    CS_TICKET ||--o{ CS_TICKET_EVENT : records
    AI_CHAT_MESSAGE |o--o{ CS_TICKET_EVENT : replies
    SYS_USER |o--o{ CS_TICKET_EVENT : operates

    AI_CHAT_MESSAGE ||--o| AI_MESSAGE_FEEDBACK : receives
    AI_TRACE ||--o{ AI_QUALITY_ISSUE : exposes
    AI_MESSAGE_FEEDBACK |o--o{ AI_QUALITY_ISSUE : triggers
    AI_KNOWLEDGE_SOURCE |o--o{ AI_QUALITY_ISSUE : repairs
    SYS_USER |o--o{ AI_QUALITY_ISSUE : owns
```

闭环为：低置信度/用户请求转人工 -> 创建工单并暂停该会话 AI -> 客服追加事件和回复 -> 反馈或 trace 生成质量问题 -> 修订知识/Prompt/工具 -> 黄金集回归 -> 通过后重新发布。工单处理只能读取脱敏订单摘要，不能直接替代订单、支付或库存命令。

### 3.2 RAG 事实边界

```mermaid
flowchart LR
    FILE[原文件] --> MINIO[(MinIO)]
    FILE --> SRC[ai_knowledge_source]
    SRC --> VER[ai_knowledge_version]
    VER --> CHUNK[ai_knowledge_chunk]
    CHUNK --> EMBED[外部 Embedding API]
    EMBED --> ES[(knowledge_chunk_v*)]
    ES --> VERIFY{数量/hash/版本校验}
    VERIFY -->|通过| ACTIVE[knowledge_active alias]
    VERIFY -->|失败| FAILED[FAILED + 可重试]
    ACTIVE --> RETRIEVE[BM25 + kNN + RRF]
    RETRIEVE --> POLICY[evidence-policy 判定]
    POLICY -->|有证据| CHAT[外部 Chat API]
    POLICY -->|证据不足| REFUSE[拒答/澄清]
    CHAT --> MSG[ai_chat_message]
    CHAT --> CIT[ai_message_citation 快照]
    CHAT --> TRACE[ai_trace + ai_retrieval_hit]
```

## 4. 下单与支付业务逻辑

```mermaid
sequenceDiagram
    autonumber
    participant C as 前端
    participant API as Trade API
    participant DB as MySQL
    participant INV as Inventory Service
    participant PAY as 模拟支付

    C->>API: POST /api/v1/orders + Idempotency-Key
    API->>DB: 查询 user/cart/SKU/当前价格/库存
    DB-->>API: 服务端事实
    API->>DB: 按 sku_id 顺序锁定 inventory
    DB-->>API: 条件预占结果
    API->>DB: 同一事务写 order/address/items/status_log/inventory_log
    DB-->>API: commit
    API-->>C: 201 + PENDING_PAYMENT order
    C->>API: 创建/确认支付
    API->>PAY: PaymentIntent/模拟支付请求
    PAY-->>API: callback/event（可重复）
    API->>DB: 以 provider+event_id 幂等处理
    API->>DB: PENDING_PAYMENT -> PAID
    DB-->>API: commit
    API-->>C: 支付结果 + order status
```

### 4.1 下单不变量

1. 客户端金额、库存和商品状态全部不可信；建单前重新从 MySQL 读取。
2. 相同 `user_id + idempotency_key` 只能得到一个订单。
3. 多 SKU 按 `sku_id` 升序加锁，避免死锁；任一 SKU 预占失败则整体回滚。
4. ES、Redis、MinIO、模型 API、MCP 和支付回调处理不得进入建单长事务；订单和支付状态不写 ES。
5. 支付回调重复到达时只追加处理记录，不覆盖历史 attempt；订单状态只能按状态机迁移。

## 5. 知识入库与 RAG 问答业务逻辑

```mermaid
sequenceDiagram
    autonumber
    participant O as 运营人员
    participant API as Knowledge API
    participant DB as MySQL
    participant M as MinIO
    participant E as 外部 Embedding API
    participant J as Index Job Worker
    participant ES as Elasticsearch
    participant R as RAG Orchestrator
    participant L as 外部 Chat API
    participant S as SSE Client

    O->>API: 上传文档/提交 FAQ
    API->>M: 保存原文件
    API->>DB: source + version(UPLOADED)
    API->>DB: 创建 ops_index_job，version -> PARSING
    J->>DB: 领取任务，version -> INDEXING
    J->>E: 批量生成 embedding
    E-->>J: vectors + model/dimension
    J->>ES: 写入 knowledge_chunk_v{n}
    J->>DB: 写 chunk 登记、count/hash
    J->>J: 数量/hash/版本校验
    J->>ES: 切换 knowledge_active alias
    J->>DB: 事务标记 version -> ACTIVE，记录审计
    S->>R: 提交问题 + Last-Event-ID
    R->>ES: BM25 + kNN + RRF
    ES-->>R: 候选分片
    R->>R: evidence policy / 版本过滤 / 引用定位
    alt 动态事实问题
        R->>R: 调用白名单只读 MCP
    end
    R->>L: question + evidence + tool results
    L-->>R: 流式回答
    R-->>S: answer_delta / citation / done
    R->>DB: message + citation snapshot + trace + retrieval hits
```

## 6. 推荐与行为逻辑

```mermaid
flowchart TD
    CONSENT{用户允许个性化?}
    CONSENT -->|否| POPULAR[热门/规则推荐]
    CONSENT -->|是| EVENT[记录 view/click/cart/purchase/search]
    EVENT --> BEHAVIOR[(mall_user_behavior 目标 P1 表)]
    BEHAVIOR --> JOB[ItemCF 离线/定时计算]
    JOB --> CACHE[(Redis cf:item:{itemId})]
    USERQ[自然语言需求] --> GUIDE[AI 导购槽位提取]
    GUIDE --> CLARIFY{置信度足够?}
    CLARIFY -->|否| ASK[最多 5 轮澄清]
    CLARIFY -->|是| HYBRID[语义检索 + 过滤 + 库存/下架校验]
    ASK --> GUIDE
    CACHE --> MERGE[候选合并与去重]
    HYBRID --> MERGE
    MERGE --> EXPLAIN[生成推荐理由/来源]
    EXPLAIN --> FILTER[过滤下架、无库存和已购排除项]
    FILTER --> RESULT[推荐结果 + fallback 标记]
    RESULT --> TRACK[RECOMMENDATION_TRACKED]
```

## 7. 状态机总览

### 7.1 订单状态

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT
    PENDING_PAYMENT --> PAID: 支付成功
    PENDING_PAYMENT --> CANCELLED: 超时/用户取消
    PAID --> PICKING: 开始拣货
    PICKING --> SHIPPED: 模拟发货
    SHIPPED --> COMPLETED: 确认收货/自动完成
    PAID --> AFTER_SALE: 售后申请
    SHIPPED --> AFTER_SALE: 售后申请
    AFTER_SALE --> COMPLETED: 售后结束
    AFTER_SALE --> CANCELLED: 退款完成
```

### 7.2 知识版本状态

```mermaid
stateDiagram-v2
    [*] --> UPLOADED
    UPLOADED --> PARSING
    PARSING --> INDEXING
    PARSING --> FAILED
    INDEXING --> ACTIVE: 数量/hash/版本校验通过
    INDEXING --> FAILED: embedding/ES/校验失败
    FAILED --> PARSING: 重试
    ACTIVE --> DISABLED: 新版本替换/人工停用
    DISABLED --> [*]
```

### 7.3 支付目标契约

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PENDING
    PENDING --> SUCCEEDED: 幂等回调确认
    PENDING --> FAILED: 明确失败
    PENDING --> EXPIRED: 超时
    CREATED --> CANCELED: 主动取消
    FAILED --> PENDING: 新 attempt
```

> 当前 `rag_smart_mall_schema.sql` 仍只有 `mall_payment`；实现 v1.1 时应新增迁移和兼容视图/适配器，使当前表数据可以映射到上述三层支付语义。

## 8. 负责人到图和代码的对应关系

| 负责人 | 图中范围 | 代码/数据库交付 |
|---|---|---|
| 后端负责人 | 图 1、图 2、图 4、订单/知识状态机 | Flyway、PO/Mapper、事务 Service、状态机、Outbox、集成测试 |
| AI/RAG 负责人 | 图 3、图 5、图 6、RAG 状态机 | ES mapping、Embedding/Chat adapter、evidence policy、引用/trace、黄金集 |
| 安全负责人 | 图 1 的 AUTH、图 2 的 RBAC/地址、审计关系 | Spring Security、ownerId、加密、脱敏、越权测试 |
| 运维负责人 | 图 1 的 Outbox/ES/Redis/MinIO、任务链 | 健康检查、重试、死信、备份恢复、故障演练 |
| 产品/导师 | P0/P1 边界、推荐闭环和支付目标状态 | 关闭 OQ-01～OQ-05，批准 Gate 后才能建立正式基线 |

## 9. 必须先解决的结构差异

| 差异 | 当前状态 | 后端动作 |
|---|---|---|
| 支付表 | SQL 为单表 `mall_payment`；契约要求 Intent/Attempt/Callback | 新增 Flyway 迁移拆分或设计等价父子表；保留历史支付记录 |
| 推荐行为表 | PRD/data-model 要求 `mall_user_behavior`；当前 SQL 未建 | P1 迁移新增，包含 consent/source/retention 字段 |
| 模型 provider | 历史 SQL 种子仍有 Ollama | 新迁移改为 `EXTERNAL_API`；密钥只放环境变量 |
| Embedding 维度 | 当前设计建议 1024，最终仍待 OQ-02 锁定 | 建索引前冻结；换维度必须新建 ES index 和 alias |
| 模块编号 | 推荐统一为 M12，运行底座为 M11 | 代码包和图例按 `auth/catalog/trade/knowledge/rag/search/admin` 分层 |
