# RAG 智能购物商城功能模块关系与数据表映射

> 文档视角：后端核心业务流程与数据依赖
> 编制日期：2026-08-08
> 依据文档：[后端实施计划](/Users/ahs/Documents/毕设/docs/04-实施计划/rag_smart_mall_backend_implementation_plan.md)、[项目功能分配方案](/Users/ahs/Documents/毕设/docs/02-需求与产品/rag_smart_mall_function_allocation.md)、[数据库设计](/Users/ahs/Documents/毕设/docs/03-架构与技术方案/rag_smart_mall_database_design.md)、[完整 DDL](/Users/ahs/Documents/毕设/docs/08-数据库脚本/rag_smart_mall_schema.sql)

## 1. 图例与架构边界

- `RW`：模块拥有该表的业务写权限并负责一致性；`R`：只读依赖；`A`：只追加，不允许普通更新或删除。
- 表清单中的“依赖”表示该功能最终使用的数据来源。跨模块数据必须通过所属模块的应用服务读取，不能跨域直接调用 Mapper。
- MySQL 是交易、权限、知识版本和审计的事实源；Elasticsearch 是可重建检索读模型；Redis 只保存缓存、限流和短期状态；MinIO 保存二进制原件。
- 商品、知识写入采用 MySQL 事务加 Outbox/索引任务同步 Elasticsearch。订单、库存、支付和履约不能以 Elasticsearch 或模型输出作为事实依据。
- M08 MCP 首期只提供实时只读工具，不能创建订单、修改库存、执行支付或更新知识。

## 2. 功能模块关系图

### 2.1 系统级模块调用与数据流

```mermaid
flowchart LR
    U1["游客/消费者前台"]
    U2["运营/客服/仓储/管理员后台"]

    subgraph APP["smart-mall-app 模块化单体"]
        M01["M01 身份/账户/RBAC"]
        M02["M02 商品目录/内容"]
        M03["M03 商品搜索/索引"]
        M04["M04 购物车/订单/支付"]
        M05["M05 库存/履约/售后"]
        M06["M06 知识库/索引流水线"]
        M07["M07 Spring AI RAG"]
        M08["M08 MCP 实时工具编排"]
        M09["M09 客服/反馈/评测"]
        M10["M10 平台治理/任务/观测"]
    end

    subgraph DATA["数据与外部依赖 M11"]
        DB[("MySQL 事实库")]
        RD[("Redis 临时状态")]
        ESP[("ES product_read")]
        ESK[("ES knowledge_active")]
        FS[("MinIO 私有对象")]
        LLM["外部 Chat/Embedding API"]
        MCP["mall-ops-mcp 只读服务"]
        MOCK["模拟支付/物流"]
    end

    U1 -->|"REST/SSE"| M01
    U1 -->|"浏览/搜索"| M02
    U1 -->|"检索"| M03
    U1 -->|"交易"| M04
    U1 -->|"问答"| M07
    U2 -->|"REST"| M01
    U2 -->|"运营"| M02
    U2 -->|"知识"| M06
    U2 -->|"履约"| M05
    U2 -->|"客服/评测"| M09
    U2 -->|"治理"| M10

    M01 -->|"认证主体/权限/ownerId"| M02
    M01 -->|"认证主体/权限/ownerId"| M04
    M01 -->|"仓库数据范围"| M05
    M01 -->|"会话归属/工具授权"| M07
    M01 -->|"角色/工具权限"| M08

    M02 -->|"商品变更 + Outbox"| M03
    M02 -->|"SKU/成交价重算"| M04
    M02 -->|"SKU/商品上下文"| M05
    M02 -->|"绑定商品知识"| M06
    M03 -->|"商品候选"| M07
    M04 <-->|"预占/释放/扣减"| M05
    M04 -->|"订单实时查询服务"| M08
    M05 -->|"库存/配送实时查询服务"| M08
    M06 -->|"ACTIVE 知识证据"| M07
    M07 -->|"实时意图"| M08
    M08 -->|"结构化工具结果"| M07
    M07 -->|"转人工/反馈/trace"| M09
    M09 -->|"FAQ/质量改进"| M06
    M10 -.->|"配置/审计/健康/任务"| M01
    M10 -.->|"配置/审计/健康/任务"| M02
    M10 -.->|"配置/审计/健康/任务"| M03
    M10 -.->|"配置/审计/健康/任务"| M05
    M10 -.->|"模型/Prompt/任务"| M06
    M10 -.->|"模型/Prompt/观测"| M07
    M10 -.->|"Schema/超时/审计"| M08
    M10 -.->|"评测配置/报表"| M09

    M01 --> DB
    M01 --> RD
    M02 --> DB
    M02 --> FS
    M03 --> DB
    M03 --> ESP
    M04 --> DB
    M04 --> RD
    M04 --> MOCK
    M05 --> DB
    M05 --> MOCK
    M06 --> DB
    M06 --> FS
    M06 --> ESK
    M06 --> LLM
    M07 --> DB
    M07 --> RD
    M07 --> ESK
    M07 --> ESP
    M07 --> LLM
    M08 --> MCP
    MCP -->|"受控业务 API"| M02
    MCP -->|"受控业务 API"| M04
    MCP -->|"受控业务 API"| M05
    M09 --> DB
    M10 --> DB
```

图中实线表示业务调用或数据流，虚线表示平台治理。MCP Server 不直接访问其他模块的 Mapper，而是通过受控只读业务 API 获取实时信息。

### 2.2 商城交易主链路

```mermaid
sequenceDiagram
    participant C as 前台
    participant A as M01 身份权限
    participant T as M04 交易
    participant P as M02 商品
    participant F as M05 库存履约
    participant DB as MySQL
    participant X as 模拟支付/物流

    C->>A: 登录并取得 access token
    A->>DB: 校验用户、会话、角色
    C->>T: 加购 SKU/修改数量
    T->>P: 查询 SKU 状态和当前价格
    T->>F: 查询可售库存
    T->>DB: 写购物车
    C->>T: 请求结算预览
    T->>A: 读取本人地址
    T->>P: 服务端重算商品金额
    T->>F: 二次检查库存
    T-->>C: previewToken/金额/失效项
    C->>T: 提交订单 + Idempotency-Key
    T->>F: 按 skuId 顺序预占库存
    F->>DB: 锁库存并写库存流水
    T->>DB: 写订单、订单项、地址快照、状态日志
    T-->>C: PENDING_PAYMENT 订单
    C->>T: 发起模拟支付
    T->>X: 模拟支付
    T->>DB: 写支付结果并推进 PAID
    F->>DB: 读取 PAID 订单并创建发货单
    F->>X: 写入模拟物流事件
    F->>DB: 扣减库存并推进 SHIPPED
    C->>T: 确认收货
    T->>DB: 推进 COMPLETED 并追加状态日志
```

关键事务边界：建单时库存预占、订单、订单快照、状态日志和幂等结果同一事务；取消订单和释放预占同一事务；发货、库存扣减、发货单和订单状态同一事务。

### 2.3 商品发布、搜索与索引同步

```mermaid
flowchart LR
    OP["商品运营"] -->|"保存/发布"| CAT["M02 商品目录"]
    CAT -->|"事务写入"| MYSQL[("MySQL 商品事实")]
    CAT -->|"同事务追加"| OUTBOX[("ops_outbox_event")]
    OUTBOX --> WORKER["M03 Outbox Worker"]
    WORKER -->|"装配反规范化文档"| CAT
    WORKER -->|"版本化 upsert"| ESP[("ES product_v*")]
    ESP --> ALIAS["product_read 别名"]
    WORKER --> JOB[("ops_index_job")]
    WEB["首页/分类/搜索页"] -->|"关键词/筛选/语义检索"| SEARCH["M03 Search API"]
    SEARCH --> ALIAS
    SEARCH --> LOG[("搜索词与日志")]
    SEARCH -->|"候选 productId"| CAT
    CAT -->|"公开商品详情"| WEB
    RAG["M07 RAG"] -->|"商品搜索意图"| SEARCH
```

商品搜索只负责召回和展示。进入结算时必须由 M04 重新调用 M02/M05，从 MySQL 取得当前价格、SKU 状态和库存。

### 2.4 知识入库、RAG 与 MCP 实时增强

```mermaid
flowchart TD
    KOP["知识运营/FAQ 管理"] -->|"上传文件或发布 FAQ"| KB["M06 知识库"]
    KB -->|"对象元数据"| DBK[("MySQL knowledge/version")]
    KB -->|"原件"| MINIO[("MinIO")]
    KB -->|"创建阶段任务"| JOB[("ops_index_job")]
    JOB --> PARSE["Tika/PDFBox 解析清洗"]
    PARSE --> SPLIT["切分 800 tokens/重叠 120"]
    SPLIT --> EMBED["外部 Embedding API（维度按契约）"]
    EMBED --> KES[("ES knowledge_chunk_v*")]
    KES --> VERIFY["数量/hash/页码/版本校验"]
    VERIFY -->|"通过"| ACTIVE["knowledge_active"]
    VERIFY -->|"失败"| RETRY["FAILED/NEEDS_REVIEW/重试"]

    USER["用户问题"] --> RAG["M07 RAG Orchestrator"]
    RAG --> INTENT{"意图路由"}
    INTENT -->|"知识/商品"| RETRIEVE["BM25 + kNN + RRF"]
    RETRIEVE --> ACTIVE
    RETRIEVE --> PRODUCT["M03 product_read"]
    RETRIEVE --> GATE{"证据门禁"}
    GATE -->|"无证据"| REFUSE["拒答/转人工"]
    GATE -->|"有证据"| PROMPT["Prompt 组装"]
    INTENT -->|"价格/库存/订单/配送"| TOOL["M08 MCP Client"]
    TOOL --> MCPS["mall-ops-mcp"]
    MCPS -->|"商品实时信息"| CAT["M02 只读服务"]
    MCPS -->|"本人订单状态"| TRADE["M04 只读服务"]
    MCPS -->|"配送估算"| FUL["M05 只读服务"]
    CAT --> VALIDATE["Schema/权限/时效校验"]
    TRADE --> VALIDATE
    FUL --> VALIDATE
    VALIDATE --> PROMPT
    PROMPT --> CHAT["外部 Chat API"]
    CHAT --> SSE["SSE token/citation/tool_result/done"]
    REFUSE --> SSE
    RAG --> TRACE[("会话/引用/trace/命中记录")]
    TOOL --> AUDIT[("ai_mcp_call")]
```

静态知识证据由 M06/M03 提供；实时价格、库存、本人订单和配送估算由 M08 调用受控业务服务提供。实时工具失败时允许回答仍有证据的静态部分，但必须标记降级，不能猜测实时值。

### 2.5 客服接管、质量反馈与评测闭环

```mermaid
flowchart LR
    CHAT["M07 会话/回答/trace"] -->|"转人工"| TICKET["M09 客服工单"]
    AGENT["客服"] -->|"原子接管"| TICKET
    TICKET -->|"暂停 AI"| CHAT
    AGENT -->|"人工回复"| MSG[("ai_chat_message")]
    USER["用户反馈"] --> FEEDBACK[("ai_message_feedback")]
    FEEDBACK --> ISSUE["M09 质量问题标注"]
    CHAT --> ISSUE
    ISSUE -->|"缺知识/过期"| FAQ["M06 FAQ/知识版本"]
    FAQ -->|"重新索引"| KB["M06 knowledge_active"]
    ISSUE -->|"检索/生成问题"| EVAL["M09 黄金集与评测"]
    EVAL -->|"冻结模型/Prompt/索引版本"| RUN["评测运行"]
    RUN --> REPORT["质量报表"]
    REPORT --> GOV["M10 模型/Prompt/任务治理"]
    GOV -->|"激活新版本"| CHAT
```

## 3. 功能与数据库表对应关系

### 3.1 M01 身份、账户与 RBAC

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 注册、登录、账户状态 | `sys_user` | RW | 保存账号标识、密码哈希、手机号加密值/查询哈希、失败次数、锁定与注销状态。 |
| JWT 刷新与令牌轮换 | `sys_auth_session` | RW | 保存 refresh token 哈希、token family、状态、过期时间和撤销记录。 |
| 角色权限管理 | `sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission` | RW | 定义角色、权限点及用户/角色、角色/权限多对多关系。 |
| 用户资料与收货地址 | `sys_user`、`sys_user_address` | RW | 保存脱敏资料和地址密文；默认地址切换在同一事务完成。 |
| 仓储数据范围 | `sys_user_warehouse`、`mall_warehouse` | RW/R | 维护仓储用户可操作的仓库集合；仓库主数据由 M05 管理。 |
| 登录限流与状态字典 | `sys_dict_type`、`sys_dict_item` | R | 读取用户、角色等枚举展示值；短期限流计数位于 Redis。 |
| 权限和账户审计 | `sys_audit_log` | A | 追加登录、角色变更、账号停用、凭证重置和注销操作。 |

### 3.2 M02 商品目录与内容

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 分类与品牌 | `mall_category`、`mall_brand` | RW | 保存分类树、排序、启停用状态和品牌主数据。 |
| 分类属性模板 | `mall_attribute`、`mall_category_attribute` | RW | 定义属性及分类允许使用的属性集合。 |
| SPU 与商品属性 | `mall_product`、`mall_product_attribute` | RW | 保存商品主体、发布状态、版本和商品属性值。 |
| SKU 与规格组合 | `mall_sku`、`mall_sku_spec` | RW | 保存 SKU 编码、价格、状态、规格组合及去重约束。 |
| 商品媒体与展示促销 | `mall_product_media`、`mall_product_promotion`、`sys_file_object` | RW/R | 维护主图/媒体关系和展示促销；文件对象由 M11 文件服务校验。 |
| 商品发布与索引触发 | `ops_outbox_event`、`ops_index_job` | A/R | 发布事务追加商品变更事件；读取 ES 同步任务和版本状态。 |
| 公开详情的库存提示 | `mall_inventory` | R | 经 M05 库存查询服务取得低时效可售提示；不由商品模块写库存。 |
| 已购评价扩展 P2 | `mall_product_review`、`mall_review_media`、`mall_order_item` | RW/R | 保存已购商品评分、正文和图片；通过订单项验证购买资格。 |

### 3.3 M03 商品搜索与索引读模型

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 商品索引装配 | `mall_product`、`mall_product_attribute`、`mall_sku`、`mall_sku_spec`、`mall_category`、`mall_brand`、`mall_product_media` | R | 经 M02 稳定 DTO 装配 ES 商品反规范化文档。 |
| 变更消费与任务状态 | `ops_outbox_event`、`ops_index_job` | RW | 抢占 Outbox 事件、记录目标版本、重试次数、阶段和失败原因。 |
| 热门词与联想词 | `mall_search_term` | RW | 维护标准词、同义词、热度、启停用和人工配置。 |
| 搜索行为记录 | `mall_search_log` | A | 追加关键词、筛选摘要、结果数、耗时、用户/游客摘要和 traceId。 |
| 商品语义向量模型 | `ai_model_profile` | R | 读取商品 Embedding 模型标识和契约维度配置。 |
| 搜索读模型 | 非 MySQL：`product_v*`、`product_read` | RW | 保存 BM25 字段、商品向量、筛选字段和 MySQL 版本；可以全量重建。 |

### 3.4 M04 购物车、订单与模拟支付

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 账号购物车 | `mall_cart`、`mall_cart_item` | RW | 保存活动购物车和 SKU 数量；读取时重新校验商品、价格和库存。 |
| 结算预览 | `sys_user_address`、`mall_product`、`mall_sku`、`mall_inventory` | R | 读取本人地址、当前商品/SKU 与可售库存；previewToken 临时快照位于 Redis。 |
| 幂等建单 | `mall_order`、`mall_order_item`、`mall_order_address` | RW | 保存订单主体、成交商品快照和收货地址快照；订单金额由服务端重算。 |
| 订单状态机 | `mall_order_status_log`、`mall_order` | A/RW | 推进 PENDING_PAYMENT、PAID、SHIPPED、COMPLETED、CANCELLED 并保留状态轨迹。 |
| 模拟支付 | `mall_payment_intent`、`mall_payment_attempt`、`mall_payment_callback`、`mall_order` | RW | 分离支付生命周期、尝试和回调，保存幂等键和金额校验，成功后推进订单状态。 |
| 库存预占与释放 | `mall_inventory`、`mall_inventory_log` | RW/A | 通过 M05 服务锁定库存、预占/释放并追加不可变库存流水。 |
| 订单查询与物流展示 | `mall_shipment`、`mall_shipment_event`、`mall_after_sale` | R | 聚合发货、物流时间线和售后摘要；只返回本人订单。 |
| 交易事件 | `ops_outbox_event` | A | 追加订单/支付状态事件，供通知、索引或运维任务消费。 |

### 3.5 M05 库存、履约、物流与售后

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 仓库与数据范围 | `mall_warehouse`、`sys_user_warehouse` | RW/R | 保存仓库主数据并限制仓储人员只能操作授权仓库。 |
| 库存余额 | `mall_inventory`、`mall_sku` | RW/R | 按仓库/SKU 保存现存、预占和版本；SKU 主数据由 M02 提供。 |
| 库存预占、释放、扣减和调整 | `mall_inventory_log`、`mall_inventory` | A/RW | 条件更新库存并记录变更类型、前后数量、订单、幂等键和操作者。 |
| 待履约与发货 | `mall_order`、`mall_order_item`、`mall_shipment`、`mall_shipment_item` | R/RW | 读取 PAID 订单，生成发货单和发货明细，支持一个订单拆分发货。 |
| 物流时间线 | `mall_shipment_event`、`mall_shipment` | A/RW | 追加物流 Mock 或受控事件，记录承运商、单号和当前物流状态。 |
| 订单异常 | `mall_order_exception`、`mall_order` | RW/R | 保存缺货、地址、物流等异常及暂停、转客服、恢复和关闭状态。 |
| 售后申请与审核 | `mall_after_sale`、`mall_after_sale_item`、`mall_after_sale_event` | RW/A | 保存售后主体、关联订单项、审核结果和只追加状态事件。 |
| 售后凭证 | `mall_after_sale_attachment`、`sys_file_object` | RW/R | 关联售后图片/文件，文件下载和生命周期由 M11 文件服务负责。 |
| 模拟退货入库 | `mall_after_sale`、`mall_inventory`、`mall_inventory_log` | RW/A | 校验售后状态后增加库存、追加库存流水并推进售后状态。 |

### 3.6 M06 知识库与索引流水线

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 知识源登记 | `ai_knowledge_source`、`mall_product` | RW/R | 保存知识来源、类型、关联商品和当前状态；通用知识允许不绑定商品。 |
| 文件与版本 | `ai_knowledge_version`、`sys_file_object` | RW/R | 保存知识版本、文件 ID、hash、解析状态、ACTIVE 版本和回滚关系。 |
| 分片登记 | `ai_knowledge_chunk` | RW | 仅保存 chunkNo、hash、页码、token 数和 ES docId，不保存向量原值。 |
| FAQ 管理 | `ai_faq`、`ai_faq_version`、`ai_knowledge_version` | RW | 保存 FAQ 主体、审核状态、发布版本和对应知识版本。 |
| 解析/向量模型 | `ai_model_profile` | R | 读取 Embedding 模型、维度、端点和启用状态。 |
| 索引阶段任务 | `ops_index_job`、`ops_outbox_event` | RW/R | 记录 PARSE、SPLIT、EMBED、WRITE_ES、VERIFY 阶段、进度、重试和来源事件。 |
| 知识检索索引 | 非 MySQL：`knowledge_chunk_v*`、`knowledge_active` | RW | 保存分片正文、模型契约维度向量和引用元数据；只有 ACTIVE 版本参与 RAG。 |
| 原始文档 | 非 MySQL：MinIO `mall-knowledge` | RW | 保存 PDF、DOCX、HTML、TXT 原件；对象元数据登记在 `sys_file_object`。 |

### 3.7 M07 Spring AI RAG 助手

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 会话与消息 | `ai_chat_session`、`ai_chat_message`、`sys_user` | RW/R | 保存用户/游客会话、消息序号、流式状态和会话 owner；用户数据由 M01 校验。 |
| 引用与用户反馈 | `ai_message_citation`、`ai_message_feedback` | RW | 保存回答引用快照、来源版本、页码、引用片段和每条回答反馈。 |
| AI 全链路追踪 | `ai_trace` | RW | 保存意图、模型/Prompt/索引版本、耗时、终态和脱敏错误摘要。 |
| 检索诊断 | `ai_retrieval_hit` | A | 保存候选分片、BM25/kNN/RRF 分数、排序和是否进入最终证据。 |
| Prompt 与生成模型 | `ai_model_profile`、`ai_prompt_template`、`ai_prompt_version` | R | 读取 ACTIVE ChatModel、Embedding 配置和安全 Prompt 版本。 |
| 知识证据 | `ai_knowledge_source`、`ai_knowledge_version`、`ai_knowledge_chunk` | R | 追溯 ACTIVE 知识、引用元数据和 ES docId；正文与向量从 ES 读取。 |
| 商品上下文 | `mall_product`、`mall_sku` | R | 经 M02/M03 服务获取商品上下文；不能作为实时库存或订单事实。 |
| 工具调用与转人工 | `ai_mcp_call`、`cs_ticket` | R/RW | 读取实时工具调用结果；需要人工时通过 M09 创建工单。 |
| 运行态存储 | 非 MySQL：ES、Redis、外部模型 API | R/RW | ES 混合检索，Redis 限流/并发/安全缓存，外部 API 负责生成与向量化。 |

### 3.8 M08 MCP 实时工具层

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 工具注册与版本 | `ai_mcp_tool`、`ai_mcp_tool_version` | R | 读取三个只读工具、JSON Schema、超时、缓存、脱敏和启停用策略。 |
| 工具角色白名单 | `ai_mcp_tool_role`、`sys_role` | R | 判断当前角色是否允许调用指定工具。 |
| 工具调用审计 | `ai_mcp_call`、`ai_trace` | A/R | 保存工具、输入/输出摘要、耗时、结果、错误码和关联 AI trace。 |
| 商品实时信息 | `mall_product`、`mall_sku`、`mall_inventory` | R | 通过 M02/M05 受控 API 获取当前展示价、SKU 状态和可售库存。 |
| 本人订单状态 | `mall_order`、`mall_order_status_log`、`mall_shipment`、`mall_shipment_event` | R | 通过 M04/M05 受控 API 校验 ownerId 并返回脱敏订单/物流阶段。 |
| 配送估算 | `mall_warehouse`、`mall_inventory`、`mall_sku` | R | 通过 M05 受控 API 按 regionCode 和 skuId 返回可服务性及日期范围。 |
| 短期缓存 | 非 MySQL：Redis | RW | 商品实时信息缓存 5-15 秒，配送估算缓存 30-60 秒；结果必须带 source/timestamp。 |

### 3.9 M09 客服、反馈与评测

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 咨询队列与人工接管 | `cs_ticket`、`cs_ticket_event` | RW/A | 保存会话工单、唯一活动接管状态和接管/转派/关闭事件。 |
| 人工回复 | `ai_chat_session`、`ai_chat_message` | RW | 暂停/恢复 AI，客服回复进入与用户一致的会话时间线。 |
| 反馈分析 | `ai_message_feedback`、`ai_trace`、`ai_retrieval_hit` | R | 读取用户反馈、生成追踪和召回命中，定位检索、生成或工具问题。 |
| 质量问题闭环 | `ai_quality_issue` | RW | 保存问题类型、严重性、责任人、关联 trace/source 和处理状态。 |
| FAQ 改进 | `ai_faq`、`ai_faq_version`、`ai_knowledge_version` | RW/R | 客服维护 FAQ，发布后交由 M06 建立知识版本和索引。 |
| 黄金问题集 | `ai_eval_dataset`、`ai_eval_case`、`ai_eval_case_source` | RW | 保存评测数据集、标准问题/答案和期望知识来源。 |
| 评测运行与逐题结果 | `ai_eval_run`、`ai_eval_result` | RW | 冻结数据集、模型、Prompt、索引版本并记录逐题指标和失败原因。 |
| 客服身份和审计 | `sys_user`、`sys_audit_log` | R/A | 识别客服/运营操作者并追加接管、标注和发布审计。 |

### 3.10 M10 平台治理、任务与观测

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 字典治理 | `sys_dict_type`、`sys_dict_item` | RW | 维护订单、支付、知识、工具等枚举值和前端展示文案。 |
| 系统配置 | `sys_config` | RW | 保存版本化参数、开关、阈值和敏感值掩码。 |
| 模型治理 | `ai_model_profile` | RW | 管理 Chat/Embedding 模型端点、模型名、维度、超时和 ACTIVE 状态。 |
| Prompt 治理 | `ai_prompt_template`、`ai_prompt_version` | RW | 管理模板与版本，校验后原子激活一个 ACTIVE Prompt。 |
| MCP 策略治理 | `ai_mcp_tool`、`ai_mcp_tool_version`、`ai_mcp_tool_role` | RW | 管理工具白名单、Schema、超时、缓存、脱敏和角色权限。 |
| 用户与权限治理 | `sys_user`、`sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission` | RW | 提供后台用户、角色和权限管理，同时保护最后一个平台管理员。 |
| Outbox 与索引任务 | `ops_outbox_event`、`ops_index_job` | RW | 查看、抢占、重试商品/知识同步任务并记录版本和错误。 |
| 维护任务 | `ops_maintenance_job` | RW | 记录索引重建、缓存清理、对象对账、备份与恢复演练。 |
| 告警事件 | `ops_alert_event` | RW | 保存依赖故障、任务失败、性能和安全告警的确认/关闭状态。 |
| 全局审计 | `sys_audit_log` | A | 追加操作者、动作、目标、结果、traceId 和脱敏变更摘要。 |
| 工作台与健康摘要 | 上述任务/告警表及各业务域状态表 | R | 聚合待办、失败任务、未解决咨询和组件健康；只读，不绕过领域状态机。 |

### 3.11 M11 文件服务与运行底座

| 功能 | 数据库表 | 模式 | 表的用途 |
|---|---|:---:|---|
| 文件对象元数据 | `sys_file_object` | RW | 保存对象键、桶、MIME、大小、SHA-256、业务类型、状态、创建人和生命周期。 |
| 商品/知识/售后文件引用 | `mall_product_media`、`ai_knowledge_version`、`mall_after_sale_attachment`、`mall_review_media` | R | 判断文件是否已被业务引用；被引用对象禁止物理删除。 |
| 文件对账与清理任务 | `ops_maintenance_job`、`sys_audit_log` | RW/A | 记录 MinIO 对账、孤儿候选、失败清理、备份恢复和审计结果。 |
| 数据库迁移底座 | 全部 75 张 MySQL 表 | Schema | Flyway 负责按 V1-V5 创建结构和初始化基线字典，不在运行期自动改表。 |
| 外部运行依赖 | 非 MySQL：MySQL、Redis、ES、MinIO、外部模型 API、支付/物流 Mock | - | 提供数据、缓存、检索、对象、模型和模拟外部服务；每项均配置超时、健康和降级。 |

## 4. 跨模块数据一致性清单

| 串联关系 | 数据流向 | 一致性方式 | 禁止做法 |
|---|---|---|---|
| M02 商品 → M03 搜索 | MySQL 商品变更 → `ops_outbox_event` → `ops_index_job` → ES product | 最终一致；文档带商品 version，旧事件不能覆盖新版本。 | 商品事务直接调用 ES 并以 ES 成败决定 MySQL 回滚。 |
| M04 订单 ↔ M05 库存 | 下单预占、取消释放、发货扣减 | 同一数据库事务、固定 SKU 锁序、条件更新、库存流水、幂等键。 | 信任前端库存/金额；只更新订单不写库存流水。 |
| M06 知识 → M07 RAG | ACTIVE 版本 → ES knowledge → 检索证据/引用 | 阶段任务、hash/数量校验、别名切换、引用版本快照。 | FAILED/DRAFT 版本参与检索；MySQL 保存向量大字段。 |
| M07 RAG ↔ M08 MCP | 实时意图 → 工具调用 → Schema/权限/时效校验 → Prompt | 3 秒硬超时、只读白名单、ownerId 二次校验、调用审计。 | MCP 直连任意 SQL/Shell/URL 或返回他人订单。 |
| M07 RAG → M09 客服 | 会话/trace/反馈 → 工单/质量问题 → FAQ/评测 | 会话 owner 校验、唯一 active ticket、事件只追加、评测版本冻结。 | 客服接管后 AI 继续自动回复；修改历史评测结果。 |
| M10 治理 → 全模块 | 配置/模型/Prompt/工具版本及任务命令 | 乐观锁、ACTIVE 条件唯一、敏感值掩码、高风险二次确认和审计。 | 管理员接口绕过订单、库存、知识等领域状态机。 |

## 5. 核心数据流结论

1. 商城链路以 M01 身份权限为入口，M02 提供商品事实，M04 编排交易，M05负责库存和履约；订单、库存和支付必须以 MySQL 事务结果为准。
2. 商品检索由 M02 通过 Outbox 驱动 M03 构建 ES 读模型；搜索结果只用于发现商品，不能直接成为结算事实。
3. 知识由 M06 完成文件、解析、分块、向量化和版本发布，M07 只检索 ACTIVE 知识并生成带引用回答。
4. 动态价格、库存、订单和配送由 M07 路由到 M08，M08 通过受控只读业务 API 调用 M02/M04/M05；工具失败时明确降级。
5. M09 将会话、反馈和 trace 转为客服工单、FAQ 和评测数据，M10 通过配置、任务、告警和审计治理全链路；M11 提供数据库、缓存、检索、对象存储和模型运行底座。
