# 基于 Spring AI 与 Elasticsearch 的 RAG 智能购物商城数据库设计说明书（历史稿，v1.1 迁移说明）

> 文档版本：V1.0  
> 设计日期：2026-08-05  
> 数据库基线：MySQL 8.0.36  
> 上游依据：《技术方案与可行性分析》《产品完整开发需求说明书》《软件需求规格说明书》  
> 配套 DDL：[`rag_smart_mall_schema.sql`](../08-数据库脚本/rag_smart_mall_schema.sql)

> **当前基线提醒**：本文件是 2026-08-05 的历史数据库说明。实现时必须优先遵循 `/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/backend-owner-database-design.md`、`data-model.md` 和各 `contracts/`。交接包明确使用外部 Chat/Embedding API，不使用 Ollama；其 PaymentIntent/Attempt/Callback 支付模型、P1 `mall_user_behavior` 和模型维度锁定规则覆盖本文旧表述。本文保留用于字段追溯，不作为最终迁移顺序或生成代码输入。

## 0. v1.1 迁移差异（实现前必须关闭）

| 项目 | 本历史稿 | v1.1 实施基线 | 动作 |
|---|---|---|---|
| 模型接入 | Ollama、本地模型名和固定端点 | 外部 Chat API + 外部 Embedding API，供应商/模型/维度配置化 | 通过新增迁移和环境变量改为 `EXTERNAL_API`，禁止把密钥写入 SQL |
| Embedding 维度 | 固定 1024 | OQ-02 未关闭前仅保留候选值，建索引前锁定 | 运行时校验模型档案、ES mapping、批量向量三者一致；变更新建索引 |
| 支付 | `mall_payment` 单表 | `mall_payment_intent` + `mall_payment_attempt` + `mall_payment_callback` | Flyway expand/contract 迁移并回填历史记录，旧表只读过渡 |
| 推荐行为 | 未落地 | P1 `mall_user_behavior`，含 consent/source/retention | P1 迁移新增，未同意不采集，Redis 不作为事实源 |
| 订单备注 | 旧表缺失 | UI/前端契约包含 `remark`（最多 100 字） | P0 迁移增加 nullable `remark`，服务端校验并禁止敏感信息 |

## 1. 设计结论与范围

本系统采用“一个 MySQL 事务事实库 + 两个 Elasticsearch 检索读模型 + Redis 临时状态与缓存 + MinIO 私有对象存储”的数据架构。MySQL 保存身份权限、商品、库存、购物车、订单、支付、履约、知识元数据、会话、评测、MCP 审计和平台治理数据；Elasticsearch 保存可重建的商品搜索文档与知识分片全文/向量；Redis 不保存不可恢复的交易事实；MinIO 不承担业务关系，只保存二进制原件。

数据库设计覆盖 SRS 的 AUTH、CAT、SEARCH、CART、ORDER、FULFILL、KB、RAG、MCP、CS、ADMIN 全部业务域。真实支付清结算、真实退款、复杂促销计价、多租户、多仓调拨和推荐训练不属于当前毕设范围。`mall_product_review` 与 `mall_review_media` 仅作为 P2 可选扩展，默认 DDL 可建表但应用端不开放入口。

### 1.1 核心技术决策

| 决策编号 | 决策 | 说明 |
|---|---|---|
| DB-D-001 | MySQL 是交易与治理事实源 | 价格、库存、订单、支付和履约状态不得由 ES、缓存或模型反写。 |
| DB-D-002 | 使用模块化单体共享库、按前缀划分所有权 | `sys_`、`mall_`、`ai_`、`cs_`、`ops_` 分别表示平台、商城、智能、客服和运维域；模块不得绕过服务接口直接修改其他域数据。 |
| DB-D-003 | 主键统一为 `BIGINT UNSIGNED` | 应用层生成 Snowflake/号段 ID；订单号、支付号、工单号等另设业务唯一键。 |
| DB-D-004 | 状态使用 `VARCHAR(32)` | 由 `CHECK` 约束保证取值，由 `sys_dict_type/sys_dict_item` 提供展示名、排序和启停；不使用难迁移的 MySQL `ENUM`。 |
| DB-D-005 | 个人敏感信息应用层加密 | 地址、手机号、收件人等使用 AES-256-GCM 或等价算法保存为 `VARBINARY`；需精确匹配/唯一校验时同时保存标准化值的 HMAC-SHA-256 `BINARY(32)`。 |
| DB-D-006 | 金额与时间统一 | 金额为 `DECIMAL(12,2)`；数据库会话时区使用 UTC；时间为 `DATETIME(3)`，API 再转换为带 `+08:00` 的 ISO 8601。 |
| DB-D-007 | 向量只进入 Elasticsearch | MySQL 的 `ai_knowledge_chunk` 只保存分片身份、来源、哈希、页码和 ES 文档 ID，不保存 1024 维向量。 |
| DB-D-008 | 当前规模不分区、不分表 | 毕设目标 1-10 万商品、5-30 万分片、20 并发，联合索引即可；订单分区会与外键和唯一键设计冲突。 |
| DB-D-009 | 仅纯映射/完全从属数据允许级联删除 | 订单、支付、库存流水、知识版本、会话证据、MCP 和审计记录采用 `RESTRICT`、`SET NULL` 或软删除。 |
| DB-D-010 | 跨表状态规则由领域事务执行 | 数据库用主键、外键、唯一键、检查约束和条件更新兜底；上架、状态机、最后管理员等跨表规则由服务层事务及审计日志保证。 |

### 1.2 命名与公共约定

- 表名、字段名使用小写 `snake_case`；主键统一为 `id`，外键为 `<实体>_id`。
- 可变聚合根包含 `version INT UNSIGNED NOT NULL DEFAULT 0`，更新语句必须带旧版本条件。
- 普通可变表包含 `created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)` 和 `updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)`。
- 需要软删除的主数据增加 `deleted_at DATETIME(3) NULL`；追加型日志不设置 `updated_at` 和 `deleted_at`。
- 布尔字段使用 `TINYINT(1)`，并配置 `CHECK (字段 IN (0,1))`。
- JSON 字段使用 MySQL 原生 `JSON`；接口中的金额使用两位小数字符串，禁止以 `DOUBLE/FLOAT` 保存。
- 所有外键采用 `ON UPDATE RESTRICT`。后文只在关系矩阵中标注删除策略。

## 2. 实体总览

### 2.1 MySQL 物理表清单

| 业务域 | 物理表 | 主要用途 | 优先级 |
|---|---|---|---|
| 字典与身份权限 | `sys_dict_type`、`sys_dict_item`、`sys_user`、`sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission`、`sys_auth_session`、`sys_user_address`、`sys_file_object`、`sys_user_warehouse` | 字典、用户、RBAC、刷新会话、地址密文、文件元数据和仓库数据范围 | P0 |
| 平台治理 | `sys_config`、`sys_audit_log` | 版本化配置与不可篡改审计 | P0/P1 |
| 商品与搜索 | `mall_category`、`mall_brand`、`mall_attribute`、`mall_category_attribute`、`mall_product`、`mall_product_attribute`、`mall_sku`、`mall_sku_spec`、`mall_product_media`、`mall_product_promotion`、`mall_search_term`、`mall_search_log` | 分类、品牌、SPU/SKU、规格、媒体、展示促销、词典和搜索日志 | P0/P1 |
| 购物交易 | `mall_cart`、`mall_cart_item`、`mall_order`、`mall_order_address`、`mall_order_item`、`mall_order_status_log`、`mall_payment` | 购物车、订单快照、状态轨迹和模拟支付 | P0 |
| 库存履约与售后 | `mall_warehouse`、`mall_inventory`、`mall_inventory_log`、`mall_shipment`、`mall_shipment_item`、`mall_shipment_event`、`mall_order_exception`、`mall_after_sale`、`mall_after_sale_item`、`mall_after_sale_attachment`、`mall_after_sale_event` | 多仓预留、库存流水、发货、物流轨迹、异常和简化售后 | P0/P1 |
| 可选商品评价 | `mall_product_review`、`mall_review_media` | 已购商品评分、内容和图片 | P2，可选 |
| 知识与 FAQ | `ai_knowledge_source`、`ai_knowledge_version`、`ai_knowledge_chunk`、`ai_faq`、`ai_faq_version` | 逻辑知识源、文件版本、ES 分片登记和 FAQ 版本 | P0/P1 |
| RAG 会话与证据 | `ai_chat_session`、`ai_chat_message`、`ai_message_citation`、`ai_message_feedback`、`ai_trace`、`ai_retrieval_hit` | 会话、消息、引用、反馈、生成追踪和检索命中 | P0/P1 |
| 模型、Prompt 与 MCP | `ai_model_profile`、`ai_prompt_template`、`ai_prompt_version`、`ai_mcp_tool`、`ai_mcp_tool_version`、`ai_mcp_tool_role`、`ai_mcp_call` | 模型档案、提示词版本、只读工具白名单和调用审计 | P0/P1 |
| 客服与质量 | `cs_ticket`、`cs_ticket_event`、`ai_quality_issue` | 人工接管、工单时间线和质量问题闭环 | P1 |
| 评测 | `ai_eval_dataset`、`ai_eval_case`、`ai_eval_case_source`、`ai_eval_run`、`ai_eval_result` | 黄金问题集、期望来源、批量运行和逐题结果 | P0/P1 |
| 异步任务与运维 | `ops_outbox_event`、`ops_index_job`、`ops_maintenance_job`、`ops_alert_event` | 事务事件、ES 同步任务、备份恢复/重建和告警 | P0/P1 |

### 2.2 非 MySQL 对象

| 存储 | 对象 | 权威性 |
|---|---|---|
| Elasticsearch | `product_v*` 索引及 `product_read` 别名 | 商品检索读模型，可由 MySQL 重建。 |
| Elasticsearch | `knowledge_chunk_v*` 索引及 `knowledge_active` 别名 | 分片全文与 1024 维向量，可由 MySQL/MinIO 重建。 |
| Redis | 刷新令牌撤销缓存、限流、热点商品/FAQ、结算预览、MCP 短 TTL 结果、SSE 临时状态 | 全部可过期、可重建，不是交易事实。 |
| MinIO | 商品图片、知识原件、售后图片、评测导出、备份文件 | 二进制对象事实；关系和状态仍由 MySQL 元数据表管理。 |

## 3. 全量字段字典

说明：`PK` 为主键，`FK` 为外键，`UQ` 为唯一约束，`CK` 为检查约束，`IDX` 为普通/联合索引。长度列中的 `-` 表示该类型无单独长度参数。

### 3.1 字典域

#### 3.1.1 `sys_dict_type` 字典类型

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 主键 |
| type_code | VARCHAR | 64 | 否 | 无 | UQ | 字典类型代码 |
| type_name | VARCHAR | 128 | 否 | 无 |  | 中文名称 |
| description | VARCHAR | 500 | 是 | NULL |  | 说明 |
| enabled | TINYINT | 1 | 否 | 1 | CK 0/1 | 是否启用 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 UTC |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 UTC |

#### 3.1.2 `sys_dict_item` 字典项

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 主键 |
| dict_type_id | BIGINT UNSIGNED | - | 否 | 无 | FK | 所属字典类型 |
| item_code | VARCHAR | 64 | 否 | 无 | UQ(dict_type_id,item_code) | 枚举代码 |
| item_name | VARCHAR | 128 | 否 | 无 |  | 展示名称 |
| sort_order | INT | - | 否 | 0 | IDX(dict_type_id,enabled,sort_order) | 排序 |
| enabled | TINYINT | 1 | 否 | 1 | CK 0/1 | 是否启用 |
| ext_json | JSON | - | 是 | NULL |  | 扩展展示配置 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

### 3.2 知识库与 FAQ 域

#### 3.2.1 `ai_knowledge_source` 逻辑知识源

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 稳定知识源 ID |
| source_code | VARCHAR | 64 | 否 | 无 | UQ | 对外来源代码 |
| product_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(product_id,status) | 关联商品，通用政策可空 |
| source_type | VARCHAR | 32 | 否 | 无 | CK | MANUAL/FAQ/PRODUCT_SPEC/AFTER_SALE_POLICY/OTHER |
| title | VARCHAR | 255 | 否 | 无 |  | 来源标题 |
| description | VARCHAR | 1000 | 是 | NULL |  | 来源说明 |
| status | VARCHAR | 32 | 否 | 'ENABLED' | CK | ENABLED/DISABLED |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| version | INT UNSIGNED | - | 否 | 0 |  | 聚合乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 软删除时间 |

#### 3.2.2 `ai_knowledge_version` 知识文件版本

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 版本 ID |
| source_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(source_id,version_no) | 逻辑来源 |
| version_no | INT UNSIGNED | - | 否 | 无 |  | 版本号 |
| file_id | BIGINT UNSIGNED | - | 是 | NULL | FK | MinIO 原文件；后台手工 FAQ 生成的版本可为空 |
| content_hash | BINARY | 32 | 否 | 无 | UQ(source_id,content_hash) | 去重哈希 |
| status | VARCHAR | 32 | 否 | 'UPLOADED' | CK,IDX(status,updated_at) | UPLOADED/PARSING/INDEXING/ACTIVE/FAILED/NEEDS_REVIEW/DISABLED |
| active_source_guard | BIGINT UNSIGNED | - | 是 | 生成列 | UQ | ACTIVE 时取 source_id |
| parser_version | VARCHAR | 64 | 是 | NULL |  | Tika/PDFBox 解析版本 |
| embedding_model_profile_id | BIGINT UNSIGNED | - | 是 | NULL | FK | Embedding 模型档案 |
| page_count | INT UNSIGNED | - | 否 | 0 |  | 页数 |
| char_count | INT UNSIGNED | - | 否 | 0 |  | 抽取字符数 |
| chunk_count | INT UNSIGNED | - | 否 | 0 |  | 有效分片数 |
| error_code | VARCHAR | 64 | 是 | NULL |  | 最近错误码 |
| error_message | VARCHAR | 2000 | 是 | NULL |  | 脱敏错误摘要 |
| published_by | BIGINT UNSIGNED | - | 是 | NULL | FK | 发布人 |
| published_at | DATETIME | 3 | 是 | NULL |  | 发布时间 |
| disabled_at | DATETIME | 3 | 是 | NULL |  | 停用时间 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 上传时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.2.3 `ai_knowledge_chunk` 分片登记表

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | MySQL 分片登记 ID |
| source_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(source_id,status) | 冗余来源 ID，便于追溯 |
| knowledge_version_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(knowledge_version_id,chunk_no) | 知识版本 |
| chunk_no | INT UNSIGNED | - | 否 | 无 |  | 版本内顺序 |
| es_doc_id | VARCHAR | 128 | 否 | 无 | UQ | Elasticsearch `_id` |
| page_from | INT UNSIGNED | - | 是 | NULL |  | 起始页 |
| page_to | INT UNSIGNED | - | 是 | NULL | CK page_to>=page_from | 结束页 |
| token_count | INT UNSIGNED | - | 否 | 0 |  | 分片 token 数 |
| content_hash | BINARY | 32 | 否 | 无 | IDX(content_hash) | 分片文本哈希 |
| status | VARCHAR | 32 | 否 | 'INDEXED' | CK | INDEXED/DELETED/FAILED |
| indexed_at | DATETIME | 3 | 是 | NULL |  | ES 索引时间 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 登记时间 |

> `ai_knowledge_chunk` 不含 `content` 和 `embedding`。全文和 `dense_vector[1024]` 仅保存于 Elasticsearch；历史回答所需的短引用另存 `ai_message_citation.quote_snapshot`。

#### 3.2.4 `ai_faq` FAQ 逻辑主体

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | FAQ ID |
| faq_code | VARCHAR | 64 | 否 | 无 | UQ | FAQ 代码 |
| product_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(product_id,status) | 适用商品 |
| title | VARCHAR | 255 | 否 | 无 |  | 内部标题 |
| status | VARCHAR | 32 | 否 | 'ENABLED' | CK | ENABLED/DISABLED |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| version | INT UNSIGNED | - | 否 | 0 |  | 聚合乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 软删除时间 |

#### 3.2.5 `ai_faq_version` FAQ 内容版本

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | FAQ 版本 ID |
| faq_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(faq_id,version_no) | FAQ 主体 |
| version_no | INT UNSIGNED | - | 否 | 无 |  | 版本号 |
| question | VARCHAR | 1000 | 否 | 无 |  | 标准问题 |
| answer | TEXT | - | 否 | 无 |  | 标准答案 |
| status | VARCHAR | 32 | 否 | 'DRAFT' | CK | DRAFT/PENDING_REVIEW/ACTIVE/DISABLED |
| active_faq_guard | BIGINT UNSIGNED | - | 是 | 生成列 | UQ | ACTIVE 时取 faq_id |
| knowledge_version_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 发布后生成的知识版本 |
| effective_from | DATETIME | 3 | 是 | NULL |  | 生效起点 |
| effective_to | DATETIME | 3 | 是 | NULL | CK effective_to>effective_from | 生效终点 |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| approved_by | BIGINT UNSIGNED | - | 是 | NULL | FK | 审核人 |
| approved_at | DATETIME | 3 | 是 | NULL |  | 审核时间 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

### 3.3 RAG 会话、引用与追踪域

#### 3.3.1 `ai_chat_session` AI 会话

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 会话 ID |
| session_no | CHAR | 26 | 否 | 无 | UQ | 对外会话号 |
| user_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(user_id,last_message_at,id) | 登录用户 |
| guest_key_hash | BINARY | 32 | 是 | NULL |  | 游客标识哈希 |
| product_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 会话上下文商品 |
| title | VARCHAR | 255 | 否 | '新会话' |  | 会话标题 |
| status | VARCHAR | 32 | 否 | 'ACTIVE' | CK | ACTIVE/CLOSED/DELETED |
| ai_paused | TINYINT | 1 | 否 | 0 | CK 0/1 | 客服接管时暂停 AI |
| last_message_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 最后消息时间 |
| expires_at | DATETIME | 3 | 是 | NULL |  | 游客会话到期时间 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 用户删除时间 |

#### 3.3.2 `ai_chat_message` 会话消息

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 消息 ID |
| message_no | CHAR | 26 | 否 | 无 | UQ | 对外消息号 |
| session_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(session_id,sequence_no) | 会话 |
| sequence_no | INT UNSIGNED | - | 否 | 无 |  | 会话内顺序 |
| sender_type | VARCHAR | 16 | 否 | 无 | CK | USER/ASSISTANT/AGENT/SYSTEM |
| sender_user_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 用户或客服，系统/助手为空 |
| content | MEDIUMTEXT | - | 否 | 无 |  | 消息正文，按 90 天策略清理 |
| content_hash | BINARY | 32 | 否 | 无 |  | 正文完整性/去重摘要 |
| status | VARCHAR | 32 | 否 | 'COMPLETED' | CK | PENDING/STREAMING/COMPLETED/FAILED/CANCELLED |
| trace_id | CHAR | 26 | 是 | NULL | IDX | AI 回答追踪号；不设循环 FK |
| token_count | INT UNSIGNED | - | 否 | 0 |  | token 数 |
| metadata_json | JSON | - | 是 | NULL |  | 脱敏意图/工具摘要 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) | IDX(session_id,created_at,id) | 创建时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 用户可见软删除 |

#### 3.3.3 `ai_message_citation` 回答引用

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 引用 ID |
| message_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(message_id,ordinal) | AI 回答消息 |
| source_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(source_id,created_at) | 逻辑知识源 |
| knowledge_version_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 具体知识版本 |
| chunk_id | BIGINT UNSIGNED | - | 是 | NULL | FK | MySQL 分片登记 ID |
| product_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 商品引用 |
| ordinal | SMALLINT UNSIGNED | - | 否 | 无 | CK >0 | 回答内引用序号 |
| page_no | INT UNSIGNED | - | 是 | NULL |  | 页码 |
| source_title_snapshot | VARCHAR | 255 | 否 | 无 |  | 来源标题快照 |
| source_version_snapshot | INT UNSIGNED | - | 是 | NULL |  | 来源版本快照 |
| quote_snapshot | TEXT | - | 是 | NULL |  | 短证据快照，便于历史回看 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.3.4 `ai_message_feedback` 回答反馈

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 反馈 ID |
| message_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ | 每条回答一份用户反馈 |
| user_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 登录用户 |
| guest_key_hash | BINARY | 32 | 是 | NULL |  | 游客标识哈希 |
| rating | TINYINT | - | 否 | 无 | CK IN(-1,1),IDX(rating,created_at) | 点踩/点赞 |
| reason_code | VARCHAR | 32 | 是 | NULL | CK | NOT_RELEVANT/FACTUAL_ERROR/OUTDATED/TOOL_ERROR/UNSAFE/OTHER |
| comment | VARCHAR | 1000 | 是 | NULL |  | 补充说明，需脱敏 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.3.5 `ai_trace` AI 请求追踪

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 追踪主键 |
| trace_id | CHAR | 26 | 否 | 无 | UQ | 全链路追踪号 |
| session_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 会话 |
| user_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(user_id,created_at) | 用户 |
| user_message_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 用户问题 |
| assistant_message_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 回答消息 |
| route | VARCHAR | 32 | 否 | 无 | CK,IDX(status,route,created_at) | KNOWLEDGE/SEARCH/REALTIME_PRODUCT/ORDER/DELIVERY/MIXED/HUMAN |
| status | VARCHAR | 32 | 否 | 'RECEIVED' | CK | RECEIVED/RETRIEVING/TOOL_CALLING/GENERATING/COMPLETED/DEGRADED/FAILED/CANCELLED |
| query_hash | BINARY | 32 | 否 | 无 |  | 规范化问题哈希，不做全文检索 |
| chat_model_profile_id | BIGINT UNSIGNED | - | 是 | NULL | FK | ChatModel 档案 |
| embedding_model_profile_id | BIGINT UNSIGNED | - | 是 | NULL | FK | Embedding 档案 |
| prompt_version_id | BIGINT UNSIGNED | - | 是 | NULL | FK | Prompt 版本 |
| index_version | VARCHAR | 64 | 是 | NULL |  | ES 索引/别名版本 |
| retrieval_top_k | SMALLINT UNSIGNED | - | 否 | 0 |  | 配置 topK |
| evidence_count | SMALLINT UNSIGNED | - | 否 | 0 |  | 最终证据数 |
| tool_count | SMALLINT UNSIGNED | - | 否 | 0 |  | 工具调用数 |
| retrieval_ms | INT UNSIGNED | - | 否 | 0 |  | 检索耗时 |
| tool_ms | INT UNSIGNED | - | 否 | 0 |  | 工具耗时 |
| first_token_ms | INT UNSIGNED | - | 否 | 0 |  | 首 token 耗时 |
| generation_ms | INT UNSIGNED | - | 否 | 0 |  | 生成耗时 |
| total_ms | INT UNSIGNED | - | 否 | 0 |  | 总耗时 |
| input_tokens | INT UNSIGNED | - | 否 | 0 |  | 输入 token |
| output_tokens | INT UNSIGNED | - | 否 | 0 |  | 输出 token |
| error_code | VARCHAR | 64 | 是 | NULL |  | 错误码 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) | IDX(created_at,id) | 创建时间 |
| completed_at | DATETIME | 3 | 是 | NULL |  | 完成时间 |

#### 3.3.6 `ai_retrieval_hit` 检索命中明细

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 命中 ID |
| trace_pk | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(trace_pk,retriever_type,rank_no) | `ai_trace.id` |
| retriever_type | VARCHAR | 16 | 否 | 无 | CK | BM25/KNN/RRF |
| rank_no | SMALLINT UNSIGNED | - | 否 | 无 | CK >0 | 分路排名 |
| chunk_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 分片登记 |
| source_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(source_id,created_at) | 来源 |
| product_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 商品 |
| score | DECIMAL | 12,8 | 否 | 0 |  | 检索或融合分数 |
| selected_for_prompt | TINYINT | 1 | 否 | 0 | CK 0/1 | 是否进入最终 Prompt |
| page_no | INT UNSIGNED | - | 是 | NULL |  | 页码 |
| content_hash | BINARY | 32 | 是 | NULL |  | 命中文本哈希 |
| metadata_json | JSON | - | 是 | NULL |  | 脱敏元数据 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

### 3.4 模型、Prompt 与 MCP 域

#### 3.4.1 `ai_model_profile` 模型档案

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 模型档案 ID |
| profile_code | VARCHAR | 64 | 否 | 无 | UQ | 稳定配置代码 |
| provider | VARCHAR | 32 | 否 | 'OLLAMA' | CK | 当前为 OLLAMA |
| capability | VARCHAR | 16 | 否 | 无 | CK | CHAT/EMBEDDING |
| model_name | VARCHAR | 128 | 否 | 无 |  | 如 qwen2.5:7b-instruct/bge-m3 |
| base_url_config_key | VARCHAR | 128 | 是 | NULL |  | 引用系统配置键，不保存密钥 |
| embedding_dims | SMALLINT UNSIGNED | - | 是 | NULL | CK | Embedding 为 1024；Chat 可空 |
| context_window | INT UNSIGNED | - | 是 | NULL |  | 上下文窗口 |
| options_json | JSON | - | 是 | NULL |  | 温度等非敏感参数 |
| status | VARCHAR | 32 | 否 | 'ACTIVE' | CK | ACTIVE/DISABLED |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.4.2 `ai_prompt_template` Prompt 模板主体

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 模板 ID |
| template_code | VARCHAR | 64 | 否 | 无 | UQ | 模板代码 |
| name | VARCHAR | 128 | 否 | 无 |  | 模板名称 |
| purpose | VARCHAR | 500 | 否 | 无 |  | 使用场景 |
| status | VARCHAR | 32 | 否 | 'ENABLED' | CK | ENABLED/DISABLED |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.4.3 `ai_prompt_version` Prompt 版本

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 版本 ID |
| template_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(template_id,version_no) | 模板主体 |
| version_no | INT UNSIGNED | - | 否 | 无 |  | 版本号 |
| content | MEDIUMTEXT | - | 否 | 无 |  | Prompt 正文 |
| content_hash | BINARY | 32 | 否 | 无 |  | 内容哈希 |
| variables_schema | JSON | - | 否 | 无 |  | question/context/toolResults/constraints 等变量 Schema |
| status | VARCHAR | 32 | 否 | 'DRAFT' | CK | DRAFT/ACTIVE/RETIRED |
| active_template_guard | BIGINT UNSIGNED | - | 是 | 生成列 | UQ | ACTIVE 时取 template_id |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| approved_by | BIGINT UNSIGNED | - | 是 | NULL | FK | 发布审核人 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| activated_at | DATETIME | 3 | 是 | NULL |  | 激活时间 |

#### 3.4.4 `ai_mcp_tool` MCP 工具主体

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 工具 ID |
| tool_code | VARCHAR | 64 | 否 | 无 | UQ | 三个白名单工具代码 |
| name | VARCHAR | 128 | 否 | 无 |  | 展示名称 |
| description | VARCHAR | 1000 | 否 | 无 |  | 工具用途 |
| readonly_flag | TINYINT | 1 | 否 | 1 | CK =1 | 首期只读硬约束 |
| status | VARCHAR | 32 | 否 | 'ENABLED' | CK | ENABLED/DISABLED |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.4.5 `ai_mcp_tool_version` MCP 工具策略版本

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 工具版本 ID |
| tool_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(tool_id,version_no) | 工具主体 |
| version_no | INT UNSIGNED | - | 否 | 无 |  | 版本号 |
| input_schema | JSON | - | 否 | 无 |  | JSON Schema |
| output_schema | JSON | - | 否 | 无 |  | 输出 Schema |
| endpoint_code | VARCHAR | 64 | 否 | 无 |  | 受控服务端点代码，非任意 URL |
| timeout_ms | INT UNSIGNED | - | 否 | 3000 | CK 100-3000 | 硬超时 |
| retry_limit | TINYINT UNSIGNED | - | 否 | 0 | CK 0-2 | 只读调用重试上限 |
| concurrency_limit | SMALLINT UNSIGNED | - | 否 | 2 | CK 1-20 | 并发上限 |
| cache_ttl_seconds | SMALLINT UNSIGNED | - | 否 | 0 | CK 0-300 | 短缓存 TTL |
| redaction_rules_json | JSON | - | 是 | NULL |  | 返回字段脱敏规则 |
| status | VARCHAR | 32 | 否 | 'DRAFT' | CK | DRAFT/ACTIVE/RETIRED |
| active_tool_guard | BIGINT UNSIGNED | - | 是 | 生成列 | UQ | ACTIVE 时取 tool_id |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| activated_at | DATETIME | 3 | 是 | NULL |  | 激活时间 |

#### 3.4.6 `ai_mcp_tool_role` MCP 工具角色白名单

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| tool_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK | MCP 工具 |
| role_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK,IDX(role_id,tool_id) | 允许角色 |
| granted_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 授权人 |
| granted_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 授权时间 |

#### 3.4.7 `ai_mcp_call` MCP 调用审计

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 调用 ID |
| trace_pk | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX | `ai_trace.id` |
| tool_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(tool_id,status,created_at) | 工具主体 |
| tool_version_id | BIGINT UNSIGNED | - | 否 | 无 | FK | 执行策略版本 |
| caller_user_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 调用用户 |
| args_hash | BINARY | 32 | 否 | 无 |  | 原始参数摘要 |
| args_redacted_json | JSON | - | 是 | NULL |  | 脱敏参数 |
| status | VARCHAR | 32 | 否 | 无 | CK | SUCCESS/DENIED/TIMEOUT/INVALID_RESULT/CIRCUIT_OPEN/ERROR |
| result_code | VARCHAR | 64 | 否 | 无 |  | 结果码 |
| result_redacted_json | JSON | - | 是 | NULL |  | 最小化、脱敏结果 |
| source | VARCHAR | 64 | 是 | NULL |  | 数据源 |
| result_timestamp | DATETIME | 3 | 是 | NULL |  | 工具返回数据时间 |
| duration_ms | INT UNSIGNED | - | 否 | 0 |  | 调用耗时 |
| error_message | VARCHAR | 1000 | 是 | NULL |  | 脱敏错误摘要 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) | IDX(created_at,id) | 调用时间 |

### 3.5 客服与质量问题域

#### 3.5.1 `cs_ticket` 客服工单

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 工单 ID |
| ticket_no | VARCHAR | 32 | 否 | 无 | UQ | 工单号 |
| session_id | BIGINT UNSIGNED | - | 否 | 无 | FK | 被接管会话 |
| order_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 关联订单 |
| user_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 咨询用户 |
| assignee_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 当前客服 |
| status | VARCHAR | 32 | 否 | 'OPEN' | CK,IDX(status,priority,created_at) | OPEN/ASSIGNED/IN_PROGRESS/RESOLVED/CLOSED |
| priority | VARCHAR | 16 | 否 | 'NORMAL' | CK | LOW/NORMAL/HIGH/URGENT |
| active_session_guard | BIGINT UNSIGNED | - | 是 | 生成列 | UQ | 活动状态时取 session_id，防重复接管 |
| takeover_started_at | DATETIME | 3 | 是 | NULL |  | 接管时间 |
| closed_at | DATETIME | 3 | 是 | NULL |  | 关闭时间 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.5.2 `cs_ticket_event` 工单事件

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 事件 ID |
| ticket_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(ticket_id,created_at,id) | 工单 |
| event_type | VARCHAR | 32 | 否 | 无 | CK | CREATED/TAKEN_OVER/REPLIED/TRANSFERRED/RESOLVED/CLOSED |
| actor_user_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 操作人 |
| message_id | BIGINT UNSIGNED | - | 是 | NULL | FK | REPLIED 事件对应的会话消息 |
| note | VARCHAR | 1000 | 是 | NULL |  | 脱敏备注 |
| trace_id | CHAR | 26 | 否 | 无 | IDX | 追踪 ID |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 发生时间，只追加 |

#### 3.5.3 `ai_quality_issue` AI 质量问题

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 问题 ID |
| trace_pk | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX | AI 追踪 |
| feedback_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 用户反馈 |
| source_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 关联知识源 |
| category | VARCHAR | 32 | 否 | 无 | CK,IDX(category,status,created_at) | RETRIEVAL_MISS/GENERATION_ERROR/STALE_DATA/TOOL_FAILURE/MISSING_KNOWLEDGE |
| status | VARCHAR | 32 | 否 | 'OPEN' | CK | OPEN/ASSIGNED/RESOLVED/CLOSED |
| assigned_to | BIGINT UNSIGNED | - | 是 | NULL | FK | 负责人 |
| description | VARCHAR | 2000 | 否 | 无 |  | 脱敏问题说明 |
| resolution | VARCHAR | 2000 | 是 | NULL |  | 解决说明 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

### 3.6 黄金集与评测域

#### 3.6.1 `ai_eval_dataset` 评测数据集

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 数据集 ID |
| dataset_code | VARCHAR | 64 | 否 | 无 | UQ(dataset_code,version_no) | 数据集代码 |
| name | VARCHAR | 128 | 否 | 无 |  | 名称 |
| version_no | INT UNSIGNED | - | 否 | 1 |  | 版本号 |
| status | VARCHAR | 32 | 否 | 'DRAFT' | CK | DRAFT/ACTIVE/RETIRED |
| active_dataset_guard | VARCHAR | 64 | 是 | 生成列 | UQ | ACTIVE 时取 dataset_code，保证每个代码只有一个活动版本 |
| description | VARCHAR | 1000 | 是 | NULL |  | 说明 |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.6.2 `ai_eval_case` 黄金问题

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 用例 ID |
| dataset_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(dataset_id,case_hash) | 数据集 |
| product_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 商品过滤 |
| question | TEXT | - | 否 | 无 |  | 脱敏标准问题 |
| expected_answer | TEXT | - | 是 | NULL |  | 关键答案 |
| requires_mcp | TINYINT | 1 | 否 | 0 | CK 0/1 | 是否必须调用实时工具 |
| expected_refusal | TINYINT | 1 | 否 | 0 | CK 0/1 | 是否应拒答 |
| case_hash | BINARY | 32 | 否 | 无 |  | 问题及期望归一哈希 |
| enabled | TINYINT | 1 | 否 | 1 | CK 0/1 | 是否参与评测 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.6.3 `ai_eval_case_source` 用例期望来源

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| case_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK | 黄金问题 |
| source_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK,IDX(source_id,case_id) | 期望知识源 |
| required_flag | TINYINT | 1 | 否 | 1 | CK 0/1 | 是否必须命中 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.6.4 `ai_eval_run` 评测批次

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 运行 ID |
| run_no | VARCHAR | 32 | 否 | 无 | UQ | 评测批次号 |
| dataset_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(dataset_id,created_at) | 数据集 |
| chat_model_profile_id | BIGINT UNSIGNED | - | 否 | 无 | FK | Chat 模型 |
| embedding_model_profile_id | BIGINT UNSIGNED | - | 否 | 无 | FK | Embedding 模型 |
| prompt_version_id | BIGINT UNSIGNED | - | 否 | 无 | FK | Prompt 版本 |
| index_version | VARCHAR | 64 | 否 | 无 |  | ES 索引版本 |
| status | VARCHAR | 32 | 否 | 'PENDING' | CK | PENDING/RUNNING/SUCCEEDED/FAILED/CANCELLED |
| metrics_json | JSON | - | 是 | NULL |  | Recall@5、MRR、引用率、拒答率等聚合 |
| requested_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 发起人 |
| started_at | DATETIME | 3 | 是 | NULL |  | 开始时间 |
| finished_at | DATETIME | 3 | 是 | NULL |  | 结束时间 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.6.5 `ai_eval_result` 单题评测结果

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 结果 ID |
| run_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(run_id,case_id) | 评测批次 |
| case_id | BIGINT UNSIGNED | - | 否 | 无 | FK | 黄金问题 |
| trace_pk | BIGINT UNSIGNED | - | 是 | NULL | FK | 对应 AI 请求追踪 |
| generated_answer | MEDIUMTEXT | - | 是 | NULL |  | 生成答案 |
| retrieved_source_json | JSON | - | 是 | NULL |  | 命中来源摘要 |
| recall_at_5 | DECIMAL | 8,6 | 是 | NULL | CK 0-1 | Recall@5 |
| mrr | DECIMAL | 8,6 | 是 | NULL | CK 0-1 | MRR |
| citation_correct | TINYINT | 1 | 是 | NULL | CK 0/1 | 引用正确 |
| refusal_correct | TINYINT | 1 | 是 | NULL | CK 0/1 | 拒答正确 |
| tool_success | TINYINT | 1 | 是 | NULL | CK 0/1 | MCP 成功 |
| latency_ms | INT UNSIGNED | - | 否 | 0 |  | 端到端耗时 |
| error_code | VARCHAR | 64 | 是 | NULL |  | 错误码 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

### 3.7 用户与权限域

#### 3.7.1 `sys_user` 用户账号

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 用户 ID |
| username | VARCHAR | 64 | 否 | 无 | UQ | 登录名，统一小写保存 |
| mobile_cipher | VARBINARY | 512 | 是 | NULL |  | 手机号密文 |
| mobile_hash | BINARY | 32 | 是 | NULL | UQ | 标准化手机号 HMAC，用于登录和唯一校验 |
| password_hash | VARCHAR | 100 | 否 | 无 |  | BCrypt 哈希，cost 不低于 10 |
| nickname | VARCHAR | 64 | 否 | '' |  | 昵称 |
| avatar_file_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 头像文件元数据 |
| status | VARCHAR | 32 | 否 | 'ACTIVE' | CK | ACTIVE/LOCKED/DISABLED/PENDING_DELETE |
| failed_login_count | SMALLINT UNSIGNED | - | 否 | 0 | CK <=10 | 连续登录失败次数，成功登录后清零 |
| failed_login_window_started_at | DATETIME | 3 | 是 | NULL |  | 当前登录失败计数窗口起点；V4 增量迁移新增 |
| locked_until | DATETIME | 3 | 是 | NULL |  | 临时锁定截止时间 |
| last_login_at | DATETIME | 3 | 是 | NULL |  | 最后登录时间 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁版本 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) | IDX(status,created_at,id) | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 注销/软删除时间 |

#### 3.7.2 `sys_role` 角色

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 角色 ID |
| role_code | VARCHAR | 32 | 否 | 无 | UQ | CUSTOMER/CUSTOMER_SERVICE/PRODUCT_OPERATOR/FULFILLMENT_OPERATOR/PLATFORM_ADMIN |
| role_name | VARCHAR | 64 | 否 | 无 |  | 角色名称 |
| description | VARCHAR | 500 | 是 | NULL |  | 职责描述 |
| built_in | TINYINT | 1 | 否 | 0 | CK 0/1 | 内置角色不可删除 |
| status | VARCHAR | 32 | 否 | 'ACTIVE' | CK | ACTIVE/DISABLED |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.7.3 `sys_permission` 权限点

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 权限 ID |
| permission_code | VARCHAR | 64 | 否 | 无 | UQ | 如 `order:fulfill` |
| permission_name | VARCHAR | 128 | 否 | 无 |  | 权限名称 |
| resource | VARCHAR | 64 | 否 | 无 | IDX(resource,action) | 资源域 |
| action | VARCHAR | 32 | 否 | 无 |  | read/create/update/delete/execute |
| description | VARCHAR | 500 | 是 | NULL |  | 说明 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.7.4 `sys_user_role` 用户角色关联

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| user_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK | 用户 |
| role_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK,IDX(role_id,user_id) | 角色 |
| assigned_by | BIGINT UNSIGNED | - | 是 | NULL | FK | 分配人 |
| assigned_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 分配时间 |

#### 3.7.5 `sys_role_permission` 角色权限关联

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| role_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK | 角色 |
| permission_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK,IDX(permission_id,role_id) | 权限点 |
| granted_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 授权时间 |

#### 3.7.6 `sys_auth_session` 刷新会话

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 会话主键 |
| user_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(user_id,status,expires_at) | 用户 |
| token_family_id | CHAR | 26 | 否 | 无 | IDX(token_family_id,status,created_at) | 刷新令牌族 ID；轮换前后记录属于同一族 |
| refresh_token_hash | BINARY | 32 | 否 | 无 | UQ | 刷新令牌哈希，不存明文 |
| client_ip_hash | BINARY | 32 | 是 | NULL |  | 客户端 IP 哈希 |
| user_agent_hash | BINARY | 32 | 是 | NULL |  | User-Agent 哈希 |
| status | VARCHAR | 32 | 否 | 'ACTIVE' | CK | ACTIVE/ROTATED/REVOKED/EXPIRED |
| expires_at | DATETIME | 3 | 否 | 无 |  | 到期时间 |
| revoked_at | DATETIME | 3 | 是 | NULL |  | 撤销时间 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.7.7 `sys_user_address` 收货地址

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 地址 ID |
| user_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(user_id,deleted_at) | 所属用户 |
| receiver_cipher | VARBINARY | 512 | 否 | 无 |  | 收件人密文 |
| phone_cipher | VARBINARY | 512 | 否 | 无 |  | 手机号密文 |
| phone_hash | BINARY | 32 | 否 | 无 |  | 手机号 HMAC |
| province_code | VARCHAR | 16 | 否 | 无 |  | 省代码 |
| city_code | VARCHAR | 16 | 否 | 无 |  | 市代码 |
| district_code | VARCHAR | 16 | 否 | 无 |  | 区县代码 |
| detail_cipher | VARBINARY | 1024 | 否 | 无 |  | 详细地址密文 |
| address_label | VARCHAR | 32 | 是 | NULL |  | 家/公司等标签 |
| is_default | TINYINT | 1 | 否 | 0 | CK 0/1 | 是否默认 |
| default_user_guard | BIGINT UNSIGNED | - | 是 | 生成列 | UQ | 默认且未删除时取 user_id，否则 NULL |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 软删除时间 |

#### 3.7.8 `sys_file_object` MinIO 文件元数据

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 文件 ID |
| bucket | VARCHAR | 63 | 否 | 无 | UQ(bucket,object_key) | 私有桶 |
| object_key | VARCHAR | 512 | 否 | 无 |  | 对象键 |
| original_name | VARCHAR | 255 | 否 | 无 |  | 原始文件名 |
| content_type | VARCHAR | 128 | 否 | 无 |  | MIME 类型 |
| size_bytes | BIGINT UNSIGNED | - | 否 | 无 | CK size_bytes>0 | 文件大小 |
| sha256 | BINARY | 32 | 否 | 无 | IDX(sha256,biz_type) | 内容哈希 |
| biz_type | VARCHAR | 32 | 否 | 无 | CK | PRODUCT_MEDIA/KNOWLEDGE/AFTER_SALE/REVIEW/EXPORT/BACKUP |
| status | VARCHAR | 32 | 否 | 'ACTIVE' | CK | UPLOADING/ACTIVE/DELETED/FAILED |
| created_by | BIGINT UNSIGNED | - | 是 | NULL | FK | 上传人 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 逻辑删除时间 |

#### 3.7.9 `sys_user_warehouse` 用户仓库范围

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| user_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK | 仓储人员 |
| warehouse_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK,IDX(warehouse_id,user_id) | 被授权仓库 |
| assigned_by | BIGINT UNSIGNED | - | 是 | NULL | FK | 授权人 |
| assigned_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 授权时间 |

#### 3.7.10 `sys_config` 版本化系统配置

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 配置版本 ID |
| config_key | VARCHAR | 128 | 否 | 无 | UQ(config_key,version_no) | 配置键 |
| version_no | INT UNSIGNED | - | 否 | 无 |  | 版本号 |
| value_json | JSON | - | 是 | NULL |  | 非敏感配置值 |
| value_cipher | VARBINARY | 2048 | 是 | NULL |  | 敏感配置密文 |
| is_sensitive | TINYINT | 1 | 否 | 0 | CK 0/1 | 是否敏感 |
| status | VARCHAR | 32 | 否 | 'DRAFT' | CK | DRAFT/ACTIVE/RETIRED |
| active_key_guard | VARCHAR | 128 | 是 | 生成列 | UQ | ACTIVE 时取 config_key |
| effective_at | DATETIME | 3 | 是 | NULL |  | 生效时间 |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.7.11 `sys_audit_log` 审计日志

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 日志 ID |
| trace_id | CHAR | 26 | 否 | 无 | IDX | 全链路追踪 ID |
| actor_user_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(actor_user_id,created_at) | 操作者，删除后置空 |
| actor_role_code | VARCHAR | 32 | 是 | NULL |  | 角色快照 |
| action_code | VARCHAR | 64 | 否 | 无 |  | 动作代码 |
| target_type | VARCHAR | 64 | 否 | 无 | IDX(target_type,target_id,created_at) | 目标类型 |
| target_id | VARCHAR | 64 | 否 | 无 |  | 目标业务 ID |
| result_code | VARCHAR | 32 | 否 | 无 | CK | SUCCESS/FAILED/DENIED |
| before_json | JSON | - | 是 | NULL |  | 脱敏前值快照 |
| after_json | JSON | - | 是 | NULL |  | 脱敏后值快照 |
| ip_hash | BINARY | 32 | 是 | NULL |  | IP 哈希 |
| user_agent_hash | BINARY | 32 | 是 | NULL |  | User-Agent 哈希 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) | IDX(created_at,id) | 发生时间，只追加 |

### 3.8 商品、目录与搜索域

#### 3.8.1 `mall_category` 商品分类

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 分类 ID |
| parent_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 父分类，根分类为空 |
| category_code | VARCHAR | 64 | 否 | 无 | UQ | 分类编码 |
| name | VARCHAR | 128 | 否 | 无 |  | 分类名称 |
| level | TINYINT UNSIGNED | - | 否 | 1 | CK 1-5 | 层级 |
| path | VARCHAR | 512 | 否 | '/' |  | 祖先路径，如 `/1/10/` |
| sort_order | INT | - | 否 | 0 | IDX(parent_id,status,sort_order) | 排序 |
| status | VARCHAR | 32 | 否 | 'ENABLED' | CK | ENABLED/DISABLED |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 软删除时间 |

#### 3.8.2 `mall_brand` 品牌

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 品牌 ID |
| brand_code | VARCHAR | 64 | 否 | 无 | UQ | 品牌编码 |
| name | VARCHAR | 128 | 否 | 无 | IDX(name) | 品牌名称 |
| logo_file_id | BIGINT UNSIGNED | - | 是 | NULL | FK | Logo 文件 |
| description | VARCHAR | 1000 | 是 | NULL |  | 品牌简介 |
| sort_order | INT | - | 否 | 0 | IDX(status,sort_order) | 排序 |
| status | VARCHAR | 32 | 否 | 'ENABLED' | CK | ENABLED/DISABLED |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 软删除时间 |

#### 3.8.3 `mall_attribute` 属性字典

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 属性 ID |
| attribute_code | VARCHAR | 64 | 否 | 无 | UQ | 属性代码 |
| name | VARCHAR | 128 | 否 | 无 |  | 属性名 |
| value_type | VARCHAR | 16 | 否 | 'TEXT' | CK | TEXT/NUMBER/BOOLEAN/OPTION |
| unit | VARCHAR | 32 | 是 | NULL |  | 单位 |
| option_json | JSON | - | 是 | NULL |  | 可选值配置 |
| status | VARCHAR | 32 | 否 | 'ENABLED' | CK | ENABLED/DISABLED |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.8.4 `mall_category_attribute` 分类属性关联

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| category_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK | 分类 |
| attribute_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK,IDX(attribute_id,category_id) | 属性 |
| required_flag | TINYINT | 1 | 否 | 0 | CK 0/1 | 商品是否必填 |
| sku_flag | TINYINT | 1 | 否 | 0 | CK 0/1 | 是否参与 SKU 规格 |
| sort_order | INT | - | 否 | 0 |  | 展示顺序 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.8.5 `mall_product` SPU 商品

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 商品 ID |
| product_no | VARCHAR | 32 | 否 | 无 | UQ | 商品业务编号 |
| category_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(category_id,status,id) | 叶子分类 |
| brand_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(brand_id,status,id) | 品牌 |
| title | VARCHAR | 200 | 否 | 无 |  | 商品标题 |
| subtitle | VARCHAR | 255 | 是 | NULL |  | 副标题 |
| selling_points | JSON | - | 是 | NULL |  | 卖点数组 |
| detail_html | MEDIUMTEXT | - | 是 | NULL |  | 经白名单清洗的详情 |
| service_policy | TEXT | - | 是 | NULL |  | 售后说明 |
| status | VARCHAR | 32 | 否 | 'DRAFT' | CK,IDX(status,updated_at,id) | DRAFT/PENDING_REVIEW/ON_SALE/OFF_SALE |
| version | INT UNSIGNED | - | 否 | 0 |  | 业务乐观锁 |
| search_version | BIGINT UNSIGNED | - | 否 | 0 |  | ES 读模型版本 |
| published_at | DATETIME | 3 | 是 | NULL |  | 首次/最近发布时间 |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| updated_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 更新人 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 软删除时间 |

#### 3.8.6 `mall_product_attribute` 商品属性值

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 主键 |
| product_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(product_id,attribute_id) | 商品 |
| attribute_id | BIGINT UNSIGNED | - | 否 | 无 | FK | 属性 |
| value_text | VARCHAR | 512 | 是 | NULL |  | 文本/选项值 |
| value_num | DECIMAL | 18,6 | 是 | NULL |  | 数值 |
| value_bool | TINYINT | 1 | 是 | NULL | CK 0/1 | 布尔值 |
| option_code | VARCHAR | 64 | 是 | NULL |  | 选项代码 |
| sort_order | INT | - | 否 | 0 |  | 多值顺序 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.8.7 `mall_sku` 可售 SKU

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | SKU ID |
| product_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(product_id,status,id) | 所属 SPU |
| sku_code | VARCHAR | 64 | 否 | 无 | UQ | SKU 编码 |
| barcode | VARCHAR | 64 | 是 | NULL | UQ | 条码 |
| spec_json | JSON | - | 否 | 无 |  | 规格快照，便于接口返回 |
| spec_hash | BINARY | 32 | 否 | 无 | UQ(product_id,spec_hash) | 规范化规格组合哈希 |
| sale_price | DECIMAL | 12,2 | 否 | 0.00 | CK >=0 | 当前售价事实 |
| market_price | DECIMAL | 12,2 | 是 | NULL | CK >=0 | 划线价 |
| weight_grams | INT UNSIGNED | - | 否 | 0 |  | 重量 |
| status | VARCHAR | 32 | 否 | 'ENABLED' | CK | ENABLED/DISABLED |
| sort_order | INT | - | 否 | 0 |  | 排序 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 软删除时间 |

#### 3.8.8 `mall_sku_spec` SKU 规格明细

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| sku_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK | SKU |
| attribute_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK | 规格属性 |
| option_code | VARCHAR | 64 | 是 | NULL |  | 选项代码 |
| value_text | VARCHAR | 255 | 否 | 无 |  | 展示值 |
| sort_order | INT | - | 否 | 0 |  | 排序 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.8.9 `mall_product_media` 商品媒体

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 媒体关联 ID |
| product_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(product_id,file_id) | 商品 |
| file_id | BIGINT UNSIGNED | - | 否 | 无 | FK | MinIO 文件元数据 |
| media_type | VARCHAR | 16 | 否 | 'IMAGE' | CK | IMAGE/VIDEO/DOCUMENT |
| is_main | TINYINT | 1 | 否 | 0 | CK 0/1 | 是否主图 |
| main_product_guard | BIGINT UNSIGNED | - | 是 | 生成列 | UQ | 主图时取 product_id |
| sort_order | INT | - | 否 | 0 | IDX(product_id,media_type,sort_order) | 排序 |
| alt_text | VARCHAR | 255 | 是 | NULL |  | 替代文本 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.8.10 `mall_product_promotion` 展示促销

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 促销 ID |
| product_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(product_id,status,starts_at,ends_at) | 商品 |
| promotion_code | VARCHAR | 64 | 否 | 无 | UQ | 活动代码 |
| title | VARCHAR | 128 | 否 | 无 |  | 标题 |
| display_text | VARCHAR | 500 | 否 | 无 |  | 展示文案 |
| starts_at | DATETIME | 3 | 否 | 无 |  | 开始时间 |
| ends_at | DATETIME | 3 | 否 | 无 | CK ends_at>starts_at | 结束时间 |
| status | VARCHAR | 32 | 否 | 'DRAFT' | CK | DRAFT/ACTIVE/ENDED/DISABLED |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.8.11 `mall_search_term` 搜索词典

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 词条 ID |
| term | VARCHAR | 128 | 否 | 无 | UQ(term,term_type) | 原词 |
| term_type | VARCHAR | 16 | 否 | 无 | CK | SYNONYM/MODEL/BRAND/BLOCKED |
| target_term | VARCHAR | 128 | 是 | NULL |  | 同义词归一目标 |
| status | VARCHAR | 32 | 否 | 'ENABLED' | CK | ENABLED/DISABLED |
| created_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 创建人 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.8.12 `mall_search_log` 搜索日志

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 日志 ID |
| user_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(user_id,created_at) | 登录用户，可为空 |
| session_hash | BINARY | 32 | 是 | NULL |  | 匿名会话哈希 |
| query_text | VARCHAR | 256 | 否 | 无 |  | 已做敏感信息清洗的查询 |
| normalized_query | VARCHAR | 256 | 否 | 无 | IDX(normalized_query,created_at) | 归一查询 |
| filters_json | JSON | - | 是 | NULL |  | 分类、品牌、价格等过滤 |
| hit_count | INT UNSIGNED | - | 否 | 0 |  | 命中数 |
| latency_ms | INT UNSIGNED | - | 否 | 0 |  | 搜索耗时 |
| trace_id | CHAR | 26 | 否 | 无 | IDX | 追踪 ID |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) | IDX(created_at,id) | 发生时间 |

### 3.9 购物车、订单与支付域

#### 3.9.1 `mall_cart` 购物车

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 购物车 ID |
| user_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(user_id,status) | 所属消费者 |
| status | VARCHAR | 32 | 否 | 'ACTIVE' | CK | ACTIVE/ABANDONED/CHECKED_OUT |
| active_user_guard | BIGINT UNSIGNED | - | 是 | 生成列 | UQ | ACTIVE 时取 user_id，保证每人一个活动车 |
| expires_at | DATETIME | 3 | 是 | NULL |  | 过期时间 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.9.2 `mall_cart_item` 购物车项

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 购物车项 ID |
| cart_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(cart_id,sku_id) | 购物车 |
| sku_id | BIGINT UNSIGNED | - | 否 | 无 | FK | SKU，同 SKU 合并 |
| quantity | SMALLINT UNSIGNED | - | 否 | 1 | CK 1-99 | 数量 |
| selected | TINYINT | 1 | 否 | 1 | CK 0/1,IDX(cart_id,selected) | 是否选中结算 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 加入时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.9.3 `mall_order` 订单主表

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 订单 ID |
| order_no | VARCHAR | 32 | 否 | 无 | UQ | 对外订单号 |
| user_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(user_id,status,created_at,id) | 下单用户 |
| status | VARCHAR | 32 | 否 | 'PENDING_PAYMENT' | CK,IDX(status,created_at,id) | 订单状态机 |
| currency | CHAR | 3 | 否 | 'CNY' |  | ISO 4217 币种 |
| subtotal | DECIMAL | 12,2 | 否 | 0.00 | CK >=0 | 商品小计 |
| discount_amount | DECIMAL | 12,2 | 否 | 0.00 | CK >=0 | 优惠快照 |
| shipping_fee | DECIMAL | 12,2 | 否 | 0.00 | CK >=0 | 运费快照 |
| payable_amount | DECIMAL | 12,2 | 否 | 0.00 | CK >=0 | 应付金额 |
| paid_amount | DECIMAL | 12,2 | 否 | 0.00 | CK >=0 | 已付金额 |
| idempotency_key | VARCHAR | 64 | 否 | 无 | UQ(user_id,idempotency_key) | 建单幂等键 |
| request_hash | BINARY | 32 | 否 | 无 |  | 规范化建单请求的 SHA-256；用于识别同键异请求 |
| preview_token_hash | BINARY | 32 | 否 | 无 |  | 结算预览令牌哈希 |
| source | VARCHAR | 32 | 否 | 'WEB' | CK | WEB/ASSISTANT/ADMIN |
| cancel_reason | VARCHAR | 255 | 是 | NULL |  | 取消原因 |
| paid_at | DATETIME | 3 | 是 | NULL |  | 支付成功时间 |
| completed_at | DATETIME | 3 | 是 | NULL |  | 完成时间 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.9.4 `mall_order_address` 订单地址快照

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 快照 ID |
| order_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ | 与订单一对一 |
| receiver_cipher | VARBINARY | 512 | 否 | 无 |  | 收件人密文快照 |
| phone_cipher | VARBINARY | 512 | 否 | 无 |  | 手机密文快照 |
| phone_hash | BINARY | 32 | 否 | 无 |  | 手机 HMAC |
| province_code | VARCHAR | 16 | 否 | 无 |  | 省代码 |
| city_code | VARCHAR | 16 | 否 | 无 |  | 市代码 |
| district_code | VARCHAR | 16 | 否 | 无 |  | 区县代码 |
| detail_cipher | VARBINARY | 1024 | 否 | 无 |  | 详细地址密文快照 |
| snapshot_hash | BINARY | 32 | 否 | 无 |  | 快照完整性哈希 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.9.5 `mall_order_item` 订单项快照

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 订单项 ID |
| order_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(order_id,id) | 订单 |
| product_id | BIGINT UNSIGNED | - | 否 | 无 | FK | 原商品，用于追溯 |
| sku_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(sku_id,created_at) | 原 SKU |
| product_no_snapshot | VARCHAR | 32 | 否 | 无 |  | 商品编号快照 |
| sku_code_snapshot | VARCHAR | 64 | 否 | 无 |  | SKU 编码快照 |
| title_snapshot | VARCHAR | 200 | 否 | 无 |  | 标题快照 |
| spec_snapshot | JSON | - | 否 | 无 |  | 规格快照 |
| image_object_key_snapshot | VARCHAR | 512 | 是 | NULL |  | 主图对象键快照 |
| unit_price | DECIMAL | 12,2 | 否 | 无 | CK >=0 | 成交单价 |
| quantity | INT UNSIGNED | - | 否 | 无 | CK >0 | 购买数量 |
| discount_amount | DECIMAL | 12,2 | 否 | 0.00 | CK >=0 | 行优惠 |
| line_amount | DECIMAL | 12,2 | 否 | 无 | CK >=0 | 行应付金额 |
| shipped_qty | INT UNSIGNED | - | 否 | 0 | CK <=quantity | 已发数量 |
| after_sale_qty | INT UNSIGNED | - | 否 | 0 | CK <=quantity | 售后数量 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.9.6 `mall_order_status_log` 订单状态轨迹

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 轨迹 ID |
| order_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(order_id,created_at,id) | 订单 |
| from_status | VARCHAR | 32 | 是 | NULL |  | 原状态，首条为空 |
| to_status | VARCHAR | 32 | 否 | 无 | CK | 新状态 |
| actor_user_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 操作人，系统动作可空 |
| actor_type | VARCHAR | 16 | 否 | 'SYSTEM' | CK | USER/STAFF/SYSTEM/CALLBACK |
| accepted | TINYINT | 1 | 否 | 1 | CK 0/1 | 是否为合法并已执行的流转 |
| reason | VARCHAR | 500 | 是 | NULL |  | 原因或拒绝说明 |
| trace_id | CHAR | 26 | 否 | 无 | IDX | 追踪 ID |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 发生时间，只追加 |

#### 3.9.7 `mall_payment` 模拟支付记录

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 支付记录 ID |
| payment_no | VARCHAR | 32 | 否 | 无 | UQ | 支付流水号 |
| order_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(order_id,status,created_at) | 订单 |
| method | VARCHAR | 32 | 否 | 'MOCK' | CK | 当前仅 MOCK |
| status | VARCHAR | 32 | 否 | 'INIT' | CK | INIT/PROCESSING/SUCCESS/FAILED/CANCELLED |
| success_order_guard | BIGINT UNSIGNED | - | 是 | 生成列 | UQ | SUCCESS 时取 order_id，保证每个订单最多一条成功支付 |
| amount | DECIMAL | 12,2 | 否 | 无 | CK >=0 | 支付金额 |
| idempotency_key | VARCHAR | 64 | 否 | 无 | UQ | 模拟支付/回调幂等键 |
| external_txn_no | VARCHAR | 64 | 是 | NULL | UQ | 模拟渠道流水号 |
| request_hash | BINARY | 32 | 否 | 无 |  | 请求摘要 |
| response_code | VARCHAR | 64 | 是 | NULL |  | 渠道结果码 |
| paid_at | DATETIME | 3 | 是 | NULL |  | 成功时间 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

### 3.10 库存、履约与售后域

#### 3.10.1 `mall_warehouse` 仓库

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 仓库 ID |
| warehouse_code | VARCHAR | 32 | 否 | 无 | UQ | 仓库代码 |
| name | VARCHAR | 128 | 否 | 无 |  | 仓库名称 |
| region_code | VARCHAR | 16 | 是 | NULL | IDX(region_code,status) | 服务区域代码 |
| address_cipher | VARBINARY | 1024 | 是 | NULL |  | 仓库详细地址密文 |
| status | VARCHAR | 32 | 否 | 'ENABLED' | CK | ENABLED/DISABLED |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.10.2 `mall_inventory` SKU 仓库库存

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 库存行 ID |
| warehouse_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(warehouse_id,sku_id) | 仓库 |
| sku_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(sku_id,warehouse_id) | SKU |
| on_hand_qty | INT UNSIGNED | - | 否 | 0 | CK >=0 | 实物现存 |
| reserved_qty | INT UNSIGNED | - | 否 | 0 | CK >=0 且 <=on_hand_qty | 订单预占 |
| available_qty | INT UNSIGNED | - | 否 | 生成列 | IDX(warehouse_id,available_qty,sku_id) | `on_hand_qty-reserved_qty` |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.10.3 `mall_inventory_log` 库存流水

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 流水 ID |
| warehouse_id | BIGINT UNSIGNED | - | 否 | 无 | FK | 仓库 |
| sku_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(sku_id,created_at) | SKU |
| order_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(order_id,created_at) | 关联订单 |
| biz_type | VARCHAR | 32 | 否 | 无 | CK | RESERVE/RELEASE/SHIP_DEDUCT/ADJUST/RETURN_IN |
| idempotency_key | VARCHAR | 64 | 否 | 无 | UQ | 库存操作幂等键 |
| delta_on_hand | INT | - | 否 | 0 |  | 现存变化量 |
| delta_reserved | INT | - | 否 | 0 | CK 两个 delta 不同时为 0 | 预占变化量 |
| before_on_hand | INT UNSIGNED | - | 否 | 无 |  | 变更前现存 |
| after_on_hand | INT UNSIGNED | - | 否 | 无 |  | 变更后现存 |
| before_reserved | INT UNSIGNED | - | 否 | 无 |  | 变更前预占 |
| after_reserved | INT UNSIGNED | - | 否 | 无 |  | 变更后预占 |
| reason | VARCHAR | 500 | 否 | 无 |  | 原因 |
| actor_user_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 操作人 |
| trace_id | CHAR | 26 | 否 | 无 | IDX | 追踪 ID |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 发生时间，只追加 |

#### 3.10.4 `mall_shipment` 发货单

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 发货单 ID |
| shipment_no | VARCHAR | 32 | 否 | 无 | UQ | 发货单号 |
| order_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(order_id,status) | 订单 |
| warehouse_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(warehouse_id,status,created_at) | 发货仓 |
| status | VARCHAR | 32 | 否 | 'CREATED' | CK | CREATED/PICKING/SHIPPED/IN_TRANSIT/DELIVERED/EXCEPTION |
| carrier_code | VARCHAR | 32 | 是 | NULL |  | 承运商代码 |
| carrier_name | VARCHAR | 64 | 是 | NULL |  | 承运商快照 |
| tracking_no | VARCHAR | 64 | 是 | NULL | UQ | 物流单号 |
| shipped_at | DATETIME | 3 | 是 | NULL |  | 发货时间 |
| delivered_at | DATETIME | 3 | 是 | NULL |  | 签收时间 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.10.5 `mall_shipment_item` 发货商品关联

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| shipment_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK | 发货单 |
| order_item_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK,IDX(order_item_id) | 订单项 |
| quantity | INT UNSIGNED | - | 否 | 无 | CK >0 | 本次发货数量 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.10.6 `mall_shipment_event` 物流事件

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 事件 ID |
| shipment_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(shipment_id,event_time,id) | 发货单 |
| event_type | VARCHAR | 32 | 否 | 无 | CK | CREATED/PICKED/SHIPPED/TRANSIT/DELIVERED/EXCEPTION |
| event_time | DATETIME | 3 | 否 | 无 |  | 业务发生时间 |
| location | VARCHAR | 255 | 是 | NULL |  | 节点位置 |
| description | VARCHAR | 500 | 否 | 无 |  | 节点描述 |
| visible_to_user | TINYINT | 1 | 否 | 1 | CK 0/1 | 是否对消费者展示 |
| source | VARCHAR | 64 | 否 | 'MALL' | CK | MALL/MOCK_LOGISTICS/MCP |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 记录时间，只追加 |

#### 3.10.7 `mall_order_exception` 履约异常

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 异常 ID |
| order_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(order_id,status) | 订单 |
| exception_type | VARCHAR | 32 | 否 | 无 | CK | OUT_OF_STOCK/ADDRESS_ERROR/LOGISTICS_FAILURE/OTHER |
| severity | VARCHAR | 16 | 否 | 'MEDIUM' | CK | LOW/MEDIUM/HIGH |
| status | VARCHAR | 32 | 否 | 'OPEN' | CK,IDX(status,severity,created_at) | OPEN/PAUSED/RESOLVED/CLOSED |
| description | VARCHAR | 1000 | 否 | 无 |  | 异常说明 |
| owner_user_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 处理人 |
| resolved_at | DATETIME | 3 | 是 | NULL |  | 解决时间 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.10.8 `mall_after_sale` 售后单

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 售后 ID |
| after_sale_no | VARCHAR | 32 | 否 | 无 | UQ | 售后单号 |
| order_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(order_id,status) | 原订单 |
| user_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(user_id,status,created_at) | 申请用户 |
| type | VARCHAR | 32 | 否 | 无 | CK | RETURN_REFUND/REFUND_ONLY |
| status | VARCHAR | 32 | 否 | 'SUBMITTED' | CK | 简化售后状态机 |
| reason | VARCHAR | 255 | 否 | 无 |  | 原因 |
| description | VARCHAR | 2000 | 是 | NULL |  | 补充说明 |
| requested_amount | DECIMAL | 12,2 | 否 | 0.00 | CK >=0 | 申请金额 |
| approved_amount | DECIMAL | 12,2 | 是 | NULL | CK >=0 | 审核金额 |
| reviewed_by | BIGINT UNSIGNED | - | 是 | NULL | FK | 审核人 |
| reviewed_at | DATETIME | 3 | 是 | NULL |  | 审核时间 |
| result_text | VARCHAR | 1000 | 是 | NULL |  | 处理结果占位，不调用真实退款 |
| version | INT UNSIGNED | - | 否 | 0 |  | 乐观锁 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.10.9 `mall_after_sale_item` 售后商品

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| after_sale_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK | 售后单 |
| order_item_id | BIGINT UNSIGNED | - | 否 | 无 | PK,FK,IDX(order_item_id) | 订单项 |
| quantity | INT UNSIGNED | - | 否 | 无 | CK >0 | 售后数量 |
| amount | DECIMAL | 12,2 | 否 | 无 | CK >=0 | 对应金额 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.10.10 `mall_after_sale_attachment` 售后附件

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 关联 ID |
| after_sale_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(after_sale_id,file_id) | 售后单 |
| file_id | BIGINT UNSIGNED | - | 否 | 无 | FK | MinIO 文件元数据 |
| sort_order | INT | - | 否 | 0 |  | 排序 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

#### 3.10.11 `mall_after_sale_event` 售后事件

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 事件 ID |
| after_sale_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(after_sale_id,created_at,id) | 售后单 |
| from_status | VARCHAR | 32 | 是 | NULL |  | 原状态 |
| to_status | VARCHAR | 32 | 否 | 无 | CK | 新状态 |
| actor_user_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 操作人 |
| note | VARCHAR | 1000 | 是 | NULL |  | 处理备注 |
| trace_id | CHAR | 26 | 否 | 无 | IDX | 追踪 ID |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 发生时间，只追加 |

#### 3.10.12 `mall_product_review` 商品评价（P2 可选）

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 评价 ID |
| product_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(product_id,status,created_at) | 商品 |
| sku_id | BIGINT UNSIGNED | - | 否 | 无 | FK | SKU |
| order_item_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ | 一条订单项仅评价一次 |
| user_id | BIGINT UNSIGNED | - | 否 | 无 | FK,IDX(user_id,created_at) | 评价人 |
| rating | TINYINT UNSIGNED | - | 否 | 无 | CK 1-5 | 星级 |
| content | VARCHAR | 2000 | 是 | NULL |  | 评价正文 |
| status | VARCHAR | 32 | 否 | 'PENDING' | CK | PENDING/APPROVED/REJECTED/HIDDEN |
| reply_text | VARCHAR | 1000 | 是 | NULL |  | 商家回复 |
| replied_by | BIGINT UNSIGNED | - | 是 | NULL | FK | 回复人 |
| replied_at | DATETIME | 3 | 是 | NULL |  | 回复时间 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |
| deleted_at | DATETIME | 3 | 是 | NULL |  | 用户可见软删除 |

#### 3.10.13 `mall_review_media` 评价图片（P2 可选）

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 关联 ID |
| review_id | BIGINT UNSIGNED | - | 否 | 无 | FK,UQ(review_id,file_id) | 商品评价 |
| file_id | BIGINT UNSIGNED | - | 否 | 无 | FK | MinIO 文件元数据 |
| sort_order | INT | - | 否 | 0 | IDX(review_id,sort_order) | 排序 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |

### 3.11 异步任务与运维域

#### 3.11.1 `ops_outbox_event` 事务 Outbox 事件

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 事件主键 |
| event_id | CHAR | 26 | 否 | 无 | UQ | 对外事件 ID |
| aggregate_type | VARCHAR | 64 | 否 | 无 | CK,UQ(aggregate_type,aggregate_id,aggregate_version,event_type) | PRODUCT/KNOWLEDGE |
| aggregate_id | BIGINT UNSIGNED | - | 否 | 无 |  | 聚合 ID；多态引用不设 FK |
| aggregate_version | BIGINT UNSIGNED | - | 否 | 无 |  | 目标版本 |
| event_type | VARCHAR | 64 | 否 | 无 | CK | PRODUCT_UPSERT/PRODUCT_DELETE/KNOWLEDGE_PUBLISHED/KNOWLEDGE_DISABLED |
| payload_json | JSON | - | 否 | 无 |  | 最小事件负载，不含密钥/PII |
| status | VARCHAR | 32 | 否 | 'NEW' | CK,IDX(status,next_attempt_at,id) | NEW/PROCESSING/PUBLISHED/RETRY_WAIT/DEAD |
| retry_count | SMALLINT UNSIGNED | - | 否 | 0 |  | 已重试次数 |
| next_attempt_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 下次尝试时间 |
| processed_at | DATETIME | 3 | 是 | NULL |  | 完成时间 |
| last_error | VARCHAR | 2000 | 是 | NULL |  | 脱敏错误摘要 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) | IDX(created_at,id) | 与业务事务同时创建 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 状态更新时间 |

#### 3.11.2 `ops_index_job` Elasticsearch 索引任务

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 任务 ID |
| job_no | VARCHAR | 32 | 否 | 无 | UQ | 任务编号 |
| idempotency_key | BINARY | 32 | 否 | 无 | UQ | 任务类型、目标和目标版本的规范化幂等摘要 |
| job_type | VARCHAR | 32 | 否 | 无 | CK | PRODUCT_UPSERT/PRODUCT_DELETE/KNOWLEDGE_INDEX/KNOWLEDGE_DELETE/FULL_REBUILD |
| product_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(product_id,status) | 商品目标 |
| knowledge_version_id | BIGINT UNSIGNED | - | 是 | NULL | FK,IDX(knowledge_version_id,status) | 知识版本目标 |
| outbox_event_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 来源事件 |
| stage | VARCHAR | 32 | 否 | 'PENDING' | CK | PENDING/PARSE/SPLIT/EMBED/WRITE_ES/VERIFY/SWITCH_ALIAS/DONE |
| status | VARCHAR | 32 | 否 | 'PENDING' | CK,IDX(status,next_retry_at,id) | PENDING/RUNNING/RETRY_WAIT/SUCCEEDED/FAILED/CANCELLED |
| progress_percent | TINYINT UNSIGNED | - | 否 | 0 | CK 0-100 | 进度 |
| retry_count | SMALLINT UNSIGNED | - | 否 | 0 |  | 已重试次数 |
| max_retry | SMALLINT UNSIGNED | - | 否 | 3 |  | 最大重试次数 |
| next_retry_at | DATETIME | 3 | 是 | NULL |  | 下次重试 |
| target_version | BIGINT UNSIGNED | - | 是 | NULL |  | 目标 ES 版本 |
| error_code | VARCHAR | 64 | 是 | NULL |  | 错误码 |
| error_message | VARCHAR | 2000 | 是 | NULL |  | 脱敏错误摘要 |
| requested_by | BIGINT UNSIGNED | - | 是 | NULL | FK | 人工任务发起人 |
| started_at | DATETIME | 3 | 是 | NULL |  | 开始时间 |
| finished_at | DATETIME | 3 | 是 | NULL |  | 完成时间 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.11.3 `ops_maintenance_job` 维护任务

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 任务 ID |
| job_no | VARCHAR | 32 | 否 | 无 | UQ | 维护任务号 |
| job_type | VARCHAR | 32 | 否 | 无 | CK | BACKUP/RESTORE/FULL_REINDEX/CACHE_CLEAN |
| scope_json | JSON | - | 否 | 无 |  | 受控目标范围 |
| status | VARCHAR | 32 | 否 | 'PENDING' | CK,IDX(job_type,status,created_at) | PENDING/RUNNING/SUCCEEDED/FAILED/CANCELLED |
| progress_percent | TINYINT UNSIGNED | - | 否 | 0 | CK 0-100 | 进度 |
| requested_by | BIGINT UNSIGNED | - | 否 | 无 | FK | 发起管理员 |
| confirmation_hash | BINARY | 32 | 否 | 无 |  | 二次确认文本摘要 |
| result_file_id | BIGINT UNSIGNED | - | 是 | NULL | FK | 报告/备份对象元数据 |
| error_message | VARCHAR | 2000 | 是 | NULL |  | 脱敏错误 |
| started_at | DATETIME | 3 | 是 | NULL |  | 开始时间 |
| finished_at | DATETIME | 3 | 是 | NULL |  | 结束时间 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 创建时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

#### 3.11.4 `ops_alert_event` 告警事件

| 字段名 | 数据类型 | 长度或精度 | 可空 | 默认值 | 键与约束 | 说明 |
|---|---|---:|:---:|---|---|---|
| id | BIGINT UNSIGNED | - | 否 | 无 | PK | 告警 ID |
| alert_code | VARCHAR | 64 | 否 | 无 |  | 告警类型代码 |
| severity | VARCHAR | 16 | 否 | 'WARNING' | CK,IDX(status,severity,created_at) | INFO/WARNING/CRITICAL |
| component | VARCHAR | 32 | 否 | 无 | CK,IDX(component,created_at) | MYSQL/REDIS/ES/MINIO/OLLAMA/MCP/INDEXER |
| status | VARCHAR | 32 | 否 | 'OPEN' | CK | OPEN/ACKNOWLEDGED/CLOSED |
| metric_value | DECIMAL | 18,6 | 是 | NULL |  | 触发值 |
| threshold_value | DECIMAL | 18,6 | 是 | NULL |  | 阈值 |
| trace_id | CHAR | 26 | 是 | NULL | IDX | 关联追踪号 |
| summary | VARCHAR | 500 | 否 | 无 |  | 告警摘要 |
| acknowledged_by | BIGINT UNSIGNED | - | 是 | NULL | FK | 确认人 |
| acknowledged_at | DATETIME | 3 | 是 | NULL |  | 确认时间 |
| closed_at | DATETIME | 3 | 是 | NULL |  | 关闭时间 |
| created_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 发生时间 |
| updated_at | DATETIME | 3 | 否 | CURRENT_TIMESTAMP(3) |  | 更新时间 |

## 4. 实体关系与外键策略

### 4.1 关系矩阵

| 父实体 | 子实体/关联实体 | 基数 | 关联字段 | 删除策略 | 业务说明 |
|---|---|---|---|---|---|
| `sys_dict_type` | `sys_dict_item` | 1:N | `dict_type_id` | CASCADE | 删除未使用字典类型时同时清理字典项；生产环境通常只停用。 |
| `sys_user` | `sys_user_role` | 1:N | `user_id` | CASCADE | 用户与角色的多对多中间表。 |
| `sys_role` | `sys_user_role` | 1:N | `role_id` | CASCADE | 角色删除前仍须通过“最后管理员”业务检查。 |
| `sys_role` | `sys_role_permission` | 1:N | `role_id` | CASCADE | 角色与权限的多对多中间表。 |
| `sys_permission` | `sys_role_permission` | 1:N | `permission_id` | CASCADE | 删除权限点时清理映射。 |
| `sys_user` | `sys_auth_session` | 1:N | `user_id` | CASCADE | 账号注销可撤销并清理刷新会话。 |
| `sys_user` | `sys_user_address` | 1:N | `user_id` | RESTRICT | 地址采用软删除；历史订单不引用该表。 |
| `sys_user` | `sys_user_warehouse` | 1:N | `user_id` | CASCADE | 仓储人员数据范围。 |
| `mall_warehouse` | `sys_user_warehouse` | 1:N | `warehouse_id` | CASCADE | 仓库停用优先于删除。 |
| `sys_file_object` | 商品/知识/售后/评价文件关联 | 1:N | 各表 `file_id` | RESTRICT | 被业务引用的对象不可物理删除。 |
| `mall_category` | `mall_category` | 1:N | `parent_id` | RESTRICT | 自关联分类树；有子分类时禁止删除。 |
| `mall_category` | `mall_product` | 1:N | `category_id` | RESTRICT | 分类下有商品时仅可停用或迁移。 |
| `mall_brand` | `mall_product` | 1:N | `brand_id` | RESTRICT | 品牌停用不改变历史订单快照。 |
| `mall_category`/`mall_attribute` | `mall_category_attribute` | M:N | 复合主键 | CASCADE | 分类属性模板。 |
| `mall_product` | `mall_product_attribute` | 1:N | `product_id` | CASCADE | 商品编辑时可重建属性值。 |
| `mall_product` | `mall_sku` | 1:N | `product_id` | RESTRICT | SKU 和历史交易存在时禁止物理删除 SPU。 |
| `mall_sku`/`mall_attribute` | `mall_sku_spec` | M:N | 复合主键 | CASCADE/RESTRICT | SKU 删除清规格；属性被使用时禁止删除。 |
| `mall_product` | `mall_product_media` | 1:N | `product_id` | RESTRICT | `product_id` 被主图条件唯一生成列使用；MySQL 8.0 不允许该组合采用 CASCADE。应用须先显式删除媒体关联，再删除未交易商品；不删除 MinIO 对象元数据。 |
| `mall_product` | `mall_product_promotion` | 1:N | `product_id` | CASCADE | 仅展示活动。 |
| `sys_user` | `mall_cart` | 1:N | `user_id` | RESTRICT | 可保留历史购物车；条件唯一键保证一个 ACTIVE。 |
| `mall_cart` | `mall_cart_item` | 1:N | `cart_id` | CASCADE | 购物车从属项。 |
| `mall_sku` | `mall_cart_item` | 1:N | `sku_id` | RESTRICT | 下架 SKU 标记失效，不删除购物车历史。 |
| `sys_user` | `mall_order` | 1:N | `user_id` | RESTRICT | 注销采用脱敏，订单至少保留 180 天。 |
| `mall_order` | `mall_order_address` | 1:1 | `order_id` 唯一 | CASCADE | 地址是订单完全从属快照。 |
| `mall_order` | `mall_order_item` | 1:N | `order_id` | RESTRICT | 交易明细不可级联误删。 |
| `mall_product`/`mall_sku` | `mall_order_item` | 1:N | `product_id`/`sku_id` | RESTRICT | 主数据采用软删除，同时保留订单项快照。 |
| `mall_order` | `mall_order_status_log` | 1:N | `order_id` | RESTRICT | 状态时间线只追加。 |
| `mall_order` | `mall_payment` | 1:N | `order_id` | RESTRICT | 支持多次支付尝试，成功记录由状态约束控制。 |
| `mall_warehouse`/`mall_sku` | `mall_inventory` | 1:N | `warehouse_id`/`sku_id` | RESTRICT | `(warehouse_id,sku_id)` 唯一。 |
| `mall_warehouse`/`mall_sku` | `mall_inventory_log` | 1:N | `warehouse_id`/`sku_id` | RESTRICT | 库存流水永久保留。 |
| `mall_order` | `mall_inventory_log` | 1:N | `order_id` | SET NULL | 归档订单时仍保留库存流水。 |
| `mall_order` | `mall_shipment` | 1:N | `order_id` | RESTRICT | 允许拆单发货。 |
| `mall_shipment`/`mall_order_item` | `mall_shipment_item` | M:N | 复合主键 | CASCADE/RESTRICT | 发货单包含多个订单项。 |
| `mall_shipment` | `mall_shipment_event` | 1:N | `shipment_id` | RESTRICT | 物流事件只追加。 |
| `mall_order` | `mall_order_exception` | 1:N | `order_id` | RESTRICT | 一个订单可发生多个异常。 |
| `mall_order`/`sys_user` | `mall_after_sale` | 1:N | `order_id`/`user_id` | RESTRICT | 售后必须绑定原订单和申请人。 |
| `mall_after_sale`/`mall_order_item` | `mall_after_sale_item` | M:N | 复合主键 | CASCADE/RESTRICT | 售后单可包含多个订单项。 |
| `mall_after_sale` | `mall_after_sale_attachment` | 1:N | `after_sale_id` | CASCADE | 售后附件关联。 |
| `mall_after_sale` | `mall_after_sale_event` | 1:N | `after_sale_id` | RESTRICT | 售后状态时间线只追加。 |
| `mall_order_item` | `mall_product_review` | 1:0..1 | `order_item_id` 唯一 | RESTRICT | P2 已购评价。 |
| `mall_product_review` | `mall_review_media` | 1:N | `review_id` | CASCADE | P2 评价图片关联。 |
| `mall_product` | `ai_knowledge_source` | 1:N | `product_id` | SET NULL | 通用知识可不绑定商品；商品停用不破坏历史来源。 |
| `ai_knowledge_source` | `ai_knowledge_version` | 1:N | `source_id` | RESTRICT | 条件唯一键保证一个 ACTIVE 版本。 |
| `ai_knowledge_version` | `ai_knowledge_chunk` | 1:N | `knowledge_version_id` | RESTRICT | MySQL 只登记 ES 分片元数据。 |
| `ai_faq` | `ai_faq_version` | 1:N | `faq_id` | RESTRICT | FAQ 发布版本不可覆盖。 |
| `ai_knowledge_version` | `ai_faq_version` | 1:N | `knowledge_version_id` | SET NULL | FAQ 发布可生成知识版本。 |
| `sys_user` | `ai_chat_session` | 1:N | `user_id` | RESTRICT | owner 检查约束要求用户或游客标识至少存在一个；账号注销采用软删除与脱敏，不物理删除用户。 |
| `ai_chat_session` | `ai_chat_message` | 1:N | `session_id` | CASCADE | 用户删除会话为软删除；仅测试清理可级联。 |
| `ai_chat_message` | `ai_message_citation` | 1:N | `message_id` | CASCADE | 回答删除时清引用关系。 |
| `ai_chat_message` | `ai_message_feedback` | 1:0..1 | `message_id` 唯一 | CASCADE | 每条回答一份所有者反馈。 |
| `sys_user` | `ai_message_feedback` | 1:N | `user_id` | RESTRICT | owner 检查约束要求用户或游客标识至少存在一个；账号注销采用软删除与脱敏。 |
| `ai_chat_session` | `ai_trace` | 1:N | `session_id` | SET NULL | 安全追踪可在会话清理后保留匿名指标。 |
| `ai_trace` | `ai_retrieval_hit` | 1:N | `trace_pk` | CASCADE | 检索诊断从属于追踪。 |
| `ai_model_profile` | 知识版本/追踪/评测 | 1:N | 各模型档案 FK | SET NULL/RESTRICT | 历史评测必须保留模型版本引用。 |
| `ai_prompt_template` | `ai_prompt_version` | 1:N | `template_id` | RESTRICT | 条件唯一键保证一个 ACTIVE Prompt。 |
| `ai_mcp_tool` | `ai_mcp_tool_version` | 1:N | `tool_id` | RESTRICT | 工具 Schema 和超时策略版本化。 |
| `ai_mcp_tool`/`sys_role` | `ai_mcp_tool_role` | M:N | 复合主键 | CASCADE | MCP 角色白名单。 |
| `ai_trace` | `ai_mcp_call` | 1:N | `trace_pk` | SET NULL | 调用审计可独立保留。 |
| `ai_chat_session` | `cs_ticket` | 1:N | `session_id` | RESTRICT | 条件唯一键防止并发接管。 |
| `cs_ticket` | `cs_ticket_event` | 1:N | `ticket_id` | RESTRICT | 工单事件只追加。 |
| `ai_chat_message` | `cs_ticket_event` | 1:N | `message_id` | SET NULL | 回复正文进入统一会话时间线，工单事件只保存关联和操作摘要。 |
| `ai_trace` | `ai_quality_issue` | 1:N | `trace_pk` | RESTRICT | 质量问题必须可回溯。 |
| `ai_eval_dataset` | `ai_eval_case` | 1:N | `dataset_id` | CASCADE | 草稿数据集可整体清理。 |
| `ai_eval_case`/`ai_knowledge_source` | `ai_eval_case_source` | M:N | 复合主键 | CASCADE/RESTRICT | 黄金问题期望来源。 |
| `ai_eval_dataset` | `ai_eval_run` | 1:N | `dataset_id` | RESTRICT | 已运行数据集不可删除。 |
| `ai_eval_run`/`ai_eval_case` | `ai_eval_result` | 1:N | `run_id`/`case_id` | CASCADE/RESTRICT | 每批每题唯一结果。 |
| `ops_outbox_event` | `ops_index_job` | 1:N | `outbox_event_id` | SET NULL | 手工任务也可无 Outbox。 |
| 商品/知识版本 | `ops_index_job` | 1:N | `product_id`/`knowledge_version_id` | RESTRICT | 任务目标互斥检查依赖这两个字段；索引任务保留审计与失败历史，主数据采用软删除。 |

以下创建人、审核人、操作人和数据范围字段也是显式外键；为避免矩阵重复，统一在 ER 图中按字段语义标注：`sys_file_object.created_by`、`mall_product.created_by/updated_by`、`mall_search_term.created_by`、`mall_after_sale.reviewed_by`、`mall_after_sale_event.actor_user_id`、AI 模型/Prompt/MCP/知识/FAQ/评测实体的 `created_by` 或审核人字段，以及 `cs_ticket_event.actor_user_id`、`ops_maintenance_job.requested_by`。这些 FK 均采用 DDL 中声明的 `RESTRICT` 或 `SET NULL` 策略。

### 4.2 完整 Mermaid ER 图

以下图只列主键与外键；`UQ` 表示唯一键。删除策略已在关系标签和上一节矩阵中给出。

```mermaid
erDiagram
    SYS_DICT_TYPE ||--o{ SYS_DICT_ITEM : "CASCADE"
    SYS_FILE_OBJECT |o--o{ SYS_USER : "avatar SET NULL"
    SYS_USER ||--o{ SYS_USER_ROLE : "user CASCADE / assigner SET NULL"
    SYS_ROLE ||--o{ SYS_USER_ROLE : "CASCADE"
    SYS_ROLE ||--o{ SYS_ROLE_PERMISSION : "CASCADE"
    SYS_PERMISSION ||--o{ SYS_ROLE_PERMISSION : "CASCADE"
    SYS_USER ||--o{ SYS_AUTH_SESSION : "CASCADE"
    SYS_USER ||--o{ SYS_USER_ADDRESS : "RESTRICT"
    SYS_USER ||--o{ SYS_USER_WAREHOUSE : "user CASCADE / assigner SET NULL"
    MALL_WAREHOUSE ||--o{ SYS_USER_WAREHOUSE : "CASCADE"
    SYS_USER ||--o{ SYS_FILE_OBJECT : "creator SET NULL"
    SYS_USER ||--o{ MALL_PRODUCT : "creator/updater RESTRICT"
    SYS_USER ||--o{ MALL_SEARCH_TERM : "creator RESTRICT"
    SYS_USER |o--o{ SYS_CONFIG : "creator RESTRICT"
    SYS_USER |o--o{ SYS_AUDIT_LOG : "actor SET NULL"

    MALL_CATEGORY |o--o{ MALL_CATEGORY : "parent RESTRICT"
    SYS_FILE_OBJECT |o--o{ MALL_BRAND : "logo SET NULL"
    MALL_CATEGORY ||--o{ MALL_CATEGORY_ATTRIBUTE : "CASCADE"
    MALL_ATTRIBUTE ||--o{ MALL_CATEGORY_ATTRIBUTE : "CASCADE"
    MALL_CATEGORY ||--o{ MALL_PRODUCT : "RESTRICT"
    MALL_BRAND |o--o{ MALL_PRODUCT : "RESTRICT"
    MALL_PRODUCT ||--o{ MALL_PRODUCT_ATTRIBUTE : "CASCADE"
    MALL_ATTRIBUTE ||--o{ MALL_PRODUCT_ATTRIBUTE : "RESTRICT"
    MALL_PRODUCT ||--|{ MALL_SKU : "RESTRICT"
    MALL_SKU ||--o{ MALL_SKU_SPEC : "CASCADE"
    MALL_ATTRIBUTE ||--o{ MALL_SKU_SPEC : "RESTRICT"
    MALL_PRODUCT ||--o{ MALL_PRODUCT_MEDIA : "CASCADE"
    SYS_FILE_OBJECT ||--o{ MALL_PRODUCT_MEDIA : "RESTRICT"
    MALL_PRODUCT ||--o{ MALL_PRODUCT_PROMOTION : "CASCADE"
    SYS_USER |o--o{ MALL_SEARCH_LOG : "SET NULL"

    SYS_USER ||--o{ MALL_CART : "RESTRICT"
    MALL_CART ||--o{ MALL_CART_ITEM : "CASCADE"
    MALL_SKU ||--o{ MALL_CART_ITEM : "RESTRICT"
    SYS_USER ||--o{ MALL_ORDER : "RESTRICT"
    MALL_ORDER ||--|| MALL_ORDER_ADDRESS : "CASCADE"
    MALL_ORDER ||--|{ MALL_ORDER_ITEM : "RESTRICT"
    MALL_PRODUCT ||--o{ MALL_ORDER_ITEM : "RESTRICT"
    MALL_SKU ||--o{ MALL_ORDER_ITEM : "RESTRICT"
    MALL_ORDER ||--o{ MALL_ORDER_STATUS_LOG : "RESTRICT"
    SYS_USER |o--o{ MALL_ORDER_STATUS_LOG : "actor SET NULL"
    MALL_ORDER ||--o{ MALL_PAYMENT : "RESTRICT"

    MALL_WAREHOUSE ||--o{ MALL_INVENTORY : "RESTRICT"
    MALL_SKU ||--o{ MALL_INVENTORY : "RESTRICT"
    MALL_WAREHOUSE ||--o{ MALL_INVENTORY_LOG : "RESTRICT"
    MALL_SKU ||--o{ MALL_INVENTORY_LOG : "RESTRICT"
    MALL_ORDER |o--o{ MALL_INVENTORY_LOG : "SET NULL"
    SYS_USER |o--o{ MALL_INVENTORY_LOG : "actor SET NULL"
    MALL_ORDER ||--o{ MALL_SHIPMENT : "RESTRICT"
    MALL_WAREHOUSE ||--o{ MALL_SHIPMENT : "RESTRICT"
    MALL_SHIPMENT ||--|{ MALL_SHIPMENT_ITEM : "CASCADE"
    MALL_ORDER_ITEM ||--o{ MALL_SHIPMENT_ITEM : "RESTRICT"
    MALL_SHIPMENT ||--o{ MALL_SHIPMENT_EVENT : "RESTRICT"
    MALL_ORDER ||--o{ MALL_ORDER_EXCEPTION : "RESTRICT"
    SYS_USER |o--o{ MALL_ORDER_EXCEPTION : "owner SET NULL"
    MALL_ORDER ||--o{ MALL_AFTER_SALE : "RESTRICT"
    SYS_USER ||--o{ MALL_AFTER_SALE : "user RESTRICT / reviewer SET NULL"
    MALL_AFTER_SALE ||--|{ MALL_AFTER_SALE_ITEM : "CASCADE"
    MALL_ORDER_ITEM ||--o{ MALL_AFTER_SALE_ITEM : "RESTRICT"
    MALL_AFTER_SALE ||--o{ MALL_AFTER_SALE_ATTACHMENT : "CASCADE"
    SYS_FILE_OBJECT ||--o{ MALL_AFTER_SALE_ATTACHMENT : "RESTRICT"
    MALL_AFTER_SALE ||--o{ MALL_AFTER_SALE_EVENT : "RESTRICT"
    SYS_USER |o--o{ MALL_AFTER_SALE_EVENT : "actor SET NULL"
    MALL_ORDER_ITEM ||--o| MALL_PRODUCT_REVIEW : "RESTRICT"
    MALL_PRODUCT ||--o{ MALL_PRODUCT_REVIEW : "RESTRICT"
    MALL_SKU ||--o{ MALL_PRODUCT_REVIEW : "RESTRICT"
    SYS_USER ||--o{ MALL_PRODUCT_REVIEW : "reviewer RESTRICT / replier SET NULL"
    MALL_PRODUCT_REVIEW ||--o{ MALL_REVIEW_MEDIA : "CASCADE"
    SYS_FILE_OBJECT ||--o{ MALL_REVIEW_MEDIA : "RESTRICT"

    MALL_PRODUCT |o--o{ AI_KNOWLEDGE_SOURCE : "SET NULL"
    SYS_USER ||--o{ AI_MODEL_PROFILE : "creator RESTRICT"
    SYS_USER ||--o{ AI_PROMPT_TEMPLATE : "creator RESTRICT"
    SYS_USER ||--o{ AI_PROMPT_VERSION : "creator RESTRICT / approver SET NULL"
    SYS_USER ||--o{ AI_MCP_TOOL : "creator RESTRICT"
    SYS_USER ||--o{ AI_MCP_TOOL_VERSION : "creator RESTRICT"
    SYS_USER ||--o{ AI_MCP_TOOL_ROLE : "granter RESTRICT"
    SYS_USER ||--o{ AI_KNOWLEDGE_SOURCE : "creator RESTRICT"
    SYS_USER |o--o{ AI_KNOWLEDGE_VERSION : "publisher SET NULL"
    SYS_USER ||--o{ AI_FAQ : "creator RESTRICT"
    SYS_USER ||--o{ AI_FAQ_VERSION : "creator RESTRICT / approver SET NULL"
    SYS_USER |o--o{ CS_TICKET_EVENT : "actor SET NULL"
    AI_KNOWLEDGE_SOURCE ||--|{ AI_KNOWLEDGE_VERSION : "RESTRICT"
    SYS_FILE_OBJECT |o--o{ AI_KNOWLEDGE_VERSION : "optional file RESTRICT"
    AI_MODEL_PROFILE |o--o{ AI_KNOWLEDGE_VERSION : "SET NULL"
    AI_KNOWLEDGE_VERSION ||--o{ AI_KNOWLEDGE_CHUNK : "RESTRICT"
    AI_KNOWLEDGE_SOURCE ||--o{ AI_KNOWLEDGE_CHUNK : "RESTRICT"
    MALL_PRODUCT |o--o{ AI_FAQ : "SET NULL"
    AI_FAQ ||--|{ AI_FAQ_VERSION : "RESTRICT"
    AI_KNOWLEDGE_VERSION |o--o{ AI_FAQ_VERSION : "SET NULL"

    SYS_USER |o--o{ AI_CHAT_SESSION : "SET NULL"
    MALL_PRODUCT |o--o{ AI_CHAT_SESSION : "SET NULL"
    AI_CHAT_SESSION ||--|{ AI_CHAT_MESSAGE : "CASCADE"
    SYS_USER |o--o{ AI_CHAT_MESSAGE : "sender SET NULL"
    AI_CHAT_MESSAGE ||--o{ AI_MESSAGE_CITATION : "CASCADE"
    AI_KNOWLEDGE_SOURCE |o--o{ AI_MESSAGE_CITATION : "SET NULL"
    AI_KNOWLEDGE_VERSION |o--o{ AI_MESSAGE_CITATION : "SET NULL"
    AI_KNOWLEDGE_CHUNK |o--o{ AI_MESSAGE_CITATION : "SET NULL"
    MALL_PRODUCT |o--o{ AI_MESSAGE_CITATION : "SET NULL"
    AI_CHAT_MESSAGE ||--o| AI_MESSAGE_FEEDBACK : "CASCADE"
    SYS_USER |o--o{ AI_MESSAGE_FEEDBACK : "SET NULL"
    AI_CHAT_SESSION |o--o{ AI_TRACE : "SET NULL"
    SYS_USER |o--o{ AI_TRACE : "SET NULL"
    AI_CHAT_MESSAGE |o--o{ AI_TRACE : "message SET NULL"
    AI_MODEL_PROFILE |o--o{ AI_TRACE : "model SET NULL"
    AI_PROMPT_VERSION |o--o{ AI_TRACE : "SET NULL"
    AI_TRACE ||--o{ AI_RETRIEVAL_HIT : "CASCADE"
    AI_KNOWLEDGE_CHUNK |o--o{ AI_RETRIEVAL_HIT : "SET NULL"
    AI_KNOWLEDGE_SOURCE |o--o{ AI_RETRIEVAL_HIT : "SET NULL"
    MALL_PRODUCT |o--o{ AI_RETRIEVAL_HIT : "SET NULL"

    AI_PROMPT_TEMPLATE ||--|{ AI_PROMPT_VERSION : "RESTRICT"
    AI_MCP_TOOL ||--|{ AI_MCP_TOOL_VERSION : "RESTRICT"
    AI_MCP_TOOL ||--o{ AI_MCP_TOOL_ROLE : "CASCADE"
    SYS_ROLE ||--o{ AI_MCP_TOOL_ROLE : "CASCADE"
    AI_TRACE |o--o{ AI_MCP_CALL : "SET NULL"
    AI_MCP_TOOL ||--o{ AI_MCP_CALL : "RESTRICT"
    AI_MCP_TOOL_VERSION ||--o{ AI_MCP_CALL : "RESTRICT"
    SYS_USER |o--o{ AI_MCP_CALL : "caller SET NULL"

    AI_CHAT_SESSION ||--o{ CS_TICKET : "RESTRICT"
    MALL_ORDER |o--o{ CS_TICKET : "SET NULL"
    SYS_USER |o--o{ CS_TICKET : "user/agent SET NULL"
    CS_TICKET ||--o{ CS_TICKET_EVENT : "RESTRICT"
    AI_CHAT_MESSAGE |o--o{ CS_TICKET_EVENT : "reply SET NULL"
    AI_TRACE ||--o{ AI_QUALITY_ISSUE : "RESTRICT"
    AI_MESSAGE_FEEDBACK |o--o| AI_QUALITY_ISSUE : "SET NULL"
    AI_KNOWLEDGE_SOURCE |o--o{ AI_QUALITY_ISSUE : "SET NULL"
    SYS_USER |o--o{ AI_QUALITY_ISSUE : "assignee SET NULL"

    AI_EVAL_DATASET ||--|{ AI_EVAL_CASE : "CASCADE"
    SYS_USER ||--o{ AI_EVAL_DATASET : "creator RESTRICT"
    MALL_PRODUCT |o--o{ AI_EVAL_CASE : "SET NULL"
    AI_EVAL_CASE ||--o{ AI_EVAL_CASE_SOURCE : "CASCADE"
    AI_KNOWLEDGE_SOURCE ||--o{ AI_EVAL_CASE_SOURCE : "RESTRICT"
    AI_EVAL_DATASET ||--o{ AI_EVAL_RUN : "RESTRICT"
    SYS_USER ||--o{ AI_EVAL_RUN : "requester RESTRICT"
    AI_MODEL_PROFILE ||--o{ AI_EVAL_RUN : "RESTRICT"
    AI_PROMPT_VERSION ||--o{ AI_EVAL_RUN : "RESTRICT"
    AI_EVAL_RUN ||--|{ AI_EVAL_RESULT : "CASCADE"
    AI_EVAL_CASE ||--o{ AI_EVAL_RESULT : "RESTRICT"
    AI_TRACE |o--o{ AI_EVAL_RESULT : "SET NULL"

    OPS_OUTBOX_EVENT |o--o{ OPS_INDEX_JOB : "SET NULL"
    MALL_PRODUCT |o--o{ OPS_INDEX_JOB : "SET NULL"
    AI_KNOWLEDGE_VERSION |o--o{ OPS_INDEX_JOB : "SET NULL"
    SYS_USER |o--o{ OPS_INDEX_JOB : "requester SET NULL"
    SYS_USER ||--o{ OPS_MAINTENANCE_JOB : "requester RESTRICT"
    SYS_FILE_OBJECT |o--o{ OPS_MAINTENANCE_JOB : "result SET NULL"
    SYS_USER |o--o{ OPS_ALERT_EVENT : "ack SET NULL"

    SYS_DICT_TYPE {
        BIGINT id PK
    }
    SYS_DICT_ITEM {
        BIGINT id PK
        BIGINT dict_type_id FK
    }
    SYS_USER {
        BIGINT id PK
        BIGINT avatar_file_id FK
    }
    SYS_ROLE {
        BIGINT id PK
    }
    SYS_PERMISSION {
        BIGINT id PK
    }
    SYS_USER_ROLE {
        BIGINT user_id PK,FK
        BIGINT role_id PK,FK
        BIGINT assigned_by FK
    }
    SYS_ROLE_PERMISSION {
        BIGINT role_id PK,FK
        BIGINT permission_id PK,FK
    }
    SYS_AUTH_SESSION {
        BIGINT id PK
        BIGINT user_id FK
    }
    SYS_USER_ADDRESS {
        BIGINT id PK
        BIGINT user_id FK
    }
    SYS_FILE_OBJECT {
        BIGINT id PK
        BIGINT created_by FK
    }
    SYS_USER_WAREHOUSE {
        BIGINT user_id PK,FK
        BIGINT warehouse_id PK,FK
        BIGINT assigned_by FK
    }
    SYS_CONFIG {
        BIGINT id PK
        BIGINT created_by FK
    }
    SYS_AUDIT_LOG {
        BIGINT id PK
        BIGINT actor_user_id FK
    }
    MALL_CATEGORY {
        BIGINT id PK
        BIGINT parent_id FK
    }
    MALL_BRAND {
        BIGINT id PK
        BIGINT logo_file_id FK
    }
    MALL_ATTRIBUTE {
        BIGINT id PK
    }
    MALL_CATEGORY_ATTRIBUTE {
        BIGINT category_id PK,FK
        BIGINT attribute_id PK,FK
    }
    MALL_PRODUCT {
        BIGINT id PK
        BIGINT category_id FK
        BIGINT brand_id FK
        BIGINT created_by FK
        BIGINT updated_by FK
    }
    MALL_PRODUCT_ATTRIBUTE {
        BIGINT id PK
        BIGINT product_id FK
        BIGINT attribute_id FK
    }
    MALL_SKU {
        BIGINT id PK
        BIGINT product_id FK
    }
    MALL_SKU_SPEC {
        BIGINT sku_id PK,FK
        BIGINT attribute_id PK,FK
    }
    MALL_PRODUCT_MEDIA {
        BIGINT id PK
        BIGINT product_id FK
        BIGINT file_id FK
    }
    MALL_PRODUCT_PROMOTION {
        BIGINT id PK
        BIGINT product_id FK
    }
    MALL_SEARCH_TERM {
        BIGINT id PK
        BIGINT created_by FK
    }
    MALL_SEARCH_LOG {
        BIGINT id PK
        BIGINT user_id FK
    }
    MALL_CART {
        BIGINT id PK
        BIGINT user_id FK
    }
    MALL_CART_ITEM {
        BIGINT id PK
        BIGINT cart_id FK
        BIGINT sku_id FK
    }
    MALL_ORDER {
        BIGINT id PK
        BIGINT user_id FK
    }
    MALL_ORDER_ADDRESS {
        BIGINT id PK
        BIGINT order_id FK,UK
    }
    MALL_ORDER_ITEM {
        BIGINT id PK
        BIGINT order_id FK
        BIGINT product_id FK
        BIGINT sku_id FK
    }
    MALL_ORDER_STATUS_LOG {
        BIGINT id PK
        BIGINT order_id FK
        BIGINT actor_user_id FK
    }
    MALL_PAYMENT {
        BIGINT id PK
        BIGINT order_id FK
    }
    MALL_WAREHOUSE {
        BIGINT id PK
    }
    MALL_INVENTORY {
        BIGINT id PK
        BIGINT warehouse_id FK
        BIGINT sku_id FK
    }
    MALL_INVENTORY_LOG {
        BIGINT id PK
        BIGINT warehouse_id FK
        BIGINT sku_id FK
        BIGINT order_id FK
        BIGINT actor_user_id FK
    }
    MALL_SHIPMENT {
        BIGINT id PK
        BIGINT order_id FK
        BIGINT warehouse_id FK
    }
    MALL_SHIPMENT_ITEM {
        BIGINT shipment_id PK,FK
        BIGINT order_item_id PK,FK
    }
    MALL_SHIPMENT_EVENT {
        BIGINT id PK
        BIGINT shipment_id FK
    }
    MALL_ORDER_EXCEPTION {
        BIGINT id PK
        BIGINT order_id FK
        BIGINT owner_user_id FK
    }
    MALL_AFTER_SALE {
        BIGINT id PK
        BIGINT order_id FK
        BIGINT user_id FK
        BIGINT reviewed_by FK
    }
    MALL_AFTER_SALE_ITEM {
        BIGINT after_sale_id PK,FK
        BIGINT order_item_id PK,FK
    }
    MALL_AFTER_SALE_ATTACHMENT {
        BIGINT id PK
        BIGINT after_sale_id FK
        BIGINT file_id FK
    }
    MALL_AFTER_SALE_EVENT {
        BIGINT id PK
        BIGINT after_sale_id FK
        BIGINT actor_user_id FK
    }
    MALL_PRODUCT_REVIEW {
        BIGINT id PK
        BIGINT product_id FK
        BIGINT sku_id FK
        BIGINT order_item_id FK,UK
        BIGINT user_id FK
        BIGINT replied_by FK
    }
    MALL_REVIEW_MEDIA {
        BIGINT id PK
        BIGINT review_id FK
        BIGINT file_id FK
    }
    AI_KNOWLEDGE_SOURCE {
        BIGINT id PK
        BIGINT product_id FK
        BIGINT created_by FK
    }
    AI_KNOWLEDGE_VERSION {
        BIGINT id PK
        BIGINT source_id FK
        BIGINT file_id FK
        BIGINT embedding_model_profile_id FK
        BIGINT published_by FK
    }
    AI_KNOWLEDGE_CHUNK {
        BIGINT id PK
        BIGINT source_id FK
        BIGINT knowledge_version_id FK
    }
    AI_FAQ {
        BIGINT id PK
        BIGINT product_id FK
        BIGINT created_by FK
    }
    AI_FAQ_VERSION {
        BIGINT id PK
        BIGINT faq_id FK
        BIGINT knowledge_version_id FK
        BIGINT created_by FK
        BIGINT approved_by FK
    }
    AI_CHAT_SESSION {
        BIGINT id PK
        BIGINT user_id FK
        BIGINT product_id FK
    }
    AI_CHAT_MESSAGE {
        BIGINT id PK
        BIGINT session_id FK
        BIGINT sender_user_id FK
    }
    AI_MESSAGE_CITATION {
        BIGINT id PK
        BIGINT message_id FK
        BIGINT source_id FK
        BIGINT knowledge_version_id FK
        BIGINT chunk_id FK
        BIGINT product_id FK
    }
    AI_MESSAGE_FEEDBACK {
        BIGINT id PK
        BIGINT message_id FK,UK
        BIGINT user_id FK
    }
    AI_TRACE {
        BIGINT id PK
        BIGINT session_id FK
        BIGINT user_id FK
        BIGINT user_message_id FK
        BIGINT assistant_message_id FK
        BIGINT chat_model_profile_id FK
        BIGINT embedding_model_profile_id FK
        BIGINT prompt_version_id FK
    }
    AI_RETRIEVAL_HIT {
        BIGINT id PK
        BIGINT trace_pk FK
        BIGINT chunk_id FK
        BIGINT source_id FK
        BIGINT product_id FK
    }
    AI_MODEL_PROFILE {
        BIGINT id PK
        BIGINT created_by FK
    }
    AI_PROMPT_TEMPLATE {
        BIGINT id PK
        BIGINT created_by FK
    }
    AI_PROMPT_VERSION {
        BIGINT id PK
        BIGINT template_id FK
        BIGINT created_by FK
        BIGINT approved_by FK
    }
    AI_MCP_TOOL {
        BIGINT id PK
        BIGINT created_by FK
    }
    AI_MCP_TOOL_VERSION {
        BIGINT id PK
        BIGINT tool_id FK
        BIGINT created_by FK
    }
    AI_MCP_TOOL_ROLE {
        BIGINT tool_id PK,FK
        BIGINT role_id PK,FK
        BIGINT granted_by FK
    }
    AI_MCP_CALL {
        BIGINT id PK
        BIGINT trace_pk FK
        BIGINT tool_id FK
        BIGINT tool_version_id FK
        BIGINT caller_user_id FK
    }
    CS_TICKET {
        BIGINT id PK
        BIGINT session_id FK
        BIGINT order_id FK
        BIGINT user_id FK
        BIGINT assignee_id FK
    }
    CS_TICKET_EVENT {
        BIGINT id PK
        BIGINT ticket_id FK
        BIGINT actor_user_id FK
        BIGINT message_id FK
    }
    AI_QUALITY_ISSUE {
        BIGINT id PK
        BIGINT trace_pk FK
        BIGINT feedback_id FK
        BIGINT source_id FK
        BIGINT assigned_to FK
    }
    AI_EVAL_DATASET {
        BIGINT id PK
        BIGINT created_by FK
    }
    AI_EVAL_CASE {
        BIGINT id PK
        BIGINT dataset_id FK
        BIGINT product_id FK
    }
    AI_EVAL_CASE_SOURCE {
        BIGINT case_id PK,FK
        BIGINT source_id PK,FK
    }
    AI_EVAL_RUN {
        BIGINT id PK
        BIGINT dataset_id FK
        BIGINT chat_model_profile_id FK
        BIGINT embedding_model_profile_id FK
        BIGINT prompt_version_id FK
        BIGINT requested_by FK
    }
    AI_EVAL_RESULT {
        BIGINT id PK
        BIGINT run_id FK
        BIGINT case_id FK
        BIGINT trace_pk FK
    }
    OPS_OUTBOX_EVENT {
        BIGINT id PK
    }
    OPS_INDEX_JOB {
        BIGINT id PK
        BIGINT product_id FK
        BIGINT knowledge_version_id FK
        BIGINT outbox_event_id FK
        BIGINT requested_by FK
    }
    OPS_MAINTENANCE_JOB {
        BIGINT id PK
        BIGINT requested_by FK
        BIGINT result_file_id FK
    }
    OPS_ALERT_EVENT {
        BIGINT id PK
        BIGINT acknowledged_by FK
    }
```

## 5. 数据完整性与逐表业务规则

### 5.1 全局完整性规则

1. **实体完整性**：所有表必须有主键；外部可见实体另设不可猜测业务编号或 ULID。业务代码不得以名称、手机号、SKU 标题等可变自然键建立关联。
2. **引用完整性**：外键全部显式声明。多态目标仅限 Outbox 的 `aggregate_type + aggregate_id`，它由事件生产服务校验，不扩大到普通业务表。
3. **域完整性**：金额、数量、评分、百分比、布尔值和状态均有 `CHECK`；应用层校验不能替代数据库约束。
4. **状态完整性**：订单、支付、商品、知识、任务、工单和售后状态只能通过领域服务推进，并在同一事务追加状态/审计记录。
5. **快照完整性**：订单地址和订单项保存成交时快照，商品、SKU、媒体和用户地址后续变化不得更新历史快照。
6. **幂等完整性**：建单、支付、库存、Outbox 和索引任务各自使用唯一幂等键；建单和支付同时比较请求摘要，同键同摘要返回原结果，同键异摘要返回 409，不重复扣减。
7. **敏感数据完整性**：应用在写入前完成加密和标准化哈希；数据库、日志、ES 和 MCP 审计均不得出现 JWT、密码、完整手机号或完整地址明文。
8. **追加写完整性**：`sys_audit_log`、`mall_inventory_log`、各状态/事件表和 `ai_mcp_call` 不提供业务 UPDATE/DELETE Mapper；数据库账号可分离只追加权限。

### 5.2 逐表约束与实现责任

| 表 | 数据库层约束 | 领域事务/业务规则 |
|---|---|---|
| `sys_dict_type` | 类型代码唯一、启停状态检查 | 被核心状态使用的类型只能停用，不物理删除。 |
| `sys_dict_item` | 类型内代码唯一、FK 级联 | 字典项停用不改变历史业务状态。 |
| `sys_user` | 用户名/手机号哈希唯一、账号状态与失败次数检查 | 密码 BCrypt；连续失败触发临时锁定；不能停用最后一个管理员；注销先禁止新交易再脱敏。 |
| `sys_role` | 角色代码唯一、系统标识 | 内置角色不可删除；角色修改即时使权限缓存失效。 |
| `sys_permission` | 权限代码唯一 | 权限点由代码基线维护，不允许后台随意创建越权动作。 |
| `sys_user_role` | 用户角色组合唯一 | 分配/撤销写审计；管理员角色撤销执行最后管理员检查。 |
| `sys_role_permission` | 角色权限组合唯一 | 修改后清除 RBAC 缓存并写审计。 |
| `sys_auth_session` | 令牌哈希唯一、令牌族/状态/时间联合索引 | 同一令牌族保留轮换前后多条记录；发现旧令牌重放时撤销整个族，退出/改密批量撤销。 |
| `sys_user_address` | 默认地址条件唯一、用户 FK | 默认地址切换在事务中完成；删除为软删除。 |
| `sys_file_object` | 对象键唯一、业务类型/状态检查、大小正数、哈希索引 | MinIO 成功写入后才能置 ACTIVE；被引用对象不可物理删。 |
| `sys_user_warehouse` | 用户仓库组合主键 | API 查询按当前用户授权仓库过滤。 |
| `sys_config` | 配置键版本唯一、活动版本条件唯一、密文/明文互斥 | 激活新版本与停用旧版本同事务；密钥不回显。 |
| `sys_audit_log` | 只追加、trace/目标/操作者索引 | 所有后台写、权限变更、状态流转、MCP 调用关联 traceId。 |
| `mall_category` | 分类代码唯一、自 FK、层级范围 | 服务层检查无环；有子类/商品时不得删除。 |
| `mall_brand` | 品牌代码唯一 | 被商品引用时只停用。 |
| `mall_attribute` | 属性代码唯一、值类型检查 | 已参与 SKU 的属性禁止改变值类型。 |
| `mall_category_attribute` | 分类属性复合主键 | 必填属性在商品提交审核时校验。 |
| `mall_product` | 商品号唯一、状态/版本检查 | 缺分类、主图、可售 SKU 不得 ON_SALE；写入 Outbox，禁止直接写 ES。 |
| `mall_product_attribute` | 商品/属性索引、至少一个值非空 | 值类型必须匹配属性定义。 |
| `mall_sku` | SKU 编码、条码、规格哈希唯一；价格非负 | 商品内规格组合不得重复；已交易 SKU 仅可停用。 |
| `mall_sku_spec` | SKU/属性复合主键 | 属性必须属于商品分类的 SKU 属性集合。 |
| `mall_product_media` | 商品文件唯一、主图条件唯一 | 上架前必须存在一个 ACTIVE 主图对象。 |
| `mall_product_promotion` | 活动代码唯一、起止时间检查 | 仅展示；结算价仍实时读取 SKU/受控服务。 |
| `mall_search_term` | 原词和类型唯一 | 词典发布触发分析配置/索引任务，不直接修改 ES 历史订单数据。 |
| `mall_search_log` | trace 和查询索引 | 输入先脱敏；不记录完整个人问题；按保留策略归档。 |
| `mall_cart` | 活动购物车条件唯一、乐观锁 | 登录合并在事务中执行，结账成功后转 CHECKED_OUT。 |
| `mall_cart_item` | 购物车/SKU 唯一、数量 1-99 | 读取时重新校验 SKU、价格和库存，表内不作为成交价。 |
| `mall_order` | 订单号及用户幂等键唯一、金额公式/状态检查 | 建单事务重算金额、锁定库存并写 Outbox；客户端金额不可信。 |
| `mall_order_address` | 订单 ID 唯一 | 建单后不可修改；所有 PII 为密文快照。 |
| `mall_order_item` | 数量金额检查、发货/售后量上限 | 建单后核心快照不可修改，仅受控累计发货/售后数量。 |
| `mall_order_status_log` | 订单时间索引、只追加 | 合法与被拒流转均可记录；主订单和轨迹同事务。 |
| `mall_payment` | 支付号、幂等键、渠道号唯一；成功订单条件唯一；金额/状态检查 | 当前仅模拟支付；锁定订单后推进，重复回调不重复更新。 |
| `mall_warehouse` | 仓库代码唯一 | 有库存/发货记录时只停用。 |
| `mall_inventory` | 仓库/SKU 唯一；可售量生成；预占不超过现存 | 按 SKU 固定顺序锁行或带条件乐观更新，禁止负库存。 |
| `mall_inventory_log` | 幂等键唯一、前后量/变化量检查、只追加 | 与库存行更新同事务；人工调整必须含原因、操作者和 traceId。 |
| `mall_shipment` | 发货单号/物流号唯一、状态检查 | 仅 PAID/PICKING 可发货；发货事务扣减现存与预占并推进订单。 |
| `mall_shipment_item` | 发货单/订单项复合主键、数量正数 | 累计发货量不得超过订单项数量。 |
| `mall_shipment_event` | 时间序列索引、只追加 | 外部 Mock 事件先做 Schema、顺序和重复校验。 |
| `mall_order_exception` | 类型/严重度/状态检查 | 解决异常必须写说明；暂停自动履约时与订单协调。 |
| `mall_after_sale` | 售后号唯一、金额/状态检查 | 校验完成时间窗、订单归属和可售后数量；不调用真实退款。 |
| `mall_after_sale_item` | 售后/订单项复合主键 | 总售后数量不得超过购买数量。 |
| `mall_after_sale_attachment` | 售后/文件唯一 | 仅允许图片白名单、大小限制和私有桶。 |
| `mall_after_sale_event` | 时间序列索引、只追加 | 审核、退回、模拟入库和关闭均追加事件。 |
| `mall_product_review` | 订单项唯一、评分 1-5 | P2；仅已完成且属于当前用户的订单项可评价。 |
| `mall_review_media` | 评价/文件唯一 | P2；评价删除只隐藏正文，审核和文件审计仍保留。 |
| `ai_knowledge_source` | 来源代码唯一、商品可空 | 逻辑来源只停用；版本和历史引用继续保留。 |
| `ai_knowledge_version` | 来源内版本/哈希唯一、活动版本条件唯一 | 文件型来源必须关联 ACTIVE 文件；手工 FAQ 可无文件；ACTIVE 切换与旧版 DISABLED 同事务。 |
| `ai_knowledge_chunk` | 版本内序号及 ES 文档 ID 唯一 | 只登记元数据；ES 写成功后置 INDEXED，向量维度在写 ES 前校验。 |
| `ai_faq` | FAQ 代码唯一 | 主体只管理归属，实际问答内容必须版本化。 |
| `ai_faq_version` | FAQ 版本及活动版本唯一 | 审核发布后生成/关联知识版本并触发索引任务。 |
| `ai_chat_session` | 会话号唯一、用户或游客标识存在 | ownerId 校验；客服接管置 `ai_paused=1`；90 天保留。 |
| `ai_chat_message` | 会话内顺序唯一、发送者/状态检查 | SSE 开始为 STREAMING，正常结束 COMPLETED，断线取消为 CANCELLED。 |
| `ai_message_citation` | 回答内引用序号唯一 | 引用必须来自本次检索候选；保存短证据和来源版本快照。 |
| `ai_message_feedback` | 每条回答唯一反馈、用户/游客归属、评分 ±1、原因代码检查 | 校验会话归属；内容脱敏后才能进入质量闭环。 |
| `ai_trace` | traceId 唯一、状态/路由检查、耗时非负 | 记录检索、工具、首 token、生成和降级，不保存完整 Prompt/PII。 |
| `ai_retrieval_hit` | 追踪/检索器/排名唯一 | BM25、kNN、RRF 分路保存；向量原值不得落库。 |
| `ai_model_profile` | 档案代码唯一、能力检查 | Embedding 档案必须 `dims=1024`；敏感端点引用配置键。 |
| `ai_prompt_template` | 模板代码唯一 | 模板主体停用不影响历史 trace。 |
| `ai_prompt_version` | 模板版本及活动版本唯一、变量 Schema 必填 | 激活前执行黄金集回归；历史版本不可覆盖。 |
| `ai_mcp_tool` | 工具代码唯一、`readonly_flag=1` | 首期只允许三个固定工具，不开放 SQL/Shell/任意 URL。 |
| `ai_mcp_tool_version` | 工具版本及活动版本唯一、超时不超过 3 秒 | Schema/脱敏规则变更需审核；实时结果必须含来源和时间戳。 |
| `ai_mcp_tool_role` | 工具/角色复合主键 | 工具调用还须检查对象归属，角色白名单不是唯一授权条件。 |
| `ai_mcp_call` | 状态检查、工具和时间索引、只追加 | 参数/结果只保存哈希和脱敏摘要；超时/拒绝也记录。 |
| `cs_ticket` | 工单号、活动会话条件唯一、乐观锁 | 原子接管防两名客服抢单；接管期间 AI 暂停。 |
| `cs_ticket_event` | 工单/操作人/可选消息外键、事件类型检查、时间线只追加 | 回复正文写同一 `ai_chat_message` 时间线，事件表只记操作摘要。 |
| `ai_quality_issue` | 分类/状态检查 | 必须关联 trace；解决后可关联知识/Prompt/工具改进证据。 |
| `ai_eval_dataset` | 数据集代码/版本唯一、活动版本条件唯一 | 用户隐私原文不得进入黄金集；评测运行始终引用具体不可变版本。 |
| `ai_eval_case` | 数据集内 case 哈希唯一 | requiresMcp、期望拒答和商品过滤均为固定基线。 |
| `ai_eval_case_source` | 用例/来源复合主键 | ACTIVE 来源变化不改历史用例；运行时记录具体索引版本。 |
| `ai_eval_run` | 运行号唯一、模型/Prompt/索引版本外键 | 运行启动后配置冻结，结束时一次写入聚合指标。 |
| `ai_eval_result` | 每批每题唯一、指标 0-1 | 单题失败不终止整批；保留错误码和对应 trace。 |
| `ops_outbox_event` | 事件 ID 与聚合版本事件唯一、聚合/事件类型和状态检查 | 与业务事务同提交；消费者基于状态和 nextAttempt 抢占。 |
| `ops_index_job` | 任务号及幂等摘要唯一、任务目标/阶段/状态检查、重试索引、进度范围 | 同目标同版本幂等；失败从最近阶段重试。 |
| `ops_maintenance_job` | 任务号唯一、二次确认摘要 | 恢复/全量重建必须二次确认并写审计。 |
| `ops_alert_event` | 严重度/状态/组件检查 | 告警触发、确认、关闭都保留时间；高风险告警关联 traceId。 |

## 6. 高频查询与索引策略

### 6.1 索引设计原则

- 联合索引按“等值条件 → 范围/排序条件 → 稳定分页 ID”排列；避免只给低选择性的 `status` 单独建索引。
- 后台深分页使用 `(created_at,id)` 游标方式；公开 API 的 `page/size` 仅允许浅分页，最大 `size=100`。
- 商品全文、中文分词、同义词、语义向量与聚合筛选在 Elasticsearch 完成，不在 MySQL 增加大文本 FULLTEXT 索引。
- 索引必须服务已定义查询；不为每个外键机械重复建索引。MySQL 外键列若不是已有联合索引左前缀，则补充索引。
- 写密集的库存、Outbox、日志表控制索引数量，防止每次事务维护过多二级索引。

### 6.2 查询到索引映射

| 场景 | 主要条件/排序 | 使用索引或读模型 | 设计理由 |
|---|---|---|---|
| 用户名登录 | `username=?` | `sys_user.uk_username` | 单行唯一查找。 |
| 手机号登录 | `mobile_hash=?` | `sys_user.uk_mobile_hash` | 密文不可搜索，使用 HMAC 精确匹配。 |
| 列出用户角色 | `user_id=?` 联表角色 | `sys_user_role(user_id,role_id)` | 复合唯一键覆盖查询。 |
| 按角色查成员 | `role_id=?` | `sys_user_role(role_id,user_id)` | 反向权限管理。 |
| 校验刷新令牌 | `refresh_token_hash=?` | 唯一索引 | 不扫描会话；明文不入库。 |
| 清理过期会话 | `status IN (...) AND expires_at<?` | `(status,expires_at,id)` | 批量游标清理。 |
| 地址列表 | `user_id=? AND deleted_at IS NULL` | `(user_id,deleted_at,id)` | ownerId 隔离。 |
| 分类树 | `parent_id=? AND status='ENABLED' ORDER BY sort_order` | `(parent_id,status,sort_order,id)` | 逐层树查询。 |
| 后台商品列表 | 分类/状态/更新时间 | `(category_id,status,id)`、`(status,updated_at,id)` | 支持运营筛选和增量同步。 |
| SKU 列表 | `product_id=? AND status='ENABLED'` | `(product_id,status,id)` | 商品详情装配。 |
| 商品公开搜索 | 关键词、品牌、分类、价格、库存、相关度 | ES `product_read` | BM25+kNN+RRF 及聚合过滤，禁止 MySQL 全表扫描。 |
| 搜索联想 | 前缀/热门词 | ES completion 或 Redis ZSET | `mall_search_log` 仅用于离线统计。 |
| 活动购物车 | `user_id=? AND status='ACTIVE'` | `(user_id,status)` + 条件唯一键 | 每人仅一个活动购物车。 |
| 购物车项 | `cart_id=?` | `UQ(cart_id,sku_id)`、`(cart_id,selected)` | CRUD 和选中结算。 |
| 创建订单幂等 | `user_id=? AND idempotency_key=?` | 唯一索引 | 比较 `request_hash`；同请求返回原订单，不同请求返回 409。 |
| 用户订单列表 | `user_id=? AND status=? ORDER BY created_at DESC,id DESC` | `(user_id,status,created_at,id)` | 本人订单筛选和游标分页。 |
| 后台待履约队列 | `status IN ('PAID','PICKING') ORDER BY created_at` | `(status,created_at,id)` | 仓储扫描。 |
| 订单号查询 | `order_no=?` | 唯一索引 | 客服/消费者精确查询。 |
| 订单详情 | `order_id=?` | 各子表以 `order_id` 为左前缀 | 订单、项、地址、支付、轨迹、发货批量装配。 |
| 支付幂等 | `idempotency_key=?` | 唯一索引 | 防重复模拟回调。 |
| 库存定位 | `warehouse_id=? AND sku_id=?` | `UQ(warehouse_id,sku_id)` | 锁定唯一库存行。 |
| 跨仓查 SKU | `sku_id=?` | `(sku_id,warehouse_id)` | 选择可履约仓库。 |
| 可售库存扫描 | `warehouse_id=? AND available_qty>0` | `(warehouse_id,available_qty,sku_id)` | 生成列可索引。 |
| 库存对账 | `sku_id=? AND created_at BETWEEN ...` | `(sku_id,created_at,id)` | 流水按时间还原。 |
| 仓库待发货 | `warehouse_id=? AND status=?` | `(warehouse_id,status,created_at,id)` | 拣货/发货队列。 |
| 物流轨迹 | `shipment_id=? ORDER BY event_time,id` | `(shipment_id,event_time,id)` | 稳定事件顺序。 |
| 用户售后列表 | `user_id=? AND status=? ORDER BY created_at` | `(user_id,status,created_at,id)` | ownerId 隔离。 |
| 履约异常队列 | `status='OPEN' AND severity=?` | `(status,severity,created_at,id)` | 客服/仓储协作。 |
| 活动知识版本 | `source_id=? AND status='ACTIVE'` | `(source_id,status)` + 条件唯一键 | 每来源一个活动版本。 |
| 文档去重 | `source_id=? AND content_hash=?` | 唯一索引 | 同一来源相同内容不重复索引。 |
| 知识分片回溯 | `knowledge_version_id=? ORDER BY chunk_no` | `UQ(knowledge_version_id,chunk_no)` | 管理后台诊断；正文仍从 ES 取。 |
| 会话历史 | `user_id=? ORDER BY last_message_at DESC,id DESC` | `(user_id,last_message_at,id)` | 90 天内历史列表。 |
| 消息时间线 | `session_id=? ORDER BY sequence_no` | `UQ(session_id,sequence_no)` | SSE、用户和客服在同一顺序。 |
| AI trace 查询 | `trace_id=?` | 唯一索引 | 串联 HTTP/ES/模型/MCP。 |
| AI 质量聚合 | `status/route/created_at` | `(status,route,created_at,id)` | 按日期和路由统计失败、降级、耗时。 |
| MCP 调用报表 | `tool_id/status/date` | `(tool_id,status,created_at,id)` | 工具成功率和超时率。 |
| 客服待接管队列 | `status/priority/created_at` | `(status,priority,created_at,id)` | 高优先级优先。 |
| 质量问题队列 | `category/status/date` | `(category,status,created_at,id)` | 召回/生成/工具问题分类。 |
| 评测结果 | `run_id=?` | `UQ(run_id,case_id)` | 一次读取批次全部逐题结果。 |
| Outbox 消费 | `status IN ('NEW','RETRY_WAIT') AND next_attempt_at<=NOW()` | `(status,next_attempt_at,id)` | `FOR UPDATE SKIP LOCKED` 批量抢占。 |
| 索引失败任务 | `status='RETRY_WAIT' AND next_retry_at<=NOW()` | `(status,next_retry_at,id)` | 定时重试。 |
| 审计检索 | trace/操作者/目标/时间 | `trace_id`、`(actor_user_id,created_at)`、`(target_type,target_id,created_at)` | 支持 SRS 的审计过滤。 |
| 活动告警 | `status='OPEN' ORDER BY severity,created_at` | `(status,severity,created_at,id)` | 管理工作台。 |

### 6.3 关键事务 SQL 策略

**库存预占**使用条件更新，不先查后改：

```sql
UPDATE mall_inventory
SET reserved_qty = reserved_qty + :quantity,
    version = version + 1
WHERE id = :inventoryId
  AND version = :oldVersion
  AND available_qty >= :quantity;
```

受影响行数为 0 表示库存不足或版本冲突。成功后必须在同一事务写 `mall_inventory_log`。多 SKU 建单按 `sku_id` 升序锁定，降低死锁概率。

**Outbox 消费**由工作线程短事务抢占：

```sql
SELECT id
FROM ops_outbox_event
WHERE status IN ('NEW', 'RETRY_WAIT')
  AND next_attempt_at <= UTC_TIMESTAMP(3)
ORDER BY next_attempt_at, id
LIMIT :batchSize
FOR UPDATE SKIP LOCKED;
```

## 7. 分区、分表与归档建议

### 7.1 当前明确不分区

当前毕业设计规模下，`mall_order`、`mall_order_item`、`mall_payment`、`mall_inventory_log` 等均不做物理分区或按月分表。原因如下：

1. MySQL 分区表要求每个唯一键包含分区键，订单号和幂等唯一键会被迫加入 `created_at`，削弱全局唯一语义。
2. InnoDB 分区与完整外键设计存在限制，订单、订单项、支付、发货和售后之间的 FK 会显著复杂化。
3. 目标规模和 20 并发远低于合理联合索引的承载能力；分表会增加事务、分页、统计和 Flyway 维护成本。

### 7.2 扩容触发阈值

| 对象 | 先做措施 | 重新评估分区/拆分阈值 |
|---|---|---|
| `mall_order` | 检查慢 SQL、游标分页、冷热归档、只读副本 | 单表约 1000 万行或核心索引超过可用内存的 25%-30% |
| `mall_order_item` | 随订单按时间归档 | 约 5000 万行 |
| `mall_inventory_log` | 将 180 天前数据归档到历史库/Parquet | 约 5000 万行或每日百万级写入 |
| `sys_audit_log`、`mall_search_log`、`ai_trace`、`ai_mcp_call` | 按月导出对象存储并保留查询摘要 | 单表约 3000-5000 万行，或清理窗口超过 30 分钟 |
| ES `knowledge_chunk` | ILM/rollover、新版本索引+别名切换 | 单索引达到约 3000 万分片或分片超过 30-50GB |

若未来确需订单分区，应先设计包含时间的复合主键与全链路路由键，或按用户/订单号哈希分库；不能在当前表上临时增加 `PARTITION BY MONTH(created_at)`。日志类表更适合月度归档而不是“每天创建一张表”。

### 7.3 数据保留

| 数据 | 在线保留 | 到期处理 |
|---|---|---|
| 订单、支付、库存流水、履约、管理员审计 | 毕设环境至少 180 天 | 只读归档；不直接物理删除交易链。 |
| AI 会话和消息正文 | 默认 90 天 | 用户删除后前台不可见；到期清正文/PII，保留匿名指标与 trace 摘要。 |
| MCP 参数与结果摘要 | 180 天以内 | 删除脱敏 JSON，只保留工具、状态、耗时、时间等指标。 |
| 知识文件版本 | 按版本持续保留 | DISABLED 版本不参与新检索，但历史 citation 仍可定位。 |
| 搜索日志 | 建议 90 天 | 聚合热门词后删除或归档明细。 |
| Redis 键 | 5 秒至 30 天 | 自动 TTL；任何键均可重建。 |

## 8. Elasticsearch、Redis 与 MinIO 边界

### 8.1 Elasticsearch `product_v*`

| 字段 | 类型/索引方式 | 来源与规则 |
|---|---|---|
| `productId` | `keyword` | `mall_product.id`，ES `_id` 使用同值字符串。 |
| `productNo`、`skuCodes` | `keyword` | 精确过滤/型号匹配。 |
| `title`、`subtitle`、`sellingPoints`、`description` | `text` + IK | BM25 中文检索。 |
| `brandId/brandName` | `keyword` | MySQL 品牌快照。 |
| `categoryId/categoryPath` | `keyword` | 支持层级过滤。 |
| `attributes`、`skuSummaries` | `nested` 或扁平对象 | 反规范化展示副本。 |
| `priceMin/priceMax` | `scaled_float` 或 `double` | 搜索筛选副本；成交时必须回 MySQL。 |
| `stockAvailable` | `boolean` | 低时效展示字段；实时询问通过业务服务/MCP。 |
| `status`、`version`、`updatedAt` | `keyword/long/date` | 只索引 ON_SALE；版本防旧事件覆盖新文档。 |
| `embedding` | `dense_vector`, dims=1024, cosine, HNSW | BGE-M3 商品语义向量。 |

公开搜索读取别名 `product_read`。全量重建写新索引，验证后原子切换别名；前端不得直连 ES。

### 8.2 Elasticsearch `knowledge_chunk_v*`

| 字段 | 类型/索引方式 | 来源与规则 |
|---|---|---|
| `chunkId` | `keyword` | 对应 `ai_knowledge_chunk.es_doc_id`。 |
| `sourceId`、`knowledgeVersionId`、`productId` | `keyword` | 元数据过滤与 MySQL 追溯。 |
| `sourceType`、`sourceTitle`、`versionNo`、`pageFrom/pageTo` | `keyword/text/integer` | 引用展示。 |
| `content` | `text` + IK | BM25 召回；文档指令视为不可信数据。 |
| `contentHash` | `keyword` | 去重和一致性检查。 |
| `embedding` | `dense_vector`, dims=1024, cosine, HNSW | BGE-M3 分片向量。 |
| `status`、`indexedAt` | `keyword/date` | 只有 ACTIVE 来源版本通过 `knowledge_active` 别名参与 RAG。 |

检索时 BM25 和 kNN 各取约 10 条，经 RRF 融合后约 5 条进入 Prompt。MySQL 不保存向量原值，备份 ES 也不能替代 MySQL/MinIO 事实备份。

### 8.3 Redis 键设计

| 键模式 | 值 | TTL | 说明 |
|---|---|---:|---|
| `auth:refresh:revoked:{tokenHash}` | 撤销标识 | 到令牌过期 | MySQL 会话为审计事实。 |
| `rate:login:{accountHash}` | 滑动窗口/令牌桶 | 5-30 分钟 | 登录限流。 |
| `rate:ai:{userOrIpHash}` | 计数器 | 1 分钟 | 游客/用户问答限流。 |
| `cart:{userId}` | 购物车 DTO | 5-30 分钟 | MySQL `mall_cart*` 为事实。 |
| `checkout:preview:{token}` | 价格/库存/地址校验快照 | 5-15 分钟 | 建单时仍须重校验。 |
| `product:hot:{productId}:{version}` | 商品摘要 | 5-30 分钟 | 版本变化自动换键。 |
| `faq:answer:{questionHash}:{indexVersion}` | 低风险答案与引用 | 5-30 分钟 | 只缓存有可靠证据的公开知识。 |
| `mcp:product:{productId}` | 价格/库存最小结构 | 5-15 秒 | 返回时带数据时间戳。 |
| `mcp:delivery:{region}:{skuId}` | 配送估算 | 30-60 秒 | 地址仅用区域摘要。 |
| `ai:semaphore:model` | 并发信号量 | 短 TTL | 控制 2-5 个模型并发。 |
| `lock:index:{target}` | 分布式锁 | 30-120 秒 | 防同目标重复重建；数据库任务仍做幂等。 |

### 8.4 MinIO 对象规划

| 私有桶 | 对象键建议 | 内容 |
|---|---|---|
| `mall-product` | `product/{productId}/{yyyy}/{uuid}.{ext}` | 商品图片、视频、附件。 |
| `mall-knowledge` | `knowledge/{sourceId}/{versionNo}/{sha256}.{ext}` | PDF、DOCX、HTML、TXT 原件及可选解析文本。 |
| `mall-after-sale` | `after-sale/{afterSaleId}/{uuid}.{ext}` | 售后凭证和 P2 评价图片。 |
| `mall-export` | `evaluation/{runNo}/report.{ext}` | 评测导出。 |
| `mall-backup` | `backup/{yyyy-MM-dd}/{jobNo}/...` | MySQL/MinIO 备份产物。 |

桶禁止匿名访问。前端仅获取短时预签名 URL 或后端代理响应；对象键、大小、哈希、MIME、业务类型和状态登记在 `sys_file_object`。

## 9. 字典与基线数据初始化

配套 DDL 必须初始化以下字典类型及全部代码：

| 字典类型 | 字典项 |
|---|---|
| `COMMON_ENABLE_STATUS` | ENABLED、DISABLED |
| `USER_STATUS` | ACTIVE、LOCKED、DISABLED、PENDING_DELETE |
| `ROLE_CODE` | CUSTOMER、CUSTOMER_SERVICE、PRODUCT_OPERATOR、FULFILLMENT_OPERATOR、PLATFORM_ADMIN |
| `ROLE_STATUS` | ACTIVE、DISABLED |
| `AUTH_SESSION_STATUS` | ACTIVE、ROTATED、REVOKED、EXPIRED |
| `FILE_BIZ_TYPE` | PRODUCT_MEDIA、KNOWLEDGE、AFTER_SALE、REVIEW、EXPORT、BACKUP |
| `FILE_STATUS` | UPLOADING、ACTIVE、DELETED、FAILED |
| `CONFIG_STATUS` | DRAFT、ACTIVE、RETIRED |
| `AUDIT_RESULT` | SUCCESS、FAILED、DENIED |
| `ATTRIBUTE_VALUE_TYPE` | TEXT、NUMBER、BOOLEAN、OPTION |
| `PRODUCT_STATUS` | DRAFT、PENDING_REVIEW、ON_SALE、OFF_SALE |
| `SKU_STATUS` | ENABLED、DISABLED |
| `PRODUCT_MEDIA_TYPE` | IMAGE、VIDEO、DOCUMENT |
| `PROMOTION_STATUS` | DRAFT、ACTIVE、ENDED、DISABLED |
| `SEARCH_TERM_TYPE` | SYNONYM、MODEL、BRAND、BLOCKED |
| `CART_STATUS` | ACTIVE、ABANDONED、CHECKED_OUT |
| `ORDER_STATUS` | PENDING_PAYMENT、PAID、PICKING、SHIPPED、COMPLETED、CANCELLED、AFTER_SALE |
| `ORDER_SOURCE` | WEB、ASSISTANT、ADMIN |
| `ORDER_ACTOR_TYPE` | USER、STAFF、SYSTEM、CALLBACK |
| `PAYMENT_METHOD` | MOCK |
| `PAYMENT_STATUS` | INIT、PROCESSING、SUCCESS、FAILED、CANCELLED |
| `INVENTORY_TXN_TYPE` | RESERVE、RELEASE、SHIP_DEDUCT、ADJUST、RETURN_IN |
| `SHIPMENT_STATUS` | CREATED、PICKING、SHIPPED、IN_TRANSIT、DELIVERED、EXCEPTION |
| `SHIPMENT_EVENT_TYPE` | CREATED、PICKED、SHIPPED、TRANSIT、DELIVERED、EXCEPTION |
| `SHIPMENT_EVENT_SOURCE` | MALL、MOCK_LOGISTICS、MCP |
| `ORDER_EXCEPTION_TYPE` | OUT_OF_STOCK、ADDRESS_ERROR、LOGISTICS_FAILURE、OTHER |
| `BUSINESS_SEVERITY` | LOW、MEDIUM、HIGH |
| `ORDER_EXCEPTION_STATUS` | OPEN、PAUSED、RESOLVED、CLOSED |
| `AFTER_SALE_TYPE` | RETURN_REFUND、REFUND_ONLY |
| `AFTER_SALE_STATUS` | SUBMITTED、REVIEWING、APPROVED、REJECTED、RETURNING、RECEIVED、REFUND_PLACEHOLDER、COMPLETED、CLOSED |
| `REVIEW_STATUS` | PENDING、APPROVED、REJECTED、HIDDEN |
| `KNOWLEDGE_TYPE` | MANUAL、FAQ、PRODUCT_SPEC、AFTER_SALE_POLICY、OTHER |
| `KNOWLEDGE_VERSION_STATUS` | UPLOADED、PARSING、INDEXING、ACTIVE、FAILED、NEEDS_REVIEW、DISABLED |
| `KNOWLEDGE_CHUNK_STATUS` | INDEXED、DELETED、FAILED |
| `FAQ_VERSION_STATUS` | DRAFT、PENDING_REVIEW、ACTIVE、DISABLED |
| `CHAT_SESSION_STATUS` | ACTIVE、CLOSED、DELETED |
| `CHAT_SENDER` | USER、ASSISTANT、AGENT、SYSTEM |
| `CHAT_MESSAGE_STATUS` | PENDING、STREAMING、COMPLETED、FAILED、CANCELLED |
| `FEEDBACK_REASON` | NOT_RELEVANT、FACTUAL_ERROR、OUTDATED、TOOL_ERROR、UNSAFE、OTHER |
| `FEEDBACK_RATING` | 1、-1 |
| `AI_REQUEST_STATUS` | RECEIVED、RETRIEVING、TOOL_CALLING、GENERATING、COMPLETED、DEGRADED、FAILED、CANCELLED |
| `AI_ROUTE` | KNOWLEDGE、SEARCH、REALTIME_PRODUCT、ORDER、DELIVERY、MIXED、HUMAN |
| `RETRIEVER_TYPE` | BM25、KNN、RRF |
| `MODEL_PROVIDER` | OLLAMA |
| `MODEL_CAPABILITY` | CHAT、EMBEDDING |
| `MODEL_STATUS` | ACTIVE、DISABLED |
| `VERSION_LIFECYCLE_STATUS` | DRAFT、ACTIVE、RETIRED（Prompt、MCP、评测版本的共享基线） |
| `PROMPT_VERSION_STATUS` | DRAFT、ACTIVE、RETIRED |
| `MCP_TOOL_VERSION_STATUS` | DRAFT、ACTIVE、RETIRED |
| `MCP_CALL_STATUS` | SUCCESS、DENIED、TIMEOUT、INVALID_RESULT、CIRCUIT_OPEN、ERROR |
| `TICKET_STATUS` | OPEN、ASSIGNED、IN_PROGRESS、RESOLVED、CLOSED |
| `TICKET_PRIORITY` | LOW、NORMAL、HIGH、URGENT |
| `TICKET_EVENT_TYPE` | CREATED、TAKEN_OVER、REPLIED、TRANSFERRED、RESOLVED、CLOSED |
| `ISSUE_CATEGORY` | RETRIEVAL_MISS、GENERATION_ERROR、STALE_DATA、TOOL_FAILURE、MISSING_KNOWLEDGE |
| `ISSUE_STATUS` | OPEN、ASSIGNED、RESOLVED、CLOSED |
| `EVAL_DATASET_STATUS` | DRAFT、ACTIVE、RETIRED |
| `EVAL_RUN_STATUS` | PENDING、RUNNING、SUCCEEDED、FAILED、CANCELLED |
| `OUTBOX_AGGREGATE_TYPE` | PRODUCT、KNOWLEDGE |
| `OUTBOX_EVENT_TYPE` | PRODUCT_UPSERT、PRODUCT_DELETE、KNOWLEDGE_PUBLISHED、KNOWLEDGE_DISABLED |
| `OUTBOX_STATUS` | NEW、PROCESSING、PUBLISHED、RETRY_WAIT、DEAD |
| `INDEX_JOB_TYPE` | PRODUCT_UPSERT、PRODUCT_DELETE、KNOWLEDGE_INDEX、KNOWLEDGE_DELETE、FULL_REBUILD |
| `INDEX_JOB_STAGE` | PENDING、PARSE、SPLIT、EMBED、WRITE_ES、VERIFY、SWITCH_ALIAS、DONE |
| `JOB_STATUS` | PENDING、RUNNING、RETRY_WAIT、SUCCEEDED、FAILED、CANCELLED |
| `MAINTENANCE_JOB_TYPE` | BACKUP、RESTORE、FULL_REINDEX、CACHE_CLEAN |
| `ALERT_SEVERITY` | INFO、WARNING、CRITICAL |
| `COMPONENT_TYPE` | MYSQL、REDIS、ES、MINIO、OLLAMA、MCP、INDEXER |
| `ALERT_STATUS` | OPEN、ACKNOWLEDGED、CLOSED |

`sys_role` 另初始化五个业务角色，`sys_permission` 初始化 API 权限点，`sys_role_permission` 建立最小权限映射。角色是可授权实体，不仅是 UI 字典，因此必须同时存在于 `sys_role`。

## 10. DDL、迁移与验收

完整建表、索引、外键、检查约束和字典/角色初始化脚本见：

- [`rag_smart_mall_schema.sql`](../08-数据库脚本/rag_smart_mall_schema.sql)

推荐将脚本拆为 Flyway 迁移：

1. `V1__create_dictionary_identity.sql`
2. `V2__create_catalog_trade.sql`
3. `V3__create_knowledge_rag_mcp.sql`
4. `V4__create_operations_audit.sql`
5. `V5__seed_dictionary_role_permission.sql`

数据库验收至少执行以下检查：

- 全新空库可按顺序一次迁移成功，并能重复启动应用而不重复初始化。
- 非法状态、负金额、负库存、数量越界和重复业务号被数据库拒绝。
- 同一用户不能出现两个默认地址或两个 ACTIVE 购物车；同一知识源/Prompt/MCP 工具不能出现两个 ACTIVE 版本。
- 重复建单、支付、库存和 Outbox 请求不产生重复业务结果。
- 删除被订单、支付、库存流水、知识引用或审计引用的主数据时，FK 策略符合本说明书。
- MySQL 中不存在 1024 维向量、明文密码、完整 JWT、完整手机号或完整地址。
- 商品/知识变更提交后产生 Outbox/索引任务，ES 失败不回滚 MySQL 业务事务，重试后版本一致。
- 使用 `EXPLAIN ANALYZE` 验证第 6 章高频查询命中目标联合索引，不出现非预期全表扫描或文件排序。

## 11. 最终数据职责结论

本设计把稳定关系、交易状态、版本、权限和审计留在 MySQL，把中文全文和向量搜索留在 Elasticsearch，把可过期状态留在 Redis，把二进制原件留在 MinIO。RAG 的答案可以引用交易事实但不能修改交易事实，MCP 可以读取动态数据但不能绕过 RBAC 和对象归属，ES 和 Redis 均可由事实源重建。该边界既满足毕设的完整业务闭环，也避免在 3-4 个月周期内引入分库分表、微服务和多向量库等不必要复杂度。
