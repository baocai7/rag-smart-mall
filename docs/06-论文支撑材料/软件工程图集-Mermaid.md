# 软件工程图集（Mermaid 可渲染）

> 编制日期：2026-09-16
> 依据：`毕业设计任务说明书.md`、`rag_smart_mall_backend_architecture_design.md`（分层与聚合约定）、`rag_smart_mall_schema.sql`（75 表，字段与枚举实测）、`backend/smart-mall-app`（包结构实测）、`prd-handoff-*/contracts/`
> 使用方式：每张图先给"用途与阅读视角"，再给可直接渲染的 Mermaid 源码；` ```mermaid ` 块可粘贴到任意 Mermaid 渲染器（VS Code 插件、GitHub、Typora、mermaid.live）单屏查看。

---

## 第 0 章 命名基线与对齐说明（重要）

### 0.1 代码侧已实测确认的事实

| 项 | 实测值 | 来源 |
|---|---|---|
| 基础包 | `com.example.smartmall` | 源码 |
| 业务模块包（12） | `auth`、`catalog`、`search`、`trade`、`fulfillment`、`knowledge`、`rag`、`mcp`、`support`、`admin`、`file`、`shared` | 源码目录 |
| 模块内分层（4） | `api`、`application`、`domain`、`infrastructure` | 源码目录 |
| 已存在类 | `shared.trace.TraceIdFilter`、`shared.trace.TraceIdGenerator`、`SmartMallApplication`、架构测试 `ModuleBoundaryTests` | 源码 |
| 依赖规则（已由测试守护） | `..shared..` 不得依赖任何业务模块包 | `ModuleBoundaryTests#sharedKernelDoesNotDependOnBusinessModules` |
| 依赖方向（约定） | `api → application → domain`；`infrastructure` 实现 `application`/`domain` 定义的端口；模块间只经公开 Application Facade | 架构设计 §4.1 |

### 0.2 数据库侧已实测确认的事实

| 项 | 实测值 |
|---|---|
| 表数量 | 75（`CREATE TABLE` 计数） |
| 表前缀 | `sys_` 平台与账户、`mall_` 商城业务、`ai_` 智能域、`cs_` 客服、`ops_` 运维 |
| 字段风格 | snake_case；主键统一 `id BIGINT UNSIGNED`；聚合根带 `version` 乐观锁 |
| 金额 | `DECIMAL(12,2)`（全库统一） |
| 时间 | `DATETIME(3)`，UTC |
| 字符集 | `utf8mb4` / `utf8mb4_0900_ai_ci`（MySQL 8） |
| 业务不变量实现 | 12 个生成列守卫 + 155 外键 + 150 CHECK（枚举以第 6/7 章图示为准） |

### 0.3 本文档的命名策略

- **表名、字段名、枚举值**：与 `rag_smart_mall_schema.sql` **逐字一致**（含大小写）。
- **包名、模块名**：与 `backend/smart-mall-app` 目录 **逐字一致**。
- **类名（Controller / ApplicationService / DomainService / Repository / Mapper / Assembler）**：代码中尚未实现（当前仅 `package-info.java`），本文按架构设计 §4.1 的命名约定给出，**实现时以本文为准**，如调整需同步回本文档。
- **API 路径**：架构设计 §7.1 写 `/api`，09-15 后端计划写 `/api/v1` —— **本文统一采用 `/api/v1`**（以最新基线为准），**Day 00 必须冻结该项**（属评审遗留的待冻结口径）。

### 0.4 业务模块清单（先逐一列出，后续章节按此展开）

| 编号 | 模块（包） | 中文名 | 主要聚合 | 主要数据表 | 对应 UI |
|---|---|---|---|---|---|
| M01 | `auth` | 身份、账户与 RBAC | User、AuthSession、Address | `sys_user`、`sys_auth_session`、`sys_user_address`、`sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission` | A01/A02、C13–C16、B00、B20 |
| M02 | `catalog` | 商品目录与内容 | Product、Category、Brand、Attribute | `mall_product`、`mall_sku`、`mall_product_media`、`mall_category`、`mall_brand`、`mall_attribute`、`mall_category_attribute`、`mall_product_attribute`、`mall_product_promotion`、`mall_product_review` | C01–C04、B02–B04 |
| M03 | `search` | 商品搜索与索引 | ProductReadModel | `mall_search_term`、`mall_search_log`、`ops_outbox_event`、`ops_index_job` | C02/C03、B05、B26 |
| M04 | `trade` | 购物车、订单与模拟支付 | Cart、Order、Payment | `mall_cart`、`mall_cart_item`、`mall_order`、`mall_order_item`、`mall_order_address`、`mall_order_status_log`、`mall_payment` | C05–C09、B10 |
| M05 | `fulfillment` | 库存、履约、物流与售后 | Inventory、Shipment、AfterSale | `mall_warehouse`、`sys_user_warehouse`、`mall_inventory`、`mall_inventory_log`、`mall_shipment`、`mall_shipment_item`、`mall_shipment_event`、`mall_order_exception`、`mall_after_sale`、`mall_after_sale_item`、`mall_after_sale_attachment`、`mall_after_sale_event` | C09/C10、B09–B13 |
| M06 | `knowledge` | 知识库与索引流水线 | KnowledgeSource | `ai_knowledge_source`、`ai_knowledge_version`、`ai_knowledge_chunk`、`ai_faq`、`ai_faq_version` | B06–B08、B16 |
| M07 | `rag` | Spring AI RAG 助手与导购 | ChatSession、EvalDataset | `ai_chat_session`、`ai_chat_message`、`ai_message_citation`、`ai_message_feedback`、`ai_trace`、`ai_retrieval_hit`、`ai_prompt_template`、`ai_prompt_version`、`ai_eval_*` | C11/C12、C15、B17–B19 |
| M08 | `mcp` | MCP 实时工具层 | McpTool | `ai_mcp_tool`、`ai_mcp_tool_version`、`ai_mcp_tool_role`、`ai_mcp_call` | B23 |
| M09 | `support` | 客服、反馈与质量 | SupportTicket、QualityIssue | `cs_ticket`、`cs_ticket_event`、`ai_quality_issue` | B14/B15、B17 |
| M10 | `admin` | 平台治理、任务与观测 | ConfigProfile、OpsJob | `sys_config`、`sys_audit_log`、`ops_index_job`、`ops_maintenance_job`、`ops_alert_event`、`ai_model_profile` | B01、B21–B25 |
| M11 | `file` | 文件与运行底座 | FileObject | `sys_file_object` | B04/B07/C10 附件 |

---

## 第 1 章 用例图：角色、权限边界与功能范围

### 1.1 游客与消费者用例（C 端）

> **用途与视角**：从"人"的视角看 C 端能做什么、登录态如何改变权限。用于需求覆盖核对与权限测试用例设计。

```mermaid
flowchart LR
  Guest([游客]):::actor
  Customer([消费者]):::actor
  AI([AI 助手]):::actor

  subgraph C端[消费者端 · Portal]
    UC1[浏览首页与分类]
    UC2[关键词/语义混合搜索]
    UC3[查看商品详情与 SKU]
    UC4[公开 AI 商品知识问答]
    UC5[注册与登录]
    UC6[加入购物车]
    UC7[结算预览与建单]
    UC8[模拟支付]
    UC9[订单列表与详情]
    UC10[申请售后]
    UC11[AI 导购多轮推荐]
    UC12[地址管理]
    UC13[会话历史与反馈]
    UC14[隐私与偏好管理]
  end

  Guest --> UC1 --> UC2 --> UC3
  Guest --> UC4
  Guest --> UC5
  Customer --> UC6 --> UC7 --> UC8 --> UC9 --> UC10
  Customer --> UC11
  Customer --> UC12
  Customer --> UC13
  Customer --> UC14
  AI -.->|检索证据/引用| UC4
  AI -.->|向量召回+槽位追问| UC11
  AI -.->|只读工具| UC9

  classDef actor fill:#E6F1FB,stroke:#185FA5,color:#042C53
```

> **阅读视角补充**：游客可访问 C01–C04、C11 公开问答；**UC6 之后的用例全部要求登录态**（后端以 `userId` 做 ownerId 校验，越权按 404 隐藏资源存在性）。

### 1.2 后台四类角色用例（B 端）

> **用途与视角**：从"责任田"的视角看后台四个角色的功能边界，用于菜单裁剪与 `@PreAuthorize` 设计。菜单隐藏只是体验，接口仍强制 401/403。

```mermaid
flowchart TB
  Ops([商品/内容运营]):::actor
  Wh([仓储/履约专员]):::actor
  Cs([客服/AI 运营]):::actor
  Ad([平台管理员]):::actor

  subgraph 商品域
    A1[分类/品牌/属性维护]
    A2[商品与 SKU 编辑]
    A3[媒体上传与发布门禁]
    A4[索引同步与重建]
  end
  subgraph 知识域
    B1[知识来源与版本]
    B2[上传解析任务与重试]
    B3[版本发布/停用/回滚]
    B4[FAQ 草稿与发布]
  end
  subgraph 履约域
    C1[待履约队列与拣货]
    C2[发货与物流事件]
    C3[库存查询与调整]
    C4[异常订单处理]
    C5[退货入库]
  end
  subgraph 客服质量域
    D1[咨询队列]
    D2[会话接管与人工回复]
    D3[反馈标注]
    D4[RAG 质量报表]
    D5[黄金问题集与评测]
  end
  subgraph 治理域
    E1[用户/角色/仓库授权]
    E2[系统参数与开关]
    E3[模型与 Prompt 版本]
    E4[MCP 工具策略]
    E5[健康、任务与告警]
    E6[审计日志]
  end

  Ops --> A1 & A2 & A3 & A4
  Ops --> B1 & B2 & B3
  Wh --> C1 & C2 & C3 & C4 & C5
  Cs --> D1 & D2 & D3 & D4 & D5
  Cs --> B4
  Ad --> E1 & E2 & E3 & E4 & E5 & E6
  Ad --> A4
  Ad --> C3

  classDef actor fill:#E1F5EE,stroke:#0F6E56,color:#04342C
```

### 1.3 权限边界图（认证 → 授权 → 数据范围）

> **用途与视角**：从"请求穿透路径"的视角看权限如何逐层收紧：认证解决"你是谁"，方法授权解决"这个动作能不能做"，数据范围解决"能看哪几条数据"。

```mermaid
flowchart LR
  R[HTTP 请求<br/>/api/v1/**] --> F[TraceIdFilter<br/>注 traceId]
  F --> S[Spring Security<br/>JWT 解析]
  S -->|无 token 或过期且刷新失败| U401[401 UNAUTHORIZED]
  S -->|token 有效| M{@PreAuthorize<br/>角色/权限}
  M -->|权限不足| U403[403 FORBIDDEN]
  M -->|通过| SC{数据范围<br/>ownerId / warehouseIds}
  SC -->|非本人资源| U404[404 隐藏存在性]
  SC -->|非授权仓库| U403
  SC -->|通过| BIZ[ApplicationService<br/>执行用例]
  BIZ --> AUD[(sys_audit_log<br/>高风险操作留痕)]

  classDef deny fill:#FCEBEB,stroke:#A32D2D,color:#501313
  class U401,U403,U404 deny
```

---

## 第 2 章 ER 图：实体、关键字段、主外键与关系基数

> 说明：为保持单屏可读，按子域拆成 6 张。字段仅列关键列（主键、外键、唯一键、状态、金额、版本、软删），完整 75 表字段以 `rag_smart_mall_schema.sql` 为准。

### 2.1 ER-01 身份、权限与账户

> **用途与视角**：看"人"与"权限"如何建模。注意手机号是**密文 + 哈希双列**（密文存储、哈希做唯一检索），令牌只存哈希。

```mermaid
erDiagram
  sys_user ||--o{ sys_auth_session : "拥有会话"
  sys_user ||--o{ sys_user_address : "拥有地址"
  sys_user ||--o{ sys_user_role : "拥有角色"
  sys_role ||--o{ sys_user_role : "被授予"
  sys_role ||--o{ sys_role_permission : "拥有权限"
  sys_permission ||--o{ sys_role_permission : "被授予"
  sys_user ||--o{ sys_user_warehouse : "授权仓库"
  mall_warehouse ||--o{ sys_user_warehouse : "被授权"
  sys_user ||--o{ sys_audit_log : "产生审计"

  sys_user {
    BIGINT id PK
    VARCHAR username UK
    VARBINARY mobile_cipher
    BINARY mobile_hash UK
    VARCHAR password_hash
    VARCHAR status "ACTIVE/LOCKED/DISABLED/PENDING_DELETE"
    SMALLINT failed_login_count
    DATETIME failed_login_window_started_at
    DATETIME locked_until
    INT version
    DATETIME deleted_at
  }
  sys_auth_session {
    BIGINT id PK
    BIGINT user_id FK
    CHAR token_family_id "IDX; rotation family"
    BINARY refresh_token_hash UK
    VARCHAR status "ACTIVE/ROTATED/REVOKED/EXPIRED"
    DATETIME expires_at
    DATETIME revoked_at
  }
  sys_user_address {
    BIGINT id PK
    BIGINT user_id FK
    VARBINARY receiver_cipher
    VARBINARY phone_cipher
    BINARY phone_hash
    VARBINARY detail_cipher
    TINYINT is_default
    BIGINT default_user_guard UK
    DATETIME deleted_at
  }
```

### 2.2 ER-02 商品目录与搜索词

> **用途与视角**：看商品主数据如何组织。`mall_sku.spec_hash` 唯一键保证"同商品同规格组合"不重复；`mall_product.search_version` 是 Outbox 同步到 ES 的版本依据。

```mermaid
erDiagram
  mall_category ||--o{ mall_product : "归属"
  mall_brand ||--o{ mall_product : "归属"
  mall_category ||--o{ mall_category_attribute : "挂属性"
  mall_attribute ||--o{ mall_category_attribute : "被挂载"
  mall_product ||--o{ mall_sku : "包含 SKU"
  mall_product ||--o{ mall_product_media : "包含媒体"
  mall_product ||--o{ mall_product_attribute : "包含属性值"
  mall_product ||--o{ mall_product_promotion : "包含促销"
  mall_sku ||--o{ mall_sku_spec : "规格快照"
  mall_product ||--o{ mall_product_review : "被评价"
  mall_product_review ||--o{ mall_review_media : "包含图片"

  mall_product {
    BIGINT id PK
    VARCHAR product_no UK
    BIGINT category_id FK
    BIGINT brand_id FK
    VARCHAR title
    JSON selling_points
    VARCHAR status "DRAFT/PENDING_REVIEW/ON_SALE/OFF_SALE"
    INT version
    BIGINT search_version
    DATETIME published_at
    DATETIME deleted_at
  }
  mall_sku {
    BIGINT id PK
    BIGINT product_id FK
    VARCHAR sku_code UK
    VARCHAR barcode UK
    JSON spec_json
    BINARY spec_hash "与 product_id 组合唯一"
    DECIMAL sale_price
    VARCHAR status "ENABLED/DISABLED"
    INT version
  }
  mall_product_media {
    BIGINT id PK
    BIGINT product_id FK
    BIGINT file_id FK
    VARCHAR media_type "IMAGE/VIDEO/DOCUMENT"
    TINYINT is_primary
  }
```

### 2.3 ER-03 交易：购物车、订单与支付

> **用途与视角**：看交易主链的数据结构。三处关键设计：订单的 `idempotency_key + request_hash`（幂等）、`mall_order_item` 的**快照列**（商品改名不改历史订单）、`mall_payment.success_order_guard` 生成列（一单只能一次成功支付）。

```mermaid
erDiagram
  sys_user ||--o{ mall_cart : "拥有"
  mall_cart ||--o{ mall_cart_item : "包含"
  mall_sku ||--o{ mall_cart_item : "被加入"
  sys_user ||--o{ mall_order : "下单"
  mall_order ||--o{ mall_order_item : "包含"
  mall_order ||--|| mall_order_address : "收货快照"
  mall_order ||--o{ mall_order_status_log : "状态流水"
  mall_order ||--o{ mall_payment : "支付尝试"
  mall_order ||--o{ mall_shipment : "履约"

  mall_order {
    BIGINT id PK
    VARCHAR order_no UK
    BIGINT user_id FK
    VARCHAR status "PENDING_PAYMENT/PAID/PICKING/SHIPPED/COMPLETED/CANCELLED/AFTER_SALE"
    DECIMAL payable_amount
    DECIMAL paid_amount
    VARCHAR idempotency_key "与 user_id 组合唯一"
    BINARY request_hash
    BINARY preview_token_hash
    VARCHAR remark
    INT version
    DATETIME paid_at
  }
  mall_order_item {
    BIGINT id PK
    BIGINT order_id FK
    BIGINT product_id FK
    BIGINT sku_id FK
    VARCHAR title_snapshot
    JSON spec_snapshot
    DECIMAL unit_price
    INT quantity
    DECIMAL line_amount
    INT shipped_qty
    INT after_sale_qty
  }
  mall_payment {
    BIGINT id PK
    VARCHAR payment_no UK
    BIGINT order_id FK
    VARCHAR method "MOCK"
    VARCHAR status "INIT/PROCESSING/SUCCESS/FAILED/CANCELLED"
    BIGINT success_order_guard UK "生成列：一单一次成功"
    DECIMAL amount
    VARCHAR idempotency_key UK
    DATETIME paid_at
  }
  mall_order_status_log {
    BIGINT id PK
    BIGINT order_id FK
    VARCHAR from_status
    VARCHAR to_status
    VARCHAR actor_type "USER/STAFF/SYSTEM/CALLBACK"
    DATETIME created_at
  }
```

### 2.4 ER-04 库存、履约、异常与售后

> **用途与视角**：看"货与单"的流转。`mall_inventory.available_qty` 是生成列（`on_hand_qty - reserved_qty`），配合 CHECK 保证预占不超过在手量；售后事件表只追加。

```mermaid
erDiagram
  mall_warehouse ||--o{ mall_inventory : "持有"
  mall_sku ||--o{ mall_inventory : "被库存"
  mall_inventory ||--o{ mall_inventory_log : "变更流水"
  mall_order ||--o{ mall_shipment : "发货单"
  mall_shipment ||--o{ mall_shipment_item : "包含"
  mall_shipment ||--o{ mall_shipment_event : "物流事件"
  mall_order ||--o{ mall_order_exception : "异常"
  mall_order ||--o{ mall_after_sale : "售后"
  mall_after_sale ||--o{ mall_after_sale_item : "售后明细"
  mall_after_sale ||--o{ mall_after_sale_attachment : "凭证"
  mall_after_sale ||--o{ mall_after_sale_event : "事件"

  mall_inventory {
    BIGINT id PK
    BIGINT warehouse_id FK
    BIGINT sku_id FK
    INT on_hand_qty
    INT reserved_qty
    INT available_qty "生成列 on_hand-reserved"
    INT version
  }
  mall_inventory_log {
    BIGINT id PK
    BIGINT inventory_id FK
    VARCHAR txn_type "RESERVE/RELEASE/SHIP_DEDUCT/ADJUST/RETURN_IN"
    INT delta_qty
    VARCHAR reason
    CHAR trace_id
  }
  mall_shipment {
    BIGINT id PK
    VARCHAR shipment_no UK
    BIGINT order_id FK
    VARCHAR carrier
    VARCHAR tracking_no UK
    VARCHAR status "CREATED/PICKING/SHIPPED/IN_TRANSIT/DELIVERED/EXCEPTION"
  }
  mall_after_sale {
    BIGINT id PK
    VARCHAR after_sale_no UK
    BIGINT order_id FK
    BIGINT user_id FK
    VARCHAR type "RETURN_REFUND/REFUND_ONLY(EXCHANGE 待 DB-02)"
    VARCHAR status "SUBMITTED..CLOSED 共 9 态"
    DECIMAL requested_amount
    DECIMAL approved_amount
    INT version
  }
```

### 2.5 ER-05 知识库与 RAG

> **用途与视角**：看 RAG 的"证据链"如何落库：知识源 → 版本 → 分块，会话 → 消息 → 引用（**引用带来源/版本/页码/原文快照**），Trace 记录每轮检索与生成指标，`ai_retrieval_hit` 保存 BM25/KNN/RRF 三路排名。

```mermaid
erDiagram
  ai_knowledge_source ||--o{ ai_knowledge_version : "版本"
  ai_knowledge_version ||--o{ ai_knowledge_chunk : "分块"
  ai_faq ||--o{ ai_faq_version : "版本"
  ai_knowledge_version ||--o{ ai_faq_version : "可绑定"
  ai_chat_session ||--o{ ai_chat_message : "消息"
  ai_chat_message ||--o{ ai_message_citation : "引用"
  ai_chat_message ||--o{ ai_message_feedback : "反馈"
  ai_chat_session ||--o{ ai_trace : "追踪"
  ai_trace ||--o{ ai_retrieval_hit : "召回明细"
  ai_model_profile ||--o{ ai_trace : "对话模型"
  ai_prompt_version ||--o{ ai_trace : "Prompt 版本"

  ai_knowledge_source {
    BIGINT id PK
    VARCHAR source_code UK
    VARCHAR source_type "MANUAL/FAQ/PRODUCT_SPEC/AFTER_SALE_POLICY/OTHER"
    BIGINT product_id FK
    VARCHAR status "ENABLED/DISABLED"
  }
  ai_knowledge_version {
    BIGINT id PK
    BIGINT source_id FK
    INT version_no "与 source_id 组合唯一"
    BIGINT file_id FK
    BINARY content_hash
    VARCHAR status "UPLOADED/PARSING/INDEXING/ACTIVE/FAILED/NEEDS_REVIEW/DISABLED"
    BIGINT active_source_guard UK "生成列：每源单 ACTIVE"
    VARCHAR parser_version
    INT chunk_count
  }
  ai_knowledge_chunk {
    BIGINT id PK
    BIGINT source_id FK
    BIGINT knowledge_version_id FK
    INT chunk_no
    VARCHAR es_doc_id UK
    INT page_from
    INT page_to
    BINARY content_hash
    VARCHAR status "INDEXED/DELETED/FAILED"
  }
  ai_chat_session {
    BIGINT id PK
    CHAR session_no UK
    BIGINT user_id FK
    BINARY guest_key_hash
    BIGINT product_id FK
    VARCHAR status "ACTIVE/CLOSED/DELETED"
    TINYINT ai_paused
    DATETIME last_message_at
  }
  ai_chat_message {
    BIGINT id PK
    BIGINT session_id FK
    INT sequence_no "与 session_id 组合唯一"
    VARCHAR sender_type "USER/ASSISTANT/AGENT/SYSTEM"
    VARCHAR status "PENDING/STREAMING/COMPLETED/FAILED/CANCELLED"
    MEDIUMTEXT content
    CHAR trace_id
    JSON metadata_json "建议记录 {round, slots}"
  }
  ai_message_citation {
    BIGINT id PK
    BIGINT message_id FK
    BIGINT knowledge_version_id FK
    BIGINT chunk_id FK
    BIGINT product_id FK
    INT ordinal
    INT page_no
    VARCHAR source_title_snapshot
    TEXT quote_snapshot
  }
  ai_trace {
    BIGINT id PK
    CHAR trace_id UK
    VARCHAR route "KNOWLEDGE/SEARCH/REALTIME_PRODUCT/ORDER/DELIVERY/MIXED/HUMAN"
    VARCHAR status "RECEIVED..CANCELLED 共 8 态"
    VARCHAR index_version
    INT retrieval_ms
    INT first_token_ms
    INT evidence_count
    INT tool_count
  }
  ai_retrieval_hit {
    BIGINT id PK
    BIGINT trace_pk FK
    VARCHAR retriever_type "BM25/KNN/RRF"
    SMALLINT rank_no
    BIGINT chunk_id FK
    BIGINT product_id FK
    DECIMAL score
    TINYINT selected_for_prompt
  }
```

### 2.6 ER-06 客服、评测、MCP 与运维

> **用途与视角**：看"质量闭环"如何落库：工单（同会话唯一活动工单）→ 质量问题 → 黄金集评测（冻结模型/Prompt/索引版本）；MCP 工具版本 + 调用审计；Outbox 与索引作业驱动异步。

```mermaid
erDiagram
  ai_chat_session ||--o{ cs_ticket : "被接管"
  cs_ticket ||--o{ cs_ticket_event : "事件"
  ai_trace ||--o{ ai_quality_issue : "质量问题"
  ai_eval_dataset ||--o{ ai_eval_case : "案例"
  ai_eval_case ||--o{ ai_eval_case_source : "期望来源"
  ai_eval_dataset ||--o{ ai_eval_run : "运行"
  ai_eval_run ||--o{ ai_eval_result : "结果"
  ai_mcp_tool ||--o{ ai_mcp_tool_version : "版本"
  ai_mcp_tool ||--o{ ai_mcp_tool_role : "角色授权"
  ai_mcp_tool_version ||--o{ ai_mcp_call : "被调用"

  cs_ticket {
    BIGINT id PK
    VARCHAR ticket_no UK
    BIGINT session_id FK
    BIGINT assignee_id FK
    VARCHAR status "OPEN/ASSIGNED/IN_PROGRESS/RESOLVED/CLOSED"
    VARCHAR priority "LOW/NORMAL/HIGH/URGENT"
    BIGINT active_session_guard UK "生成列：同会话单活动工单"
  }
  ai_eval_run {
    BIGINT id PK
    VARCHAR run_no UK
    BIGINT dataset_id FK
    BIGINT chat_model_profile_id FK
    BIGINT embedding_model_profile_id FK
    BIGINT prompt_version_id FK
    VARCHAR index_version
    VARCHAR status "PENDING/RUNNING/SUCCEEDED/FAILED/CANCELLED"
  }
  ai_eval_result {
    BIGINT id PK
    BIGINT run_id FK
    BIGINT case_id FK
    BIGINT trace_pk FK
    DECIMAL recall_at_5
    DECIMAL mrr
    TINYINT citation_correct
    TINYINT refusal_correct
    TINYINT tool_success
  }
  ai_mcp_tool_version {
    BIGINT id PK
    BIGINT tool_id FK
    INT version_no
    JSON input_schema
    JSON output_schema
    INT timeout_ms "100..3000"
    VARCHAR status "DRAFT/ACTIVE/RETIRED"
    BIGINT active_tool_guard UK "生成列"
  }
  ops_outbox_event {
    BIGINT id PK
    CHAR event_id UK
    VARCHAR aggregate_type "PRODUCT/KNOWLEDGE"
    BIGINT aggregate_id
    BIGINT aggregate_version
    VARCHAR event_type "PRODUCT_UPSERT/PRODUCT_DELETE/KNOWLEDGE_PUBLISHED/KNOWLEDGE_DISABLED"
    VARCHAR status "NEW/PROCESSING/PUBLISHED/RETRY_WAIT/DEAD"
  }
  ops_index_job {
    BIGINT id PK
    VARCHAR job_no UK
    BINARY idempotency_key
    VARCHAR job_type "PRODUCT_UPSERT/PRODUCT_DELETE/KNOWLEDGE_INDEX/KNOWLEDGE_DELETE/FULL_REBUILD"
    VARCHAR stage "PENDING/PARSE/SPLIT/EMBED/WRITE_ES/VERIFY/SWITCH_ALIAS/DONE"
    VARCHAR status "PENDING/RUNNING/RETRY_WAIT/SUCCEEDED/FAILED/CANCELLED"
    TINYINT progress_percent
  }
```

---

## 第 3 章 领域模型 / 类图：聚合、领域服务、仓储与依赖方向

### 3.1 模块分层依赖总览

> **用途与视角**：从"代码组织"的视角看 12 个模块与 4 个分层。所有模块内部结构一致；`shared` 是内核，不允许反向依赖业务模块（已有 ArchUnit 测试守护）。

```mermaid
classDiagram
  namespace shared {
    class TraceIdFilter
    class TraceIdGenerator
    class ApiResponse
    class BusinessException
  }
  namespace auth { class AuthApi
    class AuthApplicationService
    class UserRepository }
  namespace catalog { class CatalogApi
    class CatalogApplicationService
    class ProductRepository }
  namespace search { class SearchApi
    class SearchApplicationService
    class ProductReadPort }
  namespace trade { class TradeApi
    class OrderApplicationService
    class OrderRepository }
  namespace fulfillment { class FulfillmentApi
    class FulfillmentApplicationService
    class InventoryRepository }
  namespace knowledge { class KnowledgeApi
    class KnowledgeApplicationService
    class KnowledgeVersionRepository }
  namespace rag { class RagApi
    class AssistantApplicationService
    class ChatSessionRepository }
  namespace mcp { class McpApi
    class McpToolApplicationService
    class McpToolRepository }
  namespace support { class SupportApi
    class SupportApplicationService
    class TicketRepository }
  namespace admin { class AdminApi
    class AdminApplicationService
    class ConfigRepository }
  namespace file { class FileApi
    class FileApplicationService
    class FileObjectRepository }

  auth ..> shared
  catalog ..> shared
  search ..> shared
  trade ..> shared
  fulfillment ..> shared
  knowledge ..> shared
  rag ..> shared
  mcp ..> shared
  support ..> shared
  admin ..> shared
  file ..> shared
```

### 3.2 CP-01 身份与目录聚合（M01 + M02）

> **用途与视角**：从"聚合边界"的视角看，聚合内保证一致性、聚合间只通过 ID 引用。仓储接口定义在 `domain`，实现落在 `infrastructure`。

```mermaid
classDiagram
  class User {
    <<AggregateRoot>>
    -Long id
    -String username
    -String passwordHash
    -UserStatus status
    -int failedLoginCount
    -Instant lockedUntil
    -int version
    +register()
    +recordLoginFailure()
    +lockUntil(Instant)
    +changePassword(String)
  }
  class AuthSession {
    <<Entity>>
    -Long id
    -String tokenFamilyId
    -byte[] refreshTokenHash
    -SessionStatus status
    -Instant expiresAt
    +rotate(byte[] newHash)
    +revoke()
  }
  class Address {
    <<Entity>>
    -Long id
    -String receiverCipher
    -String phoneCipher
    -byte[] phoneHash
    -boolean isDefault
    +markDefault()
    +decryptFor(Long requesterId)
  }
  class UserRepository {
    <<interface>>
    +findByUsername(String)
    +findById(Long)
    +save(User)
  }
  class AddressRepository {
    <<interface>>
    +findDefaultByUser(Long)
    +save(Address)
  }
  class AuthDomainService {
    +authenticate(String, String)
    +issueTokenFamily(User)
    +verifyAndRotate(byte[])
  }
  class Product {
    <<AggregateRoot>>
    -Long id
    -String productNo
    -ProductStatus status
    -Long searchVersion
    -int version
    +addSku(Sku)
    +submitForReview()
    +publish()
    +offSale()
  }
  class Sku {
    <<Entity>>
    -Long id
    -String skuCode
    -byte[] specHash
    -BigDecimal salePrice
    -SkuStatus status
  }
  class ProductRepository {
    <<interface>>
    +findById(Long)
    +save(Product)
    +touchSearchVersion(Long)
  }
  UserRepository ..> User
  AddressRepository ..> Address
  ProductRepository ..> Product
  AuthDomainService ..> UserRepository
  note for AuthSession "AuthSession 与 User 是两个独立聚合：会话通过 user_id 弱引用用户，不放入 User 聚合内"
```

### 3.3 CP-02 交易聚合（M04）

> **用途与视角**：Cart、Order 是两个独立聚合，Payment 独立成聚合（因为支付幂等与订单状态机解耦）；跨聚合一致性由 `OrderApplicationService` 在**单事务**内协调，库存预占走 `InventoryPort`。

```mermaid
classDiagram
  class Cart {
    <<AggregateRoot>>
    -Long id
    -Long userId
    -CartStatus status
    +addItem(Long skuId, int qty)
    +changeQty(Long itemId, int qty)
    +select(Long itemId, boolean selected)
    +selectedItems()
  }
  class CartItem {
    <<Entity>>
    -Long id
    -Long skuId
    -int quantity
    -boolean selected
    -int version
  }
  class CartRepository {
    <<interface>>
    +findActiveByUser(Long)
    +save(Cart)
  }
  class Order {
    <<AggregateRoot>>
    -Long id
    -String orderNo
    -OrderStatus status
    -BigDecimal payableAmount
    -String idempotencyKey
    -byte[] previewTokenHash
    -int version
    +createFrom(CartSnapshot, AddressSnapshot, String idemKey)
    +markPaid(BigDecimal)
    +cancel(String reason)
    +startPicking()
    +ship()
    +complete()
  }
  class OrderItem {
    <<Entity>>
    -Long id
    -String titleSnapshot
    -BigDecimal unitPrice
    -int quantity
    -int afterSaleQty
  }
  class Payment {
    <<AggregateRoot>>
    -Long id
    -String paymentNo
    -PaymentStatus status
    -BigDecimal amount
    -String idempotencyKey
    +start()
    +succeed(String txnNo)
    +fail(String code)
  }
  class InventoryPort {
    <<interface>>
    +reserve(List~SkuQty~, String idemKey)
    +release(String idemKey)
    +deductOnShip(String idemKey)
  }
  class OrderApplicationService {
    +previewCheckout(Long userId)
    +createOrder(Long userId, CreateOrderCommand, String idemKey)
    +cancelPending(Long userId, Long orderId)
  }
  class OrderRepository {
    <<interface>>
    +findByIdemKey(Long userId, String idemKey)
    +save(Order)
  }
  class OrderDomainService {
    +assertTransition(OrderStatus from, OrderStatus to, ActorType)
  }
  Cart "1" *-- "0..*" CartItem
  Order "1" *-- "1..*" OrderItem
  OrderApplicationService ..> CartRepository
  OrderApplicationService ..> OrderRepository
  OrderApplicationService ..> InventoryPort
  OrderApplicationService ..> OrderDomainService
  OrderRepository ..> Order
  CartRepository ..> Cart
  note for OrderApplicationService "事务边界：预览（只读）→ 建单（事务 A：订单+明细+快照+预占+Outbox）"
  note for Payment "与订单状态机解耦：支付成功后再由订单域标记 PAID（幂等保护）"
```

### 3.4 CP-03 履约与售后聚合（M05）

```mermaid
classDiagram
  class Inventory {
    <<AggregateRoot>>
    -Long id
    -Long warehouseId
    -Long skuId
    -int onHandQty
    -int reservedQty
    -int availableQty
    -int version
    +reserve(int qty)
    +release(int qty)
    +shipDeduct(int qty)
    +adjust(int delta, String reason)
  }
  class InventoryLog {
    <<Entity>>
    -String txnType
    -int deltaQty
    -String reason
    -String traceId
  }
  class Shipment {
    <<AggregateRoot>>
    -Long id
    -String shipmentNo
    -String carrier
    -String trackingNo
    -ShipmentStatus status
    +pick()
    +ship(String carrier, String trackingNo)
    +appendEvent(ShipmentEventType, Instant)
  }
  class AfterSale {
    <<AggregateRoot>>
    -Long id
    -String afterSaleNo
    -AfterSaleType type
    -AfterSaleStatus status
    -BigDecimal requestedAmount
    -int version
    +submit(List~Line~, String reason)
    +approve(BigDecimal amount, Long reviewerId)
    +reject(String reason)
    +receive(Instant)
  }
  class InventoryRepository {
    <<interface>>
    +findForUpdate(Long warehouseId, Long skuId)
    +save(Inventory)
  }
  class ShipmentRepository {
    <<interface>>
    +findByOrder(Long)
    +save(Shipment)
  }
  class AfterSaleRepository {
    <<interface>>
    +findById(Long)
    +save(AfterSale)
  }
  class FulfillmentApplicationService {
    +claimQueue(Long warehouseId)
    +ship(ShipCommand)
    +adjustStock(AdjustCommand)
    +reviewAfterSale(ReviewCommand)
  }
  FulfillmentApplicationService ..> InventoryRepository
  FulfillmentApplicationService ..> ShipmentRepository
  FulfillmentApplicationService ..> AfterSaleRepository
  Inventory "1" *-- "0..*" InventoryLog
  Shipment "1" *-- "1..*" ShipmentEvent
```

### 3.5 CP-04 知识与 RAG 聚合（M06 + M07 + M08）

> **用途与视角**：KnowledgeSource 聚合负责"知识可信"，ChatSession 聚合负责"对话一致"，两者通过 `ai_message_citation` 的**快照字段**弱耦合（知识版本变了，历史引用仍可复现）。

```mermaid
classDiagram
  class KnowledgeSource {
    <<AggregateRoot>>
    -Long id
    -String sourceCode
    -KnowledgeSourceType sourceType
    -Long productId
    +publish(Long versionId)
    +rollbackTo(Long versionId, String reason)
    +disable()
  }
  class KnowledgeVersion {
    <<Entity>>
    -Long id
    -int versionNo
    -byte[] contentHash
    -KnowledgeVersionStatus status
    -String parserVersion
    +markParsing()
    +markIndexing()
    +activate()
    +fail(String code, String msg)
  }
  class KnowledgeChunk {
    <<Entity>>
    -int chunkNo
    -String esDocId
    -int pageFrom
    -byte[] contentHash
    -ChunkStatus status
  }
  class ChatSession {
    <<AggregateRoot>>
    -Long id
    -String sessionNo
    -Long userId
    -byte[] guestKeyHash
    -boolean aiPaused
    +appendMessage(SenderType, String)
    +nextSequence()
    +pauseAi()
    +close()
  }
  class ChatMessage {
    <<Entity>>
    -int sequenceNo
    -SenderType senderType
    -MessageStatus status
    -String content
    -String traceId
  }
  class Citation {
    <<ValueObject>>
    -int ordinal
    -String sourceTitleSnapshot
    -Integer sourceVersionSnapshot
    -String quoteSnapshot
  }
  class KnowledgeRepository {
    <<interface>>
    +findSource(Long)
    +saveVersion(KnowledgeVersion)
  }
  class ChatSessionRepository {
    <<interface>>
    +findById(Long)
    +save(ChatSession)
  }
  class KnowledgeDomainService {
    +verifyChunks(versionId)
    +switchAlias(versionId)
  }
  class AssistantDomainService {
    +extractSlots(String userText)
    +decideNextStep(Slots, int candidateCount, int round)
    +assertEvidenceOrRefuse(List~Citation~)
  }
  class McpToolPort {
    <<interface>>
    +invoke(String toolCode, JSON args, int timeoutMs)
  }
  KnowledgeSource "1" *-- "1..*" KnowledgeVersion
  KnowledgeVersion "1" *-- "0..*" KnowledgeChunk
  ChatSession "1" *-- "1..*" ChatMessage
  ChatMessage "1" *-- "0..*" Citation
  KnowledgeRepository ..> KnowledgeSource
  ChatSessionRepository ..> ChatSession
  AssistantDomainService ..> McpToolPort
  note for AssistantDomainService "导购决策：槽位不足→追问（≤5 轮）；候选≤阈值→输出 Top-3 + 理由 + 引用"
```

### 3.6 CP-05 支撑域（M09/M10/M11）

```mermaid
classDiagram
  class SupportTicket {
    <<AggregateRoot>>
    -Long id
    -String ticketNo
    -Long sessionId
    -Long assigneeId
    -TicketStatus status
    +takeOver(Long agentId)
    +reply(String content)
    +resolve()
    +close()
  }
  class EvalDataset {
    <<AggregateRoot>>
    -Long id
    -String datasetCode
    -DatasetStatus status
    +freeze()
    +addCase(EvalCase)
  }
  class EvalRun {
    <<AggregateRoot>>
    -String runNo
    -String indexVersion
    -RunStatus status
    +recordResult(EvalResult)
    +summarize()
  }
  class ConfigProfile {
    <<AggregateRoot>>
    -String configKey
    -int versionNo
    -boolean isSensitive
    +publish()
    +retire()
  }
  class FileObject {
    <<AggregateRoot>>
    -String objectKey
    -FileBizType bizType
    -FileStatus status
    -String contentType
    -long sizeBytes
    +confirm()
  }
  class TicketRepository { <<interface>> }
  class EvalRepository { <<interface>> }
  class ConfigRepository { <<interface>> }
  class FileRepository { <<interface>> }
  TicketRepository ..> SupportTicket
  EvalRepository ..> EvalDataset
  EvalRepository ..> EvalRun
  ConfigRepository ..> ConfigProfile
  FileRepository ..> FileObject
```

---

## 第 4 章 分层架构与组件依赖图

### 4.1 四层职责与依赖方向

> **用途与视角**：从"改一处代码要动哪几层"的视角看分层。依赖单向向内，`infrastructure` 以"实现端口"的方式接外部世界。

```mermaid
flowchart TB
  subgraph API[表现层 api]
    C1[XxxController<br/>请求校验 · HTTP 状态映射]
    D1[Request/Response DTO<br/>OpenAPI 注解]
    S1[SseEmitter 适配<br/>事件 id/type/seq/traceId]
  end
  subgraph APP[应用层 application]
    A1[XxxApplicationService<br/>用例编排 · 事务边界]
    A2[Command/Query 对象]
    A3[权限与 owner 策略调用]
    A4[幂等与 Outbox 提交]
  end
  subgraph DOM[领域层 domain]
    E1[聚合根 · 实体 · 值对象]
    E2[DomainService<br/>状态机与不变量]
    E3[Repository/Port 接口]
  end
  subgraph INF[基础设施层 infrastructure]
    I1[MyBatis Mapper / RepositoryImpl]
    I2[Redis / ES / MinIO 适配器]
    I3[外部模型 API / MCP 客户端]
    I4[加密与 ID 生成 / Outbox Worker]
  end

  API --> APP --> DOM
  INF -.实现端口.-> E3
  INF -.实现端口.-> A2
  C1 --> A1
  A1 --> E1
  A1 --> E2
  A1 --> E3
  I1 --> DB[(MySQL)]
  I2 --> RDS[(Redis)]
  I2 --> ESI[(Elasticsearch)]
  I2 --> OSS[(MinIO)]
  I3 --> EXT[(外部 Chat/Embedding API)]

  classDef infra fill:#E1F5EE,stroke:#0F6E56,color:#04342C
  class I1,I2,I3,I4 infra
```

### 4.2 模块依赖图（含允许/禁止方向）

> **用途与视角**：从"模块能不能互相 import"的视角看边界。模块间只允许调用对方 `application` 层暴露的 Facade；禁止跨模块直接用 Mapper、Repository 实现或数据库实体。

```mermaid
flowchart LR
  subgraph 上游业务
    AUTH[auth]
    CAT[catalog]
    FILE[file]
  end
  subgraph 中游业务
    SEA[search]
    TRD[trade]
    KNW[knowledge]
  end
  subgraph 下游业务
    FUL[fulfillment]
    RAG[rag]
    SUP[support]
  end
  ADM[admin]
  SH[(shared 内核)]

  CAT --> AUTH
  SEA --> CAT
  TRD --> CAT
  TRD --> AUTH
  FUL --> TRD
  FUL --> CAT
  KNW --> FILE
  KNW --> CAT
  RAG --> KNW
  RAG --> SEA
  RAG --> MCP[mcp]
  RAG --> TRD
  SUP --> RAG
  ADM --> AUTH
  ADM --> CAT
  ADM --> KNW
  ADM --> FUL
  ADM --> SUP
  AUTH --> SH
  CAT --> SH
  TRD --> SH
  RAG --> SH
  ADM --> SH
  SH -.禁止反向依赖.-> AUTH

  classDef kernel fill:#EEEDFE,stroke:#534AB7,color:#26215C
  class SH kernel
```

### 4.3 一次写请求的调用链与对象转换边界

> **用途与视角**：从"一个 HTTP 请求在代码里怎么走"的视角看各层职责归属。注意三处转换边界：DTO→Command、领域对象→持久化对象、聚合→Response DTO。

```mermaid
sequenceDiagram
  autonumber
  participant FW as 前端 Vue
  participant FIL as TraceIdFilter
  participant CTL as XxxController (api)
  participant APP as XxxApplicationService (application)
  participant DOM as 聚合/领域服务 (domain)
  participant REP as XxxRepositoryImpl (infrastructure)
  participant DB as MySQL

  FW->>FIL: POST /api/v1/orders (Idempotency-Key)
  FIL->>CTL: 注入 traceId，进入安全链
  CTL->>CTL: Bean Validation 校验 DTO
  CTL->>APP: 转换 DTO → CreateOrderCommand
  APP->>REP: findByUserIdAndIdempotencyKey
  REP->>DB: SELECT ... FOR UPDATE
  DB-->>REP: 已存在则直接返回原结果（幂等命中）
  APP->>DOM: Order.createFrom(...) 执行不变量校验
  DOM-->>APP: 领域异常 → 映射为 409/422
  APP->>REP: save(Order) + 写 Outbox（同事务）
  REP->>DB: INSERT order / order_item / address_snapshot / outbox
  DB-->>REP: OK
  APP-->>CTL: 聚合 → OrderResponse DTO
  CTL-->>FW: 201 + ApiResponse(code=0, traceId)
```

---

## 第 5 章 时序图：核心业务流程（含异常分支与回滚路径）

> 本章 10 张图按子域拆分。约定：所有写操作均带 `Idempotency-Key`；所有跨聚合一致性在**单事务**内完成；外部调用（模型/ES/物流）**不放在长事务内**。

### 5.1 SQ-01 注册、登录与令牌轮换（M01）

> **用途与视角**：看认证链路的正常流与两条异常流（密码错误锁定、刷新令牌重放）。重放会撤销整个 token family。

```mermaid
sequenceDiagram
  autonumber
  participant U as 用户
  participant C as AuthController
  participant S as AuthApplicationService
  participant D as AuthDomainService
  participant R as UserRepository
  participant RD as Redis
  participant DB as MySQL

  U->>C: POST /api/v1/auth/login {username, password}
  C->>RD: 限流检查 rate:login:{ip}
  alt 超过阈值
    RD-->>C: 超限
    C-->>U: 429 + Retry-After
  else 正常
    C->>S: login(cmd)
    S->>R: findByUsername
    alt 用户不存在或密码错误
      S->>R: recordLoginFailure (15 分钟窗口内 +1)
      alt 失败 ≥5 次
        S->>R: lockUntil(now+15min)
        S-->>C: 账号已锁定
        C-->>U: 401 账号或密码错误
      else
        C-->>U: 401 用户名或密码错误
      end
    else 凭证正确
      S->>D: authenticate + issueTokenFamily
      D->>DB: INSERT sys_auth_session (refresh_token_hash)
      S-->>C: accessToken + refresh Cookie
      C-->>U: 200 + ApiResponse
    end
  end

  Note over U,DB: 静默刷新与重放检测
  U->>C: POST /api/v1/auth/refresh (Cookie)
  C->>S: refresh()
  S->>DB: SELECT sys_auth_session WHERE refresh_token_hash = ?
  alt 令牌已 ROTATED/REVOKED（重放）
    S->>DB: UPDATE 整个 token_family → REVOKED（回滚路径）
    S->>RD: 写 auth:refresh:revoked:{hash}
    S-->>C: 401 SESSION_REVOKED
    C-->>U: 401 并要求重新登录
  else 令牌有效
    S->>DB: 旧会话 → ROTATED，插入新会话（轮换）
    S-->>C: 新 accessToken + 新 refresh Cookie
  end
```

### 5.2 SQ-02 商品发布 → Outbox → ES 索引（M02 + M03）

> **用途与视角**：看"MySQL 是事实源、ES 是读模型"如何通过 Outbox 落地，以及失败重试与死信路径。

```mermaid
sequenceDiagram
  autonumber
  participant OP as 运营
  participant C as ProductAdminController
  participant S as CatalogApplicationService
  participant D as Product (聚合)
  participant DB as MySQL
  participant W as OutboxWorker (search)
  participant ES as Elasticsearch

  OP->>C: POST /api/v1/admin/products/{id}/publish
  C->>S: publish(productId)
  S->>D: 校验发布门禁（SKU/媒体/价格/知识绑定）
  alt 门禁不通过
    D-->>S: GateNotSatisfied(缺失项列表)
    S-->>C: 422 + 缺失项
    C-->>OP: 页面显示缺失项，提交按钮保持禁用
  else 门禁通过
    S->>DB: 事务：product.status=ON_SALE, search_version+1
    S->>DB: 同事务写 ops_outbox_event(PRODUCT_UPSERT, aggregate_version)
    S->>DB: 同事务写 sys_audit_log(action=PRODUCT_PUBLISH)
    DB-->>S: commit
    S-->>C: 200
    Note over W,ES: 异步阶段（不在请求事务内）
    W->>DB: 取 status=NEW 且 next_attempt_at<=now
    W->>ES: upsert 文档（external_gte: search_version）
    alt 写入失败
      W->>DB: status=RETRY_WAIT, retry_count+1, next_attempt_at=退避
      alt retry_count > max
        W->>DB: status=DEAD（死信）
        W->>DB: 写 ops_alert_event(component=INDEXER, severity=WARNING)
      end
    else 成功
      W->>DB: status=PUBLISHED, processed_at=now
    end
  end
  Note over OP,DB: 回滚路径：事务内任一步失败 → 商品状态与 Outbox 一起回滚，前端收到 5xx 后可安全重试（幂等）
```

### 5.3 SQ-03 购物车 → 结算预览 → 幂等建单（M04，含库存不足回滚）

> **用途与视角**：看下单的完整事务边界与三个校验点（地址、价格、库存）以及冲突回滚。

```mermaid
sequenceDiagram
  autonumber
  participant U as 消费者
  participant CT as CartController
  participant TS as TradeApplicationService
  participant CR as CartRepository
  participant IP as InventoryPort
  participant OR as OrderRepository
  participant DB as MySQL
  participant RD as Redis

  U->>CT: POST /api/v1/cart/items {skuId, quantity}
  CT->>TS: addToCart
  TS->>IP: 校验 SKU 可售与可用库存
  alt 下架或缺货
    TS-->>CT: 409 + 逐行冲突原因
    CT-->>U: 购物车行内提示（不可整单提交）
  else 可加购
    TS->>CR: save(Cart)
    TS->>RD: DEL cart:{userId}
    CT-->>U: 200
  end

  U->>CT: POST /api/v1/checkout-previews
  CT->>TS: previewCheckout(userId)
  TS->>DB: 读取地址、SKU 价格、库存
  TS->>TS: 服务端金额重算（忽略前端传值）
  TS->>RD: SET checkout:preview:{token} (TTL 10min)
  TS-->>CT: {previewToken, payableAmount, diffs}
  CT-->>U: 结算页展示服务端金额与差异提示

  U->>CT: POST /api/v1/orders (Idempotency-Key)
  CT->>TS: createOrder(cmd)
  TS->>OR: findByIdemKey(userId, idemKey)
  alt 幂等命中
    OR-->>TS: 已存在订单
    TS-->>CT: 200 + 原订单（不重复建单）
  else 首次
    TS->>RD: 校验并消费 previewToken
    alt token 过期
      TS-->>CT: 409 PREVIEW_EXPIRED
      CT-->>U: 保留输入并要求重新预览
    else token 有效
      TS->>DB: BEGIN
      TS->>IP: reserve(skuList, idemKey) —— 固定 SKU 锁序
      alt 库存不足
        IP-->>TS: OutOfStock
        TS->>DB: ROLLBACK（订单与预占一起回滚）
        TS-->>CT: 409 OUT_OF_STOCK + 冲突 SKU
        CT-->>U: 提示并回购物车
      else 预占成功
        TS->>OR: save(Order + OrderItem + OrderAddress 快照)
        TS->>DB: INSERT mall_order_status_log(PENDING_PAYMENT, actor=USER)
        TS->>DB: COMMIT
        TS-->>CT: 201 + orderNo/payableAmount
        CT-->>U: 跳转支付
      end
    end
  end
```

### 5.4 SQ-04 模拟支付（幂等 + 重复回调 + 超时取消竞态）

> **用途与视角**：看支付与订单状态机解耦后的**竞态裁决**：支付回调与 30 分钟自动取消同时到达时，谁先拿到行锁谁生效。

```mermaid
sequenceDiagram
  autonumber
  participant U as 消费者
  participant PC as PaymentController
  participant PS as PaymentApplicationService
  participant PR as PaymentRepository
  participant OS as OrderApplicationService
  participant DB as MySQL
  participant JOB as 超时取消任务

  U->>PC: POST /api/v1/payments/mock-pay {orderNo} (Idempotency-Key)
  PC->>PS: mockPay(cmd)
  PS->>PR: findByIdemKey(idemKey)
  alt 幂等命中
    PR-->>PS: 已有支付记录
    alt 状态=SUCCESS
      PS-->>PC: 200 + 原成功结果
    else 状态=FAILED
      PS-->>PC: 200 + 原失败结果（不重复扣款）
    end
  else 首次
    PS->>PR: INSERT mall_payment(status=PROCESSING)
    PS->>DB: BEGIN; SELECT order FOR UPDATE
    alt success_order_guard 唯一键冲突（该单已成功支付）
      PS->>DB: ROLLBACK
      PS-->>PC: 409 PAYMENT_ALREADY_SUCCEEDED（幂等拦截）
    else 订单处于 PENDING_PAYMENT
      PS->>PR: UPDATE status=SUCCESS, paid_at=now
      PS->>OS: markPaid(orderId, amount)
      OS->>DB: 订单 PENDING_PAYMENT → PAID + 状态流水(actor=CALLBACK)
      PS->>DB: COMMIT
      PS-->>PC: 200 SUCCESS
    else 订单已被取消（竞态：任务先执行）
      PS->>DB: ROLLBACK
      PS-->>PC: 409 ORDER_CANCELLED（引导重新下单）
    end
  end

  Note over JOB,DB: 定时任务：超时取消
  JOB->>DB: SELECT 超 30 分钟仍 PENDING_PAYMENT 的订单 FOR UPDATE
  alt 拿锁成功
    JOB->>DB: 订单 → CANCELLED，释放库存（RELEASE 流水）
    JOB->>DB: 若存在 PROCESSING 支付 → 置 CANCELLED
  else 已被支付回调先持锁
    JOB->>DB: 跳过（不取消已支付订单）
  end
```

### 5.5 SQ-05 发货与库存扣减（乐观锁冲突）

> **用途与视角**：看履约侧"发货扣减 + 订单状态"同事务，以及版本冲突后的重试路径。

```mermaid
sequenceDiagram
  autonumber
  participant WH as 仓储专员
  participant FC as FulfillmentController
  participant FS as FulfillmentApplicationService
  participant IR as InventoryRepository
  participant SR as ShipmentRepository
  participant DB as MySQL

  WH->>FC: POST /api/v1/admin/shipments {orderNo, carrier, trackingNo}
  FC->>FS: ship(cmd)
  FS->>DB: 校验 warehouseIds 数据范围
  alt 非授权仓库
    FS-->>FC: 403 WAREHOUSE_FORBIDDEN
  else 授权
    FS->>DB: BEGIN
    FS->>SR: 校验订单状态 ∈ {PAID, PICKING}
    alt 状态不合法
      FS->>DB: ROLLBACK
      FS-->>FC: 409 INVALID_STATE
    else 合法
      FS->>IR: shipDeduct(skuQty, version)
      IR->>DB: UPDATE mall_inventory SET reserved=reserved-qty, version=version+1 WHERE id=? AND version=?
      alt 影响行数 = 0（版本冲突）
        IR-->>FS: OptimisticLockConflict
        FS->>DB: ROLLBACK
        FS-->>FC: 409 VERSION_CONFLICT（提示刷新后重试）
      else 成功
        FS->>DB: INSERT mall_inventory_log(SHIP_DEDUCT)
        FS->>SR: save(Shipment SHIPPED + ShipmentEvent SHIPPED)
        FS->>DB: 订单 → SHIPPED + 状态流水(actor=STAFF)
        FS->>DB: COMMIT
        FS->>DB: INSERT sys_audit_log(action=SHIPMENT_SHIP)
        FS-->>FC: 200
      end
    end
  end
```

### 5.6 SQ-06 售后：申请 → 审核 → 退货入库（M05）

```mermaid
sequenceDiagram
  autonumber
  participant U as 消费者
  participant AC as AfterSaleController
  participant AS as FulfillmentApplicationService
  participant AR as AfterSaleRepository
  participant IR as InventoryRepository
  participant DB as MySQL

  U->>AC: POST /api/v1/after-sales {orderNo, items, type, reason}
  AC->>AS: submit(cmd)
  AS->>DB: 校验订单归属（ownerId）与时间窗
  alt 非本人订单
    AS-->>AC: 404（隐藏存在性）
  else 超时间窗或数量超买
    AS-->>AC: 422 VALIDATION_FAILED
  else 合法
    AS->>AR: save(AfterSale SUBMITTED + Item + Attachment)
    AS->>DB: INSERT mall_after_sale_event(SUBMITTED)
    AS-->>AC: 201 + afterSaleNo
    AC-->>U: 显示服务单号
  end

  Note over AS,DB: 客服审核（B13）
  AS->>AR: approve(amount, reviewerId)
  AS->>DB: AfterSale → APPROVED + 事件
  alt 审核驳回
    AS->>DB: AfterSale → REJECTED + result_text
  end

  Note over AS,DB: 仓库登记入库（需审核通过，门禁）
  AS->>DB: 校验 status = APPROVED
  alt 未审核通过
    AS-->>AC: 409 AFTER_SALE_NOT_APPROVED（不可入库）
  else 通过
    AS->>DB: BEGIN
    AS->>IR: adjust(+qty, reason=RETURN_IN, version)
    alt 版本冲突
      AS->>DB: ROLLBACK → 409 VERSION_CONFLICT
    else 成功
      AS->>DB: INSERT mall_inventory_log(RETURN_IN)
      AS->>DB: AfterSale → RECEIVED → COMPLETED + 事件
      AS->>DB: COMMIT
    end
  end
```

### 5.7 SQ-07 RAG 问答（SSE 流式 · 引用 · 拒答 · 降级）

> **用途与视角**：看智能链路的完整事件流与三条异常分支（无证据拒答、模型超时降级、客户端断开取消）。

```mermaid
sequenceDiagram
  autonumber
  participant U as 用户
  participant AC as AssistantController
  participant AS as AssistantApplicationService
  participant RD as Redis
  participant ES as Elasticsearch
  participant LLM as 外部 Chat API
  participant DB as MySQL

  U->>AC: POST /api/v1/assistant/chat/stream {sessionId, question}
  AC->>AS: answer(cmd, SseEmitter)
  AS->>DB: 解析会话与 owner（游客用 guest_key_hash）
  AS->>DB: INSERT ai_chat_message(USER, sequence_no)
  AS-->>U: event: accepted {traceId}
  AS-->>U: event: status {RETRIEVING}
  AS->>ES: BM25 + kNN 并行召回（RRF 融合）
  alt 检索为空或低于阈值
    AS->>DB: INSERT ai_chat_message(ASSISTANT, status=COMPLETED, 拒答文案)
    AS->>DB: ai_trace(status=DEGRADED/COMPLETED)
    AS-->>U: event: token（拒答说明）+ event: done
  else 有证据
    AS->>DB: 写 ai_retrieval_hit（BM25/KNN/RRF 排名）
    AS->>LLM: 流式生成（证据注入 + 提示注入防护）
    alt 模型超时或不可用
      AS->>RD: 读取缓存 FAQ 答案
      AS-->>U: event: token（降级答案）+ event: done {degraded:true}
      AS->>DB: ai_trace(status=DEGRADED)
    else 正常流式
      loop 每个 token
        AS-->>U: event: token {seq}
      end
      AS->>DB: INSERT ai_message_citation（来源/版本/页码/quote 快照）
      AS-->>U: event: citations
      AS-->>U: event: done {seq, traceId}
    end
  end
  Note over U,DB: 断开与取消：客户端断开 5s 内取消上游；Redis 保留最近 200 条事件支持 Last-Event-ID 重放，重连不重复拼接
```

### 5.8 SQ-08 AI 导购多轮（槽位 → 追问 → 候选 → 推荐）

> **用途与视角**：看对话式导购的状态机如何与检索、证据耦合，以及**轮次上限**与无候选两条兜底路径。

```mermaid
sequenceDiagram
  autonumber
  participant U as 用户
  participant GC as GuideController
  participant GS as AssistantApplicationService
  participant DD as AssistantDomainService
  participant ES as Elasticsearch
  participant LLM as 外部 Chat API
  participant RD as Redis

  U->>GC: POST /api/v1/guide/chat "想买通勤降噪耳机，预算一千以内"
  GC->>GS: guideChat(text)
  GS->>LLM: 槽位提取（结构化输出）
  LLM-->>GS: {category:耳机, budgetMax:1000, scenario:通勤}
  GS->>RD: 更新 guide:session:{userId} {slots, round=1}
  GS->>ES: 向量召回 + 结构化过滤
  ES-->>GS: 候选 37 件
  GS->>DD: decideNextStep(slots, 37, round=1)
  alt 信息不足且 round ≤ 5
    DD-->>GS: 需要追问 1-2 个高区分度槽位
    GS-->>U: 追问 + 快捷选项（预算/场景/偏好）
    U->>GC: 回答（点击快捷选项）
    GS->>RD: slots 合并，round+1
  else 候选 ≤ 阈值
    GS->>LLM: 生成 Top-3 对比与推荐理由（带证据）
    LLM-->>GS: 推荐文案
    GS->>ES: 复核商品字段（价格/库存回 MySQL 校验）
    GS-->>U: Top-3 卡片 + 对比表 + 引用
  else 无候选
    GS-->>U: 明确无结果 + 放宽建议（放预算/换品类/看全部）
  end
  Note over GS,RD: 达到 round=5 仍未收敛 → 必须输出候选或明确无结果（不得继续追问）
  Note over GS,RD: Redis 丢失时：槽位改由 ai_chat_message.metadata_json 恢复，会话可继续
```

### 5.9 SQ-09 MCP 只读工具调用（超时与熔断降级）

```mermaid
sequenceDiagram
  autonumber
  participant AS as AssistantApplicationService
  participant MP as McpToolPort (rag→mcp)
  participant MS as mall-ops-mcp 服务
  participant DB as MySQL
  participant DB2 as 工具调用审计

  AS->>MP: invoke("getOrderStatus", {orderNo}, timeout=3000)
  MP->>DB: 校验工具 ACTIVE + 角色授权（ai_mcp_tool_version + ai_mcp_tool_role）
  alt 工具未激活或未授权
    MP->>DB2: INSERT ai_mcp_call(status=DENIED)
    MP-->>AS: 403 TOOL_NOT_ALLOWED
  else 允许
    MP->>MS: HTTP 调用（服务认证）
    alt 超时（>3000ms）
      MP->>DB2: INSERT ai_mcp_call(status=TIMEOUT)
      MP-->>AS: 降级结果（可用静态知识回答，不编造实时事实）
    else 熔断打开
      MP->>DB2: INSERT ai_mcp_call(status=CIRCUIT_OPEN)
      MP-->>AS: 快速失败并降级
    else 返回但 Schema 不符
      MP->>DB2: INSERT ai_mcp_call(status=INVALID_RESULT)
      MP-->>AS: 降级
    else 正常
      MP->>DB2: INSERT ai_mcp_call(status=SUCCESS, latency_ms)
      MP-->>AS: {data, source, timestamp}
      AS-->>AS: 回答附"数据查询时间"
    end
  end
```

### 5.10 SQ-10 客服接管（原子接管 + AI 暂停）

```mermaid
sequenceDiagram
  autonumber
  participant CS as 客服
  participant TC as SupportController
  participant TS as SupportApplicationService
  participant DB as MySQL
  participant RD as Redis

  CS->>TC: POST /api/v1/admin/tickets/{no}/takeover
  TC->>TS: takeOver(ticketNo, agentId)
  TS->>DB: BEGIN; 查活动工单（active_session_guard）
  alt 已存在活动工单（他人接管中）
    TS->>DB: ROLLBACK
    TS-->>TC: 409 TICKET_ALREADY_ACTIVE
  else 无活动工单
    TS->>DB: UPDATE cs_ticket → ASSIGNED/IN_PROGRESS, assignee_id, takeover_started_at
    TS->>DB: INSERT cs_ticket_event(TAKEN_OVER)
    TS->>DB: UPDATE ai_chat_session SET ai_paused = 1
    TS->>DB: COMMIT
    TS->>RD: 清空该会话导购槽位缓存
    TS-->>TC: 200
    TC-->>CS: 接管台显示 AI 已暂停
  end
  Note over CS,DB: 结束接管：Ticket → RESOLVED → CLOSED，ai_paused=0；全过程事件只追加可追溯
```

---

## 第 6 章 状态图：核心实体的状态流转、触发事件与约束

> 所有状态值均取自 `rag_smart_mall_schema.sql` 的 CHECK 约束（实测枚举），未列状态即非法。

### 6.1 ST-01 订单 `mall_order.status`

> **用途与视角**：看订单生命周期与"谁能推动状态"。`actor_type` 决定审计与权限，超时任务与支付回调是最容易产生竞态的两条边。

```mermaid
stateDiagram-v2
  [*] --> PENDING_PAYMENT : 建单成功（actor=USER）
  PENDING_PAYMENT --> PAID : 支付成功回调（actor=CALLBACK）
  PENDING_PAYMENT --> CANCELLED : 用户取消 / 30 分钟超时（actor=USER/SYSTEM）
  PAID --> PICKING : 仓库领取拣货（actor=STAFF）
  PICKING --> SHIPPED : 发货成功（actor=STAFF，扣减库存）
  PAID --> SHIPPED : 直接发货（允许跳过拣货）
  SHIPPED --> COMPLETED : 用户确认收货 / 系统自动确认（actor=USER/SYSTEM）
  COMPLETED --> AFTER_SALE : 发起售后（actor=USER）
  PAID --> AFTER_SALE : 售后先于履约
  SHIPPED --> AFTER_SALE : 售后先于确认
  AFTER_SALE --> COMPLETED : 售后关闭

  note right of PENDING_PAYMENT
    约束：30 分钟未支付自动取消并释放预占；
    取消与支付回调并发时以行锁先到者为准
  end note
  note right of SHIPPED
    约束：发货事务内完成扣减 + 物流事件 + 状态流水
  end note
  CANCELLED --> [*]
  COMPLETED --> [*]
```

### 6.2 ST-02 支付 `mall_payment.status`

> **用途与视角**：看支付尝试的独立生命周期与"一单一次成功"的强约束。

```mermaid
stateDiagram-v2
  [*] --> INIT : 创建支付意图
  INIT --> PROCESSING : 调用模拟支付通道
  PROCESSING --> SUCCESS : 通道返回成功（paid_at 必填）
  PROCESSING --> FAILED : 通道返回失败
  PROCESSING --> CANCELLED : 订单被取消 / 用户主动放弃
  FAILED --> INIT : 用户重试（新幂等键或同键原结果）
  SUCCESS --> [*]

  note right of SUCCESS
    约束：success_order_guard 生成列 + 唯一键
    → 同一订单只能存在一条 SUCCESS 记录
  end note
  note right of FAILED
    约束：同幂等键重放返回原失败结果，不重复扣款
  end note
```

### 6.3 ST-03 售后 `mall_after_sale.status`

```mermaid
stateDiagram-v2
  [*] --> SUBMITTED : 用户提交（ownerId 校验 + 时间窗校验）
  SUBMITTED --> REVIEWING : 客服接单审核
  REVIEWING --> APPROVED : 审核通过（记录 approved_amount）
  REVIEWING --> REJECTED : 审核驳回（result_text 必填）
  APPROVED --> RETURNING : 用户寄回（录入退回运单）
  RETURNING --> RECEIVED : 仓库验收入库（库存 +qty 且写流水）
  RECEIVED --> REFUND_PLACEHOLDER : 进入退款占位（本期模拟）
  REFUND_PLACEHOLDER --> COMPLETED : 流程结束
  APPROVED --> COMPLETED : 仅退款类型直接完成
  REJECTED --> CLOSED : 用户接受或申诉超时
  COMPLETED --> [*]

  note right of RECEIVED
    门禁：只有 APPROVED 状态允许入库登记
    （未通过审核返回 409 AFTER_SALE_NOT_APPROVED）
  end note
```

### 6.4 ST-04 商品 `mall_product.status`

```mermaid
stateDiagram-v2
  [*] --> DRAFT : 新建商品
  DRAFT --> PENDING_REVIEW : 提交审核（门禁：SKU/媒体/价格）
  PENDING_REVIEW --> ON_SALE : 审核通过并发布（写 Outbox + 审计）
  PENDING_REVIEW --> DRAFT : 审核驳回
  ON_SALE --> OFF_SALE : 下架（写 Outbox PRODUCT_DELETE + 审计）
  OFF_SALE --> ON_SALE : 重新上架（门禁复检）
  note right of ON_SALE
    约束：发布与下架必须同步 search_version+1 并写 Outbox，
    ES 侧按 external_gte 拒绝旧版本事件
  end note
```

### 6.5 ST-05 知识版本 `ai_knowledge_version.status`

> **用途与视角**：看知识"可信"的生命周期：只有 VERIFY 通过的 ACTIVE 版本才允许进入检索读别名。

```mermaid
stateDiagram-v2
  [*] --> UPLOADED : 文件受理（2 秒内返回 jobId）
  UPLOADED --> PARSING : 解析开始（Tika/PDFBox）
  PARSING --> INDEXING : 切分完成 → 向量化开始
  PARSING --> FAILED : 解析失败（记录 error_code/message，可重试）
  INDEXING --> NEEDS_REVIEW : 写入 ES 并完成 VERIFY
  INDEXING --> FAILED : 向量化或写入失败（可重试）
  NEEDS_REVIEW --> ACTIVE : 审核通过并切换 alias（active_source_guard 唯一）
  ACTIVE --> DISABLED : 停用（写 Outbox KNOWLEDGE_DISABLED）
  ACTIVE --> DISABLED : 被新版本替换（旧版本自动 DISABLED）
  FAILED --> PARSING : 手动重试

  note right of ACTIVE
    约束：每个 source 同时只能有一个 ACTIVE 版本；
    校验 chunk 数量/hash/页码全部通过才允许切换 alias
  end note
```

### 6.6 ST-06 会话消息 `ai_chat_message.status`

```mermaid
stateDiagram-v2
  [*] --> PENDING : 收到请求，分配 sequence_no
  PENDING --> STREAMING : SSE 开始推送 token
  STREAMING --> COMPLETED : 收到 done（引用与 trace 已落库）
  STREAMING --> CANCELLED : 用户停止生成 / 断开超 5 秒
  STREAMING --> FAILED : 模型异常且无降级结果
  PENDING --> FAILED : 校验或权限失败
  note right of COMPLETED
    约束：终态（COMPLETED/FAILED/CANCELLED）只允许出现一次；
    (session_id, sequence_no) 唯一，重连不重复拼接
  end note
```

### 6.7 ST-07 客服工单 `cs_ticket.status`

```mermaid
stateDiagram-v2
  [*] --> OPEN : 用户点踩 / 低置信度 / 主动请求人工
  OPEN --> ASSIGNED : 客服原子接管（ai_paused=1）
  ASSIGNED --> IN_PROGRESS : 客服回复
  IN_PROGRESS --> RESOLVED : 问题解决（ai_paused=0）
  RESOLVED --> CLOSED : 关闭工单
  OPEN --> CLOSED : 用户放弃 / 重复工单合并
  note right of ASSIGNED
    约束：active_session_guard 保证同一会话
    同时只有一个活动工单（OPEN/ASSIGNED/IN_PROGRESS）
  end note
```

### 6.8 ST-08 索引作业 `ops_index_job.stage / status`

```mermaid
stateDiagram-v2
  [*] --> PENDING : 作业受理（写 idempotency_key）
  PENDING --> PARSE : 知识类作业开始解析
  PENDING --> EMBED : 商品类作业跳过解析（文本已在库）
  PARSE --> SPLIT
  SPLIT --> EMBED
  EMBED --> WRITE_ES
  WRITE_ES --> VERIFY : 校验数量/hash/页码
  VERIFY --> SWITCH_ALIAS : 校验通过
  VERIFY --> RETRY_WAIT : 校验失败（等待重试）
  RETRY_WAIT --> PARSE : 重试（retry_count+1）
  SWITCH_ALIAS --> DONE
  RETRY_WAIT --> FAILED : 超过 max_retry
  PENDING --> CANCELLED : 人工取消
  DONE --> [*]
  note right of VERIFY
    门禁：VERIFY 不通过时知识版本不得置为 ACTIVE
  end note
```

---

## 第 7 章 活动 / 流程图：分支、校验点与事务边界

### 7.1 FL-01 结算与建单校验流（事务边界高亮）

> **用途与视角**：看一次下单要过几道校验、哪些在事务内。虚线框为事务边界。

```mermaid
flowchart TD
  S([进入结算页]) --> V1{地址有效?}
  V1 -->|否| E1[提示新增/选择地址] --> S
  V1 -->|是| V2{SKU 可售且库存足?}
  V2 -->|否| E2[逐行提示：下架/缺货/涨价] --> S
  V2 -->|是| P[服务端重算金额<br/>生成 previewToken TTL 10min]
  P --> SUB([提交订单])
  SUB --> ID{幂等键是否已存在?}
  ID -->|是| R1[返回原订单 200]
  ID -->|否| TK{previewToken 有效?}
  TK -->|否| E3[409 PREVIEW_EXPIRED<br/>保留输入并要求重预览] --> S
  TK -->|是| TX

  subgraph TX[事务边界 · 单事务]
    direction TB
    L[按 SKU 固定序加锁] --> C1{可用库存 ≥ 需求?}
    C1 -->|否| RB[ROLLBACK<br/>409 OUT_OF_STOCK] --> S
    C1 -->|是| RS[写预占 + 库存流水 RESERVE]
    RS --> OR[写订单 + 明细 + 地址快照]
    OR --> LG[写状态流水 PENDING_PAYMENT]
    LG --> OB[写 Outbox（如需同步）]
  end

  OB --> CM[COMMIT]
  CM --> OK([201 返回订单号与应付金额])

  classDef err fill:#FCEBEB,stroke:#A32D2D,color:#501313
  classDef tx fill:#F1EFE8,stroke:#5F5E5A,color:#2C2C2A
  class E1,E2,E3,RB err
  class TX tx
```

### 7.2 FL-02 知识入库流水线

```mermaid
flowchart LR
  UP([上传文件]) --> CHK{MIME/大小/hash 白名单}
  CHK -->|不合法| RJ[422 + 具体原因]
  CHK -->|合法| MINIO[(MinIO 私有桶)]
  MINIO --> REC[受理并返回 jobId<br/>≤2 秒]
  REC --> PARSE[解析 Tika/PDFBox<br/>保留页码与标题]
  PARSE -->|失败| F1[FAILED + 错误原因] --> RT{重试 < 3?}
  RT -->|是| PARSE
  RT -->|否| DL[进入死信 + 告警 INDEXER]
  PARSE --> SPLIT[清洗 + 800 token 分块 + 120 overlap<br/>稳定 hash]
  SPLIT --> EMBED[批量向量化]
  EMBED -->|维度不符/超时| F2[失败并记录] --> RT
  EMBED --> WES[写 ES knowledge_chunk_v*]
  WES --> VER[VERIFY：数量/hash/页码]
  VER -->|不通过| RT
  VER -->|通过| REV[NEEDS_REVIEW 待审核]
  REV --> PUB{审核通过?}
  PUB -->|否| DIS[保持 DRAFT 并通知]
  PUB -->|是| SW[SWITCH_ALIAS 到新版本]
  SW --> OLD[旧版本自动 DISABLED]
  OLD --> DONE([DONE：可被 RAG 检索])
```

### 7.3 FL-03 权限与数据范围判定（401 / 403 / 404）

```mermaid
flowchart TD
  R([请求进入]) --> T{携带有效 access token?}
  T -->|否| RF{可用 refresh token?}
  RF -->|是| NT[静默刷新后重放请求]
  RF -->|否| U401[401 未登录]
  T -->|是| P{@PreAuthorize 角色/权限满足?}
  P -->|否| U403[403 无权限]
  P -->|是| SC{资源属于本人?<br/>ownerId 校验}
  SC -->|否| U404[404 隐藏存在性]
  SC -->|是| WH{涉及仓库数据?}
  WH -->|是且未授权| U403
  WH -->|是且已授权| OK[执行用例]
  WH -->|否| OK
  OK --> AUD{高风险操作?}
  AUD -->|是| LOG[写 sys_audit_log<br/>before/after + traceId] --> DONE([返回结果])
  AUD -->|否| DONE

  classDef deny fill:#FCEBEB,stroke:#A32D2D,color:#501313
  class U401,U403,U404 deny
```

### 7.4 FL-04 AI 导购决策流

```mermaid
flowchart TD
  Q([用户自然语言输入]) --> EX[槽位提取<br/>category/budget/scenario/specs/exclude]
  EX -->|解析失败| FB[降级为普通搜索并提示] --> END1([返回搜索结果])
  EX --> CN[ES 向量召回 + 结构化过滤]
  CN --> N{候选数量}
  N -->|0| NC[明确无结果 + 放宽建议] --> END2([结束本轮])
  N -->|> 阈值 且 round ≤ 5| ASK[生成 1-2 个高区分度追问]
  ASK --> ANS([用户回答]) --> EX
  N -->|≤ 阈值| REC[生成 Top-3 + 对比 + 推荐理由]
  REC --> CHK{理由可溯源?}
  CHK -->|来自商品字段| OK1[标注字段来源]
  CHK -->|来自知识引用| OK2[附 citation 快照]
  CHK -->|无法溯源| RM[移除该条理由，不生成虚假卖点]
  OK1 --> OUT([输出候选 + 加购/详情入口])
  OK2 --> OUT
  RM --> OUT
  ASK -. round=5 仍未收敛 .-> OUT
```

---

## 第 8 章 部署图：服务、中间件与数据存储拓扑

> **用途与视角**：从"部署到一台机器上需要哪些进程"的视角看运行底座。当前为单机 Docker Compose 拓扑，符合毕设资源条件。

```mermaid
flowchart TB
  subgraph CLIENT[客户端]
    BR[浏览器<br/>Vue 3 SPA]
  end

  subgraph HOST[Docker Compose 单机环境]
    subgraph WEB[接入层]
      NG[Nginx<br/>静态资源 + /api 反向代理]
    end
    subgraph APP[应用层]
      SM[smart-mall-app<br/>Spring Boot 3.4.5 · Java 21<br/>:8080]
      MC[mall-ops-mcp<br/>MCP Server<br/>:8081]
    end
    subgraph DATA[数据与中间件层]
      MS[(MySQL 8.0.36<br/>交易事实源 · Flyway 迁移)]
      RS[(Redis 7.2<br/>限流·会话·预览·SSE重放)]
      ES[(Elasticsearch 8.15.3<br/>product_read / knowledge_active)]
      MO[(MinIO<br/>商品媒体·知识原件·附件)]
    end
  end

  subgraph EXT[外部依赖]
    CHAT[外部 Chat API]
    EMB[外部 Embedding API]
    LOGI[物流 Mock 接口]
  end

  BR --> NG --> SM
  SM --> MS
  SM --> RS
  SM --> ES
  SM --> MO
  SM --> CHAT
  SM --> EMB
  SM -->|服务认证| MC
  MC --> MS
  MC --> LOGI
  SM -.定时任务 same process.-> MS

  classDef ext fill:#FAEEDA,stroke:#854F0B,color:#412402
  class CHAT,EMB,LOGI ext
```

---

## 第 9 章 数据流图 / 系统集成图

### 9.1 DF-01 同步数据流与异步消息路径

> **用途与视角**：看"一条商品/知识变更"如何在 MySQL → Outbox → ES → RAG 之间流动，以及哪一步是同步、哪一步是异步。

```mermaid
flowchart LR
  subgraph 写入侧[写入 · 强一致]
    OP[运营操作] --> SM[smart-mall-app]
    SM --> TX[(MySQL 事务<br/>业务表 + ops_outbox_event)]
  end
  subgraph 投递侧[投递 · 至少一次]
    TX --> W1[OutboxWorker]
    W1 -->|幂等 upsert<br/>external_gte| ES[(Elasticsearch)]
    W1 --> JOB[(ops_index_job)]
  end
  subgraph 消费侧[消费 · 最终一致]
    ES --> SRCH[商品搜索 API]
    ES --> RAG[RAG 检索 BM25+kNN+RRF]
    RAG --> CITE[ai_message_citation 引用快照]
  end
  subgraph 缓存侧[缓存 · Cache-Aside]
    RS[(Redis)]
    SRCH --> RS
    RAG --> RS
    SM --> RS
  end
  subgraph 文件侧[文件]
    MIN[(MinIO)]
    MIN -->|解析| W2[知识流水线]
    W2 --> JOB
    W2 --> ES
  end

  classDef async fill:#E1F5EE,stroke:#0F6E56,color:#04342C
  class W1,JOB,W2 async
```

### 9.2 DF-02 定时任务与告警路径

> **用途与视角**：看后台"无人值守"的部分：四个定时任务与告警事件的关系。

```mermaid
flowchart TB
  SCH[Spring Scheduler] --> T1[超时订单取消<br/>PENDING_PAYMENT > 30min]
  SCH --> T2[Refresh Token 过期清理]
  SCH --> T3[库存对账与可用量校正]
  SCH --> T4[审计与日志归档]
  SCH --> T5[全量索引重建<br/>ops_maintenance_job.type=FULL_REINDEX]

  T1 --> O[(mall_order / mall_inventory_log)]
  T2 --> SES[(sys_auth_session)]
  T3 --> INV[(mall_inventory / mall_inventory_log)]
  T4 --> AUD[(sys_audit_log)]
  T5 --> ES[(Elasticsearch)]

  T1 --> AL[ops_alert_event]
  T3 --> AL
  T5 --> AL
  AL -->|component ∈ MYSQL/REDIS/ES/MINIO/MODEL_API/MCP/INDEXER| PANEL[后台健康页 B24]
  PANEL --> ACK[人工确认 ACKNOWLEDGED → CLOSED]
```

---

## 第 10 章 索引表（便于对照查阅）

| # | 图名 | 类型 | 对应业务场景 | 涉及数据表 |
|---|---|---|---|---|
| 1.1 | 游客与消费者用例 | 用例图 | C 端功能范围与登录态边界 | 全部 `mall_*`、`ai_chat_*` |
| 1.2 | 后台四类角色用例 | 用例图 | 后台权限与菜单裁剪 | `sys_*`、`mall_*`、`ai_*`、`cs_*`、`ops_*` |
| 1.3 | 权限边界判定 | 活动图 | 401/403/404 判定与审计 | `sys_user`、`sys_role`、`sys_permission`、`sys_audit_log` |
| 2.1 | ER-01 身份与账户 | ER 图 | 注册登录、地址、RBAC | `sys_user`、`sys_auth_session`、`sys_user_address`、`sys_role*`、`sys_permission` |
| 2.2 | ER-02 商品目录 | ER 图 | 商品与 SKU 维护、发布 | `mall_product`、`mall_sku`、`mall_product_media`、`mall_category/brand/attribute*`、`mall_product_review` |
| 2.3 | ER-03 交易 | ER 图 | 加购、结算、建单、支付 | `mall_cart*`、`mall_order*`、`mall_payment` |
| 2.4 | ER-04 履约售后 | ER 图 | 库存、发货、异常、售后 | `mall_inventory*`、`mall_shipment*`、`mall_order_exception`、`mall_after_sale*` |
| 2.5 | ER-05 知识与 RAG | ER 图 | 知识入库、问答、引用、实验 | `ai_knowledge_*`、`ai_faq*`、`ai_chat_*`、`ai_trace`、`ai_retrieval_hit` |
| 2.6 | ER-06 客服评测运维 | ER 图 | 接管、质量、黄金集、MCP、异步任务 | `cs_ticket*`、`ai_quality_issue`、`ai_eval_*`、`ai_mcp_*`、`ops_*` |
| 3.1 | 模块分层总览 | 类图 | 代码组织与依赖规则 | 无（对应 Java 包结构） |
| 3.2 | CP-01 身份+目录聚合 | 类图 | 聚合边界与仓储端口 | `sys_user*`、`mall_product`、`mall_sku` |
| 3.3 | CP-02 交易聚合 | 类图 | 购物车/订单/支付一致性与端口 | `mall_cart*`、`mall_order*`、`mall_payment`、`mall_inventory` |
| 3.4 | CP-03 履约售后聚合 | 类图 | 库存与履约的不变量 | `mall_inventory*`、`mall_shipment*`、`mall_after_sale*` |
| 3.5 | CP-04 知识+RAG+MCP | 类图 | 知识可信与对话一致 | `ai_knowledge_*`、`ai_chat_*`、`ai_mcp_*` |
| 3.6 | CP-05 支撑域 | 类图 | 工单/评测/配置/文件 | `cs_ticket*`、`ai_eval_*`、`sys_config`、`sys_file_object` |
| 4.1 | 四层职责与依赖 | 架构图 | 分层约定与端口实现 | 无 |
| 4.2 | 模块依赖图 | 架构图 | 模块间允许的依赖方向 | 无 |
| 4.3 | 写请求调用链 | 时序图 | Controller→App→Domain→Repo | 以订单为例 |
| 5.1 | SQ-01 注册登录轮换 | 时序图 | 认证、限流、锁定、令牌重放 | `sys_user`、`sys_auth_session` |
| 5.2 | SQ-02 商品发布到 ES | 时序图 | 发布门禁、Outbox 重试死信 | `mall_product`、`ops_outbox_event`、`ops_index_job` |
| 5.3 | SQ-03 结算建单 | 时序图 | 预览 token、幂等、库存回滚 | `mall_cart*`、`mall_order*`、`mall_inventory*` |
| 5.4 | SQ-04 模拟支付 | 时序图 | 支付幂等、重复回调、超时竞态 | `mall_payment`、`mall_order`、`mall_order_status_log` |
| 5.5 | SQ-05 发货扣减 | 时序图 | 乐观锁冲突与重试 | `mall_inventory*`、`mall_shipment*`、`mall_order` |
| 5.6 | SQ-06 售后入库 | 时序图 | 售后状态门禁与库存回补 | `mall_after_sale*`、`mall_inventory*` |
| 5.7 | SQ-07 RAG 问答 SSE | 时序图 | 流式、引用、拒答、降级 | `ai_chat_*`、`ai_message_citation`、`ai_trace`、`ai_retrieval_hit` |
| 5.8 | SQ-08 AI 导购多轮 | 时序图 | 槽位、追问上限、候选判定 | `ai_chat_*`、`ai_trace`（+ Redis 槽位） |
| 5.9 | SQ-09 MCP 工具调用 | 时序图 | 只读白名单、超时熔断降级 | `ai_mcp_tool*`、`ai_mcp_call` |
| 5.10 | SQ-10 客服接管 | 时序图 | 原子接管、AI 暂停 | `cs_ticket*`、`ai_chat_session` |
| 6.1 | ST-01 订单状态机 | 状态图 | 订单全生命周期与竞态 | `mall_order`、`mall_order_status_log` |
| 6.2 | ST-02 支付状态机 | 状态图 | 支付尝试与唯一成功 | `mall_payment` |
| 6.3 | ST-03 售后状态机 | 状态图 | 售后审核与入库门禁 | `mall_after_sale*` |
| 6.4 | ST-04 商品状态机 | 状态图 | 发布/下架与索引同步 | `mall_product`、`ops_outbox_event` |
| 6.5 | ST-05 知识版本状态机 | 状态图 | 解析失败重试与单 ACTIVE | `ai_knowledge_version/chunk`、`ops_index_job` |
| 6.6 | ST-06 会话消息状态机 | 状态图 | 流式终态唯一与取消 | `ai_chat_message` |
| 6.7 | ST-07 工单状态机 | 状态图 | 单活动工单约束 | `cs_ticket`、`cs_ticket_event` |
| 6.8 | ST-08 索引作业状态机 | 状态图 | 阶段推进与重试上限 | `ops_index_job` |
| 7.1 | FL-01 结算建单流程 | 活动图 | 校验点与事务边界 | `mall_cart*`、`mall_order*`、`mall_inventory*` |
| 7.2 | FL-02 知识入库流水线 | 活动图 | 解析失败重试与 VERIFY 门禁 | `ai_knowledge_*`、`ops_index_job`、`sys_file_object` |
| 7.3 | FL-03 权限判定流程 | 活动图 | 401/403/404 与审计 | `sys_*`、`sys_audit_log` |
| 7.4 | FL-04 导购决策流程 | 活动图 | 追问与推荐分支 | `ai_chat_*`、ES `product_read` |
| 8.1 | 部署拓扑 | 部署图 | 单机 Compose 运行底座 | 全部中间件 |
| 9.1 | 同步/异步数据流 | 数据流图 | MySQL→Outbox→ES→RAG | `ops_outbox_event`、`ops_index_job`、`ai_knowledge_chunk` |
| 9.2 | 定时任务与告警 | 集成图 | 四个定时任务与告警面板 | `ops_maintenance_job`、`ops_alert_event`、`sys_audit_log` |

---

## 第 11 章 最新业务逻辑与权限决策图

本图集原有章节侧重架构、ER、时序和状态图。针对“什么情况下谁能干什么”的开发与验收视角，新增独立基线文档：

➡️ [业务逻辑与权限决策图集-最新基线.md](业务逻辑与权限决策图集-最新基线.md)

该文档补充了统一请求判定链、角色功能边界、商品发布条件、购物车到支付、售后、知识/RAG、客服接管、依赖降级、错误码和测试追踪。后续如果角色、状态、权限或 P0/P1/P2 范围发生变化，应同时更新本图集和该业务逻辑图集。

## 附：使用与维护约定

1. **渲染方式**：所有 ` ```mermaid ` 块可直接渲染；`flowchart` 图建议单屏查看，超宽时用编辑器的缩放或导出 SVG。
2. **粒度控制**：ER 与类图按子域拆分；时序图按单个业务动作拆分（不把"下单 + 支付 + 发货"画成一张）。
3. **一致性维护**：**数据库枚举与字段变更必须同步修改本图集**（第 2、6 章受影响最大）；模块或包改名需同步第 0.1、3.1、4.2 节。
4. **与代码的偏差**：类名按架构约定给出（代码尚未实现），首次实现时若调整命名，请回写本文档；表名、字段名、枚举值**不得偏离 schema**。
5. **待冻结项**：API 前缀 `/api` 与 `/api/v1` 的口径冲突（架构设计 §7.1 vs 后端计划 §5），本图集统一使用 `/api/v1`，需在 Day 00 冻结。
