# 后端负责人：数据库与表结构设计（v1.1）

## 1. 文档定位

本文件把 `PRD.md`、负责人讨论稿和评审修订项转换为后端可实现的 MySQL 表结构设计。它是后端负责人的设计输入和评审清单，不替代接口契约；接口字段、状态码和幂等语义以 `contracts/` 为准。

设计采用模块化单体：Spring Boot 3.4.x + Spring AI，MySQL 8.0 作为事务事实源，Elasticsearch 作为可重建读模型，Redis 只保存短期状态/缓存，MinIO 保存文件对象。模型通过外部 Chat API 和外部 Embedding API 接入，不使用 Ollama。

## 2. 负责人责任边界

| 负责人 | 负责的表/约束 | 必须交付的证据 |
|---|---|---|
| 后端负责人 | 所有 `sys_`、`mall_`、`ops_` 表；事务、唯一键、外键、乐观锁、迁移 | DDL、Flyway 迁移、Repository/Service 事务测试、并发库存测试 |
| AI/RAG 负责人 | `ai_knowledge_*`、`ai_chat_*`、`ai_trace`、`ai_eval_*`、`ai_model_profile` | 索引版本切换、引用快照、模型契约、黄金集回放结果 |
| 安全负责人 | `sys_user`、RBAC、地址/手机号密文、审计、数据删除 | 越权测试、敏感字段脱敏检查、注销删除演练 |
| 运维负责人 | `ops_outbox_event`、`ops_index_job`、`ops_maintenance_job`、健康/告警 | 重试、死信、备份恢复、故障降级演练 |
| 产品/导师 | OQ-01～OQ-05、P0/P1 边界、北极星指标 | 书面确认后才可将 Gate 改为 approved |

## 3. 公共物理约定

- 数据库：MySQL 8.0.36、InnoDB、`utf8mb4_0900_ai_ci`、UTC；时间统一 `DATETIME(3)`。
- 主键：应用生成 `BIGINT UNSIGNED`；对外暴露的业务号另设 `CHAR(26)`/`VARCHAR(64)` 唯一键。
- 金额：`DECIMAL(12,2)`；支付内部金额同时保存最小货币单位 `BIGINT UNSIGNED amount_minor`，禁止 `FLOAT/DOUBLE`。
- 状态：`VARCHAR(32)` + `CHECK`；不使用 MySQL `ENUM`。跨表状态迁移由领域服务事务执行。
- 聚合根：增加 `version INT UNSIGNED`，更新必须带 `WHERE id=? AND version=?`，失败返回 409。
- 主数据：需要恢复的实体使用 `deleted_at` 软删除；订单、支付、库存流水、引用、审计和行为日志禁止物理删除。
- PII：手机号、收件人、地址、令牌只保存应用层加密密文；精确查询/唯一校验使用标准化值的 HMAC-SHA-256 哈希。
- JSON：只存扩展属性和供应商原始响应摘要，不把 JSON 作为核心关联查询替代列。
- 外键：默认 `ON UPDATE RESTRICT`；从属纯映射表才允许 `ON DELETE CASCADE`，交易和审计数据使用 `RESTRICT`/`SET NULL`。

## 4. 交付范围与表清单

### 4.1 P0-Core 必须建表

| 域 | 表 | 用途 |
|---|---|---|
| 身份/RBAC | `sys_user`、`sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission`、`sys_auth_session` | 注册、登录、刷新令牌、角色权限 |
| 文件/地址 | `sys_file_object`、`sys_user_address` | 图片、知识原件、用户地址密文 |
| 商品 | `mall_category`、`mall_brand`、`mall_product`、`mall_product_media`、`mall_sku` | 目录、SPU、SKU、媒体和上架状态 |
| 交易 | `mall_cart`、`mall_cart_item`、`mall_order`、`mall_order_address`、`mall_order_item`、`mall_order_status_log` | 购物车、订单快照和状态轨迹 |
| 库存/履约 | `mall_warehouse`、`mall_inventory`、`mall_inventory_log`、`mall_shipment`、`mall_shipment_item` | 预占、扣减、释放、模拟发货 |
| 支付 | `mall_payment_intent`、`mall_payment_attempt`、`mall_payment_callback` | 供应商无关的模拟支付契约 |
| 知识/RAG | `ai_knowledge_source`、`ai_knowledge_version`、`ai_knowledge_chunk`、`ops_index_job` | 知识入库、版本、分片登记、ES 索引任务 |
| 会话/证据 | `ai_chat_session`、`ai_chat_message`、`ai_message_citation`、`ai_trace`、`ai_retrieval_hit` | SSE 会话、引用快照和可复核追踪 |
| 配置/审计 | `ai_model_profile`、`ai_prompt_template`、`ai_prompt_version`、`sys_config`、`sys_audit_log`、`ops_outbox_event` | 模型/Prompt 版本、配置、审计和异步事件 |

### 4.2 P1 表

`ai_message_feedback`、`ai_mcp_tool`、`ai_mcp_tool_version`、`ai_mcp_tool_role`、`ai_mcp_call`、`mall_user_behavior`、`cs_ticket`、`cs_ticket_event`、`ai_quality_issue`、`ai_eval_dataset`、`ai_eval_case`、`ai_eval_case_source`、`ai_eval_run`、`ai_eval_result`、`ops_maintenance_job`、`ops_alert_event`。

### 4.3 P1-Optional/P2 表

`mall_product_review`、`mall_review_media`、复杂促销、真实支付和真实物流表不阻塞 P0。它们只能通过新增迁移加入，不得修改已发布订单快照字段的语义。

## 5. 核心表结构字典

下面列出后端必须先实现的核心列。所有表默认带 `created_at`；可变聚合根再带 `updated_at`、`version`；日志表只追加不更新。

### 5.1 身份与权限

| 表 | 主键/唯一键 | 核心字段 | 关键约束 |
|---|---|---|---|
| `sys_user` | `id`；`uk(username)`；`uk(mobile_hash)` | `username`、`mobile_cipher`、`mobile_hash`、`password_hash`、`nickname`、`status`、`failed_login_count`、`locked_until`、`last_login_at`、`version`、`deleted_at` | 密码只存 BCrypt/Argon2；状态 `ACTIVE/LOCKED/DISABLED/PENDING_DELETE`；登录失败次数上限 10 |
| `sys_role` | `id`；`uk(role_code)` | `role_code`、`role_name`、`built_in`、`status`、`version` | 角色禁用不能删除历史授权记录 |
| `sys_permission` | `id`；`uk(permission_code)` | `permission_code`、`resource`、`action`、`description`、`status` | 权限代码稳定，接口按权限代码校验 |
| `sys_user_role` | `id`；`uk(user_id,role_id)` | `user_id`、`role_id`、`granted_by`、`granted_at` | 纯映射可级联；至少保留一个 `PLATFORM_ADMIN` 由服务层保证 |
| `sys_role_permission` | `id`；`uk(role_id,permission_id)` | `role_id`、`permission_id` | 纯映射可级联 |
| `sys_auth_session` | `id`；`uk(session_no)`；`uk(refresh_token_hash)` | `user_id`、`refresh_token_hash`、`token_family`、`status`、`expires_at`、`rotated_at`、`revoked_at`、`client_meta_json` | refresh 重放撤销整个 family；令牌哈希不可逆 |
| `sys_user_address` | `id`；`uk(user_id,address_hash)` | `user_id`、`receiver_cipher`、`mobile_cipher`、`region_code`、`detail_cipher`、`address_hash`、`is_default`、`status` | 用户只能读写自己的地址；订单创建时复制为快照 |
| `sys_file_object` | `id`；`uk(object_key)` | `object_key`、`bucket`、`content_type`、`size_bytes`、`sha256`、`status`、`uploaded_by` | 文件不放 Web 根目录；下载使用短期签名 URL |

### 5.2 商品、购物车、库存

| 表 | 主键/唯一键 | 核心字段 | 关键约束/索引 |
|---|---|---|---|
| `mall_category` | `id`；`uk(category_code)` | `parent_id`、`name`、`level`、`path`、`sort_order`、`status` | `idx(parent_id,status,sort_order)`；禁止形成环 |
| `mall_brand` | `id`；`uk(brand_code)` | `name`、`logo_file_id`、`status` | 仅启用品牌可绑定上架商品 |
| `mall_product` | `id`；`uk(product_code)` | `title`、`subtitle`、`brand_id`、`category_id`、`description`、`status`、`version`、`published_at`、`deleted_at` | `ON_SALE` 才能进入 ES `product_read`；后台更新发 Outbox |
| `mall_product_media` | `id`；`uk(product_id,file_id)` | `product_id`、`file_id`、`media_type`、`sort_order`、`alt_text` | 商品删除不级联删除文件对象 |
| `mall_sku` | `id`；`uk(sku_code)` | `product_id`、`spec_json`、`price`、`compare_at_price`、`status`、`version` | 价格来自 MySQL；结算前重新读取 SKU |
| `mall_cart` | `id`；`uk(user_id)` | `user_id`、`status`、`version` | 一个用户一个 ACTIVE 购物车 |
| `mall_cart_item` | `id`；`uk(cart_id,sku_id)` | `cart_id`、`sku_id`、`quantity`、`selected`、`version` | `quantity > 0`；商品下架时保留但不可结算 |
| `mall_warehouse` | `id`；`uk(warehouse_code)` | `name`、`region_code`、`status` | 管理员按仓库数据范围授权 |
| `mall_inventory` | `id`；`uk(warehouse_id,sku_id)` | `warehouse_id`、`sku_id`、`on_hand`、`reserved`、`version` | `available = on_hand - reserved >= 0`；条件更新防超卖 |
| `mall_inventory_log` | `id`；`uk(event_id)` | `sku_id`、`warehouse_id`、`order_id`、`delta_on_hand`、`delta_reserved`、`before_json`、`after_json`、`reason` | 追加型不可更新；支持审计和补偿 |

### 5.3 订单、支付、履约

| 表 | 主键/唯一键 | 核心字段 | 关键约束 |
|---|---|---|---|
| `mall_order` | `id`；`uk(order_no)`；`uk(user_id,idempotency_key)` | `order_no`、`user_id`、`total_amount`、`amount_minor`、`status`、`payment_status`、`fulfillment_status`、`idempotency_key`、`version`、`expires_at` | 服务端重算金额；建单、库存预占、快照同一事务；状态机不可越级 |
| `mall_order_address` | `id`；`uk(order_id)` | 收件人/手机号/地址密文快照、`region_code` | 订单创建后不可随用户地址变化 |
| `mall_order_item` | `id`；`uk(order_id,line_no)` | `order_id`、`product_id`、`sku_id`、`title_snapshot`、`spec_snapshot`、`price_snapshot`、`quantity`、`line_amount` | 商品、SKU、标题、价格均为不可变快照 |
| `mall_order_status_log` | `id`；`uk(order_id,event_id)` | `order_id`、`from_status`、`to_status`、`reason`、`operator_id`、`trace_id` | 所有状态迁移必须写日志 |
| `mall_payment_intent` | `id`；`uk(payment_no)`；`uk(order_id)` | `payment_no`、`order_id`、`amount_minor`、`currency`、`status`、`expires_at`、`idempotency_key` | `CREATED/PENDING/SUCCEEDED/FAILED/CANCELED/EXPIRED`；金额以订单为准 |
| `mall_payment_attempt` | `id`；`uk(payment_id,attempt_no)` | `payment_id`、`provider`、`provider_payment_id`、`status`、`requested_at`、`completed_at`、`error_code` | 同一 PaymentIntent 可多次尝试；不可覆盖历史结果 |
| `mall_payment_callback` | `id`；`uk(provider,event_id)` | `payment_id`、`provider`、`event_id`、`payload_hash`、`signature_verified`、`received_at`、`processed_at`、`process_status` | 回调幂等；客户端不能直接改变支付状态 |
| `mall_shipment` | `id`；`uk(shipment_no)` | `order_id`、`warehouse_id`、`status`、`tracking_no`、`shipped_at`、`delivered_at` | 本期物流为 Mock；状态变化有事件记录 |
| `mall_shipment_item` | `id`；`uk(shipment_id,order_item_id)` | `shipment_id`、`order_item_id`、`quantity` | 发货数量不能超过订单项未发货数量 |

### 5.4 知识、RAG、模型与审计

| 表 | 主键/唯一键 | 核心字段 | 关键约束 |
|---|---|---|---|
| `ai_knowledge_source` | `id`；`uk(source_code)` | `product_id`、`source_type`、`title`、`status`、`created_by`、`version` | 通用政策可无 `product_id`；禁用源不得召回 |
| `ai_knowledge_version` | `id`；`uk(source_id,version_no)`；`uk(source_id,content_hash)` | `file_id`、`content_hash`、`status`、`parser_version`、`embedding_model_profile_id`、`page_count`、`chunk_count`、`published_by` | 仅 `ACTIVE` 可检索；数量/hash 校验通过后才能激活；同源最多一个 ACTIVE |
| `ai_knowledge_chunk` | `id`；`uk(knowledge_version_id,chunk_no)`；`uk(es_doc_id)` | `source_id`、`knowledge_version_id`、`chunk_no`、`es_doc_id`、`page_from`、`page_to`、`content_hash`、`status`、`indexed_at` | 向量只在 ES；MySQL 保存追踪元数据 |
| `ai_chat_session` | `id`；`uk(session_no)` | `user_id`/`guest_key_hash`、`product_id`、`status`、`ai_paused`、`last_message_at`、`expires_at`、`version` | 游客按设备哈希隔离；客服接管时暂停 AI |
| `ai_chat_message` | `id`；`uk(message_no)`；`uk(session_id,sequence_no)` | `session_id`、`role`、`content`、`sequence_no`、`trace_id`、`finish_reason`、`status` | 追加写；SSE 重连按 `sequence_no`/event id 重放 |
| `ai_message_citation` | `id`；`uk(message_id,citation_no)` | `message_id`、`source_id`、`knowledge_version_id`、`page_from`、`page_to`、`quote_snapshot`、`locator`、`es_doc_id` | 引用是回答时快照，不依赖未来索引 |
| `ai_trace` | `id`；`uk(trace_id)` | `trace_id`、`session_id`、`intent`、`model_profile_id`、`prompt_version_id`、`policy_version`、`latency_ms`、`outcome`、`error_code` | 脱敏；记录模型、Prompt、索引和证据政策版本 |
| `ai_retrieval_hit` | `id`；`uk(trace_id,retriever_type,rank_no)` | `trace_id`、`retriever_type`、`chunk_id`、`product_id`、`score`、`selected_for_prompt`、`content_hash` | 支持 BM25/KNN/RRF 对比复现 |
| `ai_model_profile` | `id`；`uk(profile_code)` | `provider`、`capability`、`model_name`、`base_url_config_key`、`embedding_dims`、`context_window`、`timeout_ms`、`max_retries`、`rate_limit_rpm`、`monthly_budget_cents`、`data_region`、`retention_days`、`status`、`version` | `provider` 使用 `EXTERNAL_API`；Embedding 维度可先 TBD，建索引前必须锁定；密钥不入库 |
| `ai_prompt_template`/`ai_prompt_version` | 各自业务唯一键 | 模板用途、版本、内容、hash、变量 schema、审批/激活时间 | 同一模板最多一个 ACTIVE；回答记录版本号 |
| `ai_mcp_tool`/`ai_mcp_tool_version`/`ai_mcp_call` | 工具代码、版本、调用事件唯一 | 白名单工具、JSON Schema、只读能力、输入/输出摘要、状态、trace | 只读工具；动态价格/库存/订单必须有工具结果 |
| `sys_audit_log` | `id`；`uk(event_id)` | actor、role、action、resource、resource_id、result、reason、trace_id、before_hash、after_hash | 追加、脱敏、禁止记录 token/密码/完整地址 |

### 5.5 推荐、评测与运维

| 表 | 核心字段 | 规则 |
|---|---|---|
| `mall_user_behavior` | `event_id`、`user_id`/`device_hash`、`item_id`、`event_type`、`source`、`occurred_at`、`consent_version` | 追加型；关闭个性化后停止采集；按保留期删除或匿名化 |
| `ai_eval_dataset`/`ai_eval_case`/`ai_eval_case_source` | 数据集版本、问题、期望意图、期望来源/产品、难度 | 黄金集固定版本，禁止运行中修改 |
| `ai_eval_run`/`ai_eval_result` | 运行版本、模型/Embedding/Prompt/Policy、逐题分数、错误原因 | 记录可重放配置；结果不可覆盖 |
| `ops_outbox_event` | `event_id`、aggregate、event_type、payload_json、status、attempts、next_retry_at | 业务事务内写入；异步发布；重复消费幂等 |
| `ops_index_job` | `job_no`、entity_type、source_version、target_index、expected_count`、`actual_count`、`content_hash`、status | 失败可重试；别名切换前完成数量/hash 校验 |
| `ops_maintenance_job`/`ops_alert_event` | 任务类型、进度、锁、错误、告警级别、去重键 | 长任务可恢复；告警去重并可审计 |

## 6. 关键事务与并发规则

### 6.1 建单事务（必须在 MySQL 内完成）

1. 校验登录主体和幂等键；若已存在相同 `user_id + idempotency_key`，直接返回原订单。
2. 从 MySQL 读取 SKU、价格、上下架状态和库存，忽略客户端金额。
3. 按 `sku_id` 升序锁定 `mall_inventory`，执行 `reserved + quantity <= on_hand` 的条件更新。
4. 创建 `mall_order`、`mall_order_address`、`mall_order_item`、`mall_order_status_log` 和 `mall_inventory_log`。
5. 提交事务后再触发非关键通知。当前 `ops_outbox_event` 只支持 `PRODUCT/KNOWLEDGE` 聚合，订单和支付状态不写 ES，也不应伪装成现有 Outbox 事件；若后续确需订单事件，必须先扩展 DDL 约束、事件契约和幂等消费者。

ES、Redis、MinIO、外部模型 API、MCP 和支付 Mock 不得进入建单长事务。

### 6.2 知识版本激活

`UPLOADED -> PARSING -> INDEXING -> ACTIVE`；任何解析、Embedding、数量或 hash 校验失败进入 `FAILED`。先写新版本索引，校验通过后切换别名；旧版本保留到审计保留期结束。

### 6.3 支付状态

`PaymentIntent` 是订单支付意图，`PaymentAttempt` 是一次尝试，`PaymentCallback` 是外部事件。客户端只能创建/查询/取消，不能提交“已支付”。重复回调按 `(provider,event_id)` 幂等；支付成功后订单状态迁移必须再次校验订单金额和当前状态。

## 7. Elasticsearch 与 Redis 边界

### 7.1 Elasticsearch

- `product_v*`：商品标题、品牌、分类、卖点、属性、展示价格、可售状态、版本和向量。
- `knowledge_chunk_v*`：分片正文、来源、版本、页码、hash、时间和向量。
- 向量 `dimension` 从 `contracts/model-provider.md` 读取；当前建议 1024，不能在 mapping 未迁移时直接更换。
- ES 只负责发现/召回；结算必须回 MySQL；动态价格、库存、订单和配送必须查业务表或只读 MCP。

### 7.2 Redis

只允许保存 refresh 撤销、限流计数、SSE 临时状态、结算预览、FAQ 安全缓存和 ItemCF 候选。所有键必须声明 TTL、失效策略和重建方式；Redis 丢失不能破坏交易事实。

## 8. 迁移与交付顺序

| 迁移 | 内容 | 验收 |
|---|---|---|
| V1 | 字典、用户、RBAC、文件、地址 | 注册/登录/越权/敏感字段测试 |
| V2 | 分类、品牌、商品、SKU、仓库、库存 | 上架、库存条件更新、负库存测试 |
| V3 | 购物车、订单快照、状态日志、支付三表、履约 | 重复建单、回调幂等、状态机测试 |
| V4 | 知识源/版本/分片、模型档案、Prompt、索引任务 | ACTIVE 门禁、hash 校验、索引重建 |
| V5 | 会话、消息、引用、trace、检索命中、Outbox | SSE 重连、引用定位、失败重试 |
| V6 | MCP、推荐行为、客服、黄金集、运维告警 | P1 场景；不阻塞 P0 |

迁移文件一旦在共享环境执行即视为不可修改；修订必须新增 forward migration。DDL 与数据回填分离，索引创建、历史行为匿名化和大批量回填必须单独编排并记录进度。

## 9. 待确认项与封存条件

- OQ-01：Chat API 供应商、模型、额度、区域和保留策略。
- OQ-02：Embedding API 供应商、模型和最终维度（当前建议 1024）。
- OQ-03：北极星指标是否被指导教师认可。
- OQ-05：MCP 是否仅连接本地业务 Mock 且保持只读。

在 OQ-01/OQ-02 未关闭前，`ai_model_profile` 可以使用 `TBD` 配置完成接口适配，但不得创建正式向量索引；在 OQ-03 和交付包最终批准前，不得将 `design-gate.json.approved` 改为 `true`。

## 10. 与现有工程文件的关系

- 现有全量字段字典和 DDL：[`rag_smart_mall_database_design.md`](../docs/03-架构与技术方案/rag_smart_mall_database_design.md)、[`rag_smart_mall_schema.sql`](../docs/08-数据库脚本/rag_smart_mall_schema.sql)。
- 本文件是 v1.1 评审后的后端负责人覆盖规则。旧 DDL 中若仍出现 `OLLAMA` provider、固定模型名或本地端点，应通过新增迁移改为 `EXTERNAL_API` 配置，不能把旧值当作当前基线。
- 旧 DDL 的单表 `mall_payment` 需要按本文件拆为 `mall_payment_intent`（支付意图）+ `mall_payment_attempt`（尝试）+ `mall_payment_callback`（回调），或在迁移评审中提供等价的父子表方案；不得继续用一个状态字段同时承载三种语义。
- 旧 DDL 中若缺少 `mall_user_behavior`，应在 P1 迁移中新增；行为事件必须带同意版本、来源和保留策略，不能直接把点击日志写入推荐缓存。
- Spring Boot 代码按 `api -> application -> domain -> infrastructure` 分层；Repository 只访问本域表，跨域通过 application service 或 Outbox 事件协作。
