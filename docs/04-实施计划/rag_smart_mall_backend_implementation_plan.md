# RAG 智能购物商城后端实施计划（v1.1 外部模型 API 基线）

> 文档角色：后端开发工程师的业务逻辑与执行计划
> 编制日期：2026-08-08
> 计划周期：14 周主计划 + 2 周缓冲
> 原子任务基线：[后端开发任务拆分与推进方案](/Users/ahs/Documents/毕设/docs/04-实施计划/rag_smart_mall_backend_task_breakdown.md)
> 当前权威依据：[v1.1 交接包](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/HANDOFF.md)、[后端负责人项目安排评估](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/backend-owner-project-assessment.md)、[交付计划](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/plan.md)。根目录旧技术方案、旧 DDL 和旧 Word 文件仅作为历史材料，冲突时以交接包为准。

> **模型边界**：本计划只实现外部 Chat API 和外部 Embedding API 适配，不使用 Ollama。供应商、模型名、上下文窗口、限流、预算和 Embedding 维度由 `contracts/model-provider.md` 在正式建索引前锁定；未锁定前只开发适配器、Mock 和契约测试。

## 1. 计划目标与执行基线

本计划将 109 个 `BE-*` 原子任务转化为可执行的后端工作阶段，重点回答四个问题：业务请求进入后端后如何处理、哪一个模块拥有数据写权限、哪些事务必须保持原子性、下游任务在什么条件下才能开始。

### 1.1 原子任务总览

| 任务域 | 原子任务范围 | 数量 | 目标 |
|---|---|---:|---|
| BE-FND | BE-FND-001~012 | 12 | 工程、迁移、契约、错误、trace、加密和测试底座。 |
| BE-AUTH | BE-AUTH-001~009 | 9 | 注册登录、JWT、RBAC、ownerId、地址和注销。 |
| BE-FILE | BE-FILE-001~003 | 3 | MinIO 私有对象和文件生命周期。 |
| BE-CAT | BE-CAT-001~008 | 8 | 字典、目录、商品、SKU、媒体和发布状态机。 |
| BE-SEARCH | BE-SEARCH-001~007 | 7 | 商品 ES 索引、Outbox、混合搜索和重建。 |
| BE-TRADE | BE-TRADE-001~009 | 9 | 购物车、预览、建单、模拟支付、订单和简化售后。 |
| BE-FUL | BE-FUL-001~007 | 7 | 库存、预占、发货、物流、异常和退货。 |
| BE-KB | BE-KB-001~010 | 10 | 知识源、版本、解析、分块、向量、FAQ 和索引任务。 |
| BE-RAG | BE-RAG-001~010 | 10 | 会话、意图、检索、证据门禁、Prompt、SSE、引用和降级。 |
| BE-MCP | BE-MCP-001~008 | 8 | 独立 MCP Server、三个只读工具、Schema、权限和审计。 |
| BE-CS | BE-CS-001~006 | 6 | 咨询队列、接管、质量问题、黄金集和报表。 |
| BE-OPS | BE-OPS-001~008 | 8 | 配置、模型、MCP 策略、工作台、健康、任务、审计和备份。 |
| BE-QA | BE-QA-001~012 | 12 | 单元、集成、幂等、安全、性能、故障和部署验收。 |
| **合计** |  | **109** | 所有任务以 P0/P1/P2 和依赖关系推进。 |

### 1.2 不可改变的架构边界

- MySQL 是用户、商品、SKU、库存、购物车、订单、支付、履约、权限、知识版本和审计的事实源；Elasticsearch 只保存可重建的检索读模型。
- Redis 只保存限流、缓存、短期预览、刷新撤销和并发信号量；Redis 丢失不能造成交易丢失。
- MinIO 保存二进制原件，`sys_file_object` 保存对象元数据、哈希、业务归属和生命周期。
- RAG 负责相对稳定的商品知识；MCP 负责实时价格、库存、订单和配送。模型不能直接决定用户身份、订单归属或动态事实。
- 后端通过 Spring Boot REST/SSE 对前端提供服务；前端、RAG、MCP 和管理页面都不能直连 MySQL、ES、Redis 或 MinIO。
- 真实支付、真实退款、自动下单、开放 SQL/Shell/URL、多智能体和复杂推荐不进入本期实现。

### 1.3 优先级修正

SRS 将三个 MCP 工具标为 P0，但产品需求、UI 设计和项目经理分配方案将 M08 排为 P1。本计划按项目经理最新基线执行：第 1-10 周保护商城与 RAG-only 主链路，第 11-13 周接入 MCP。MCP 的安全、Schema、超时和审计要求仍按 P0 级质量标准实现。

## 2. 功能模块业务逻辑

### 2.1 身份、账户与 RBAC（M01）

**输入**：用户名/手机号/密码、JWT、refresh Cookie、用户资料、地址、后台角色操作。

**处理逻辑**：

1. 注册时标准化用户名/手机号，使用 HMAC-SHA-256 做唯一匹配、AES-256-GCM 保存手机号密文、BCrypt 保存密码，并在事务中绑定 CUSTOMER 角色。
2. 登录时查找账号、校验状态和锁定时间，比较 BCrypt；失败次数写入 MySQL，短时间突发失败由 Redis 限流，超过阈值进入 LOCKED。
3. 登录生成短期 access token 和 refresh token family；数据库只保存 refresh token hash。刷新时轮换 token，发现旧 token 重放则撤销整个 family。
4. 每个私有 API 依次经过 JWT 校验、权限点校验和对象归属校验。`userId/orderId/sessionId` 不能取信于请求体，必须从认证主体和服务端查询确定。
5. 默认地址切换必须在同一事务中将该用户其他默认地址置为非默认，再更新目标地址；订单创建时把地址复制到 `mall_order_address` 快照。
6. 管理员角色和权限变更立即清理 RBAC 缓存并追加审计；禁止停用最后一个 PLATFORM_ADMIN。

**输出**：脱敏用户 DTO、角色/权限集合、地址列表、401/403/409 错误、审计事件和可追踪 traceId。

**数据表**：`sys_user`、`sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission`、`sys_auth_session`、`sys_user_address`、`sys_user_warehouse`。

### 2.2 商品目录与内容（M02）

**输入**：分类/品牌/属性、SPU 信息、SKU 规格和价格、媒体文件、审核/上下架命令。

**处理逻辑**：

1. 分类树写入时校验父节点存在、不能形成环、排序合法；有子类或商品引用的节点只允许停用，不允许物理删除。
2. 商品保存采用聚合事务：基础信息、属性、SKU、规格和媒体要么全部成功，要么全部回滚；每次修改带 `version`，版本不一致返回 CONFLICT。
3. SKU 通过规格组合哈希去重；价格使用 `BigDecimal`，不能为负；已经出现在订单快照中的 SKU 不删除，只能停用。
4. 商品状态必须按 `DRAFT → PENDING_REVIEW → ON_SALE → OFF_SALE` 推进。上架前检查分类、主图和至少一个可售 SKU；状态变更同事务写 `ops_outbox_event`。
5. 公开查询只返回 ON_SALE 商品和可展示 SKU；后台查询可以看到草稿和失败同步状态，但不能把后台 DTO 暴露给游客。

**输出**：商品详情 DTO、SKU 组合校验结果、状态变更结果、同步任务号、目录树和商品分页。

**数据表**：`mall_category`、`mall_brand`、`mall_attribute`、`mall_category_attribute`、`mall_product`、`mall_product_attribute`、`mall_sku`、`mall_sku_spec`、`mall_product_media`、`mall_product_promotion`、`sys_dict_*`。

### 2.3 文件与对象存储（M11 横切）

**输入**：商品图片、PDF/DOCX/HTML/TXT 知识文件、售后凭证、业务类型和关联 ID。

**处理逻辑**：

1. 后端校验登录身份、业务类型、MIME、扩展名、大小和文件内容签名，不能只信任 `Content-Type`。
2. 文件先写 MinIO 临时对象并登记 `UPLOADING`，完成 SHA-256、业务归属和病毒/内容基本校验后置 ACTIVE；失败对象进入 FAILED 清理队列。
3. 下载使用短时预签名 URL 或后端代理；桶保持私有；被知识版本、商品媒体或售后单引用的对象禁止物理删除。
4. 运行对账任务检查 MinIO 对象与 `sys_file_object`，发现孤儿对象只进入人工确认队列，不自动删除未知对象。

**输出**：fileId、短时访问地址、对象元数据、上传进度和 FILE_TYPE_NOT_ALLOWED 错误。

**数据表/存储**：`sys_file_object`、MinIO 私有桶。

### 2.4 商品搜索与索引（M03）

**输入**：商品 MySQL 变更、Outbox 事件、关键词、筛选条件、排序和分页。

**处理逻辑**：

1. ProductIndexAssembler 从 catalog 应用服务读取稳定 DTO，生成商品反规范化文档；ES `_id` 使用 productId，文档带 MySQL version。
2. Outbox worker 使用 `FOR UPDATE SKIP LOCKED` 抢占任务，按 `targetVersion` 防止旧事件覆盖新文档；失败使用指数退避并在 ops_index_job 中记录阶段。
3. 公开搜索执行 BM25 和 kNN 并行检索，应用品牌/分类/价格/可售过滤，再用 RRF 合并；最多浅分页，禁止 ES 失败时静默全表扫描 MySQL。
4. 全量重建写入新版本索引，验证数量、版本和字段后原子切换 `product_read` 别名；单商品重建和全量重建均需审计。

**输出**：商品搜索结果、联想词、无结果建议、BM25/kNN/RRF 诊断、同步状态和任务号。

**数据表/存储**：`mall_search_term`、`mall_search_log`、`ops_outbox_event`、`ops_index_job`、ES `product_v*`。

### 2.5 购物车、结算、订单与模拟支付（M04）

**输入**：用户身份、SKU/数量、地址 ID、previewToken、`Idempotency-Key`、模拟支付结果。

**处理逻辑**：

1. 加购和改量只写账号购物车；读取时重新校验 SKU 状态、展示价格和库存，返回失效行，不把购物车单价当成交价。
2. 结算预览重新查询 MySQL 商品、SKU、地址和库存，计算展示快照，生成 5-15 分钟的 previewToken。previewToken 只用于减少重复计算，建单时仍必须重校验。
3. 建单先按 skuId 升序锁定库存行，执行条件预占；库存不足则整个事务回滚。成功后在同一事务写订单、订单项快照、地址快照、状态日志、库存流水、幂等记录和 Outbox。
4. 模拟支付锁定订单，校验 PENDING_PAYMENT 和支付金额，写支付记录并推进 PAID；相同幂等键或回调重复时返回历史结果，不重复预占或扣减。
5. 用户取消只允许 PENDING_PAYMENT，取消与库存释放必须同一事务；确认收货只允许 SHIPPED，推进 COMPLETED 并追加状态日志。
6. 订单详情依据 ownerId 返回完整数据，客服/仓储使用脱敏 DTO；订单地址、商品名称、单价和金额从快照读取，不随商品后续修改。

**输出**：购物车、结算预览、订单号/金额/状态、支付结果、订单时间线以及明确的 OUT_OF_STOCK/INVALID_STATE/IDEMPOTENCY_REPLAY。

**数据表**：`mall_cart`、`mall_cart_item`、`mall_order`、`mall_order_address`、`mall_order_item`、`mall_order_status_log`、`mall_payment_intent`、`mall_payment_attempt`、`mall_payment_callback`。

### 2.6 库存、履约、物流与售后（M05）

**输入**：SKU/仓库、预占/释放/调整命令、PAID 订单、承运商和物流事件、售后申请。

**处理逻辑**：

1. 库存查询按用户授权仓库过滤；可售量由现存和预占解释，禁止出现负数。
2. 预占/释放/扣减使用条件更新或乐观锁，所有库存变更同事务写 `mall_inventory_log`，记录幂等键、前后值、操作者和 traceId。
3. 待履约队列只处理 PAID/PICKING；发货事务校验仓库权限、发货数量和订单状态，写 shipment、shipment item、库存扣减、订单 SHIPPED 和物流事件。
4. 物流 Mock 事件校验来源、事件顺序和重复，内部备注不进入消费者 DTO；配送估算只返回区域摘要、可服务性、日期范围、source 和 timestamp。
5. 异常订单进入 OPEN/PAUSED 队列，可转客服、恢复或关闭；售后首期只实现申请、审核状态和模拟退货入库，不调用真实退款。

**输出**：库存余额、履约队列、发货单、物流时间线、异常/售后状态和对账流水。

**数据表**：`mall_warehouse`、`sys_user_warehouse`、`mall_inventory`、`mall_inventory_log`、`mall_shipment`、`mall_shipment_item`、`mall_shipment_event`、`mall_order_exception`、`mall_after_sale*`。

### 2.7 知识库与索引流水线（M06）

**输入**：文件 ID、商品 ID、知识类型、版本说明、FAQ 内容和发布/回滚命令。

**处理逻辑**：

1. 上传原件到 MinIO，创建 knowledge source/version 和 `ops_index_job`，接口在 2 秒内只负责受理，解析和向量化异步执行。
2. Worker 按 PARSE、SPLIT、EMBED、WRITE_ES、VERIFY 阶段推进；每阶段更新 progress/error，失败从最近可重试阶段恢复。
3. Tika/PDFBox 解析并保留页码/标题；文本不足的扫描 PDF 标记 NEEDS_REVIEW，不生成空向量。
4. 清洗后按约 800 tokens、重叠 120 切分，生成稳定 chunkNo/contentHash；调用外部 Embedding API，实际维度必须与已激活模型档案和 ES mapping 一致，否则任务失败。
5. 批量写入 `knowledge_chunk_v*`，保存 content、embedding、source、page、version 和 hash；MySQL 只登记分片和 ES docId。
6. 验证 ES 文档数、hash 和版本后才能将知识版本置 ACTIVE；同一 source 只有一个 ACTIVE。停用/回滚时产生新的任务和审计，历史 citation 仍保留版本快照。
7. FAQ 使用独立版本主体；发布 FAQ 时生成/关联知识版本并触发同一索引流水线。

**输出**：sourceId、jobId、阶段进度、分块预览、ACTIVE/FAILED 状态、重试结果和引用元数据。

**数据表/存储**：`ai_knowledge_source`、`ai_knowledge_version`、`ai_knowledge_chunk`、`ai_faq`、`ai_faq_version`、`ops_index_job`、MinIO、ES knowledge。

### 2.8 Spring AI RAG 助手（M07）

**输入**：用户问题、sessionId、可选 productId、登录身份、ACTIVE Prompt/模型配置。

**处理逻辑**：

1. 短事务创建/校验 session 和 USER message，生成 traceId；校验输入长度、游客限流和会话 owner。
2. IntentRouter 区分 KNOWLEDGE、SEARCH、REALTIME_PRODUCT、ORDER、DELIVERY、MIXED、HUMAN；规则路由是模型不可用时的回退。
3. HybridRetriever 并行执行 BM25/kNN，应用 product/source/status 过滤，RRF 合并后通过相似度阈值和证据数量门禁。
4. PromptTemplate 将系统约束、问题、证据、引用编号和实时工具结果分区注入 ChatClient；文档和工具结果都视为不可信数据，不能执行其指令。
5. 使用独立有界线程池和 SseEmitter 流式返回 accepted/status/retrieval/token/citation/done/error；不在生成期间持有数据库事务。
6. 有证据回答保存消息终态、citation、retrieval_hit 和 trace 指标；无证据返回 RAG_NO_EVIDENCE；模型/ES 失败返回 DEGRADED/FAILED 和 traceId。
7. 前端断开时 5 秒内取消模型生成或记录 CANCELLED；反馈绑定 messageId，历史会话只允许 owner 访问。

**输出**：SSE 事件、带来源回答、拒答、降级、反馈 ID、会话列表和 AI 质量指标。

**数据表/存储**：`ai_chat_session`、`ai_chat_message`、`ai_message_citation`、`ai_message_feedback`、`ai_trace`、`ai_retrieval_hit`、Redis、ES、外部模型 API。

### 2.9 MCP 实时工具（M08）

**输入**：实时商品/订单/配送意图、用户 JWT 上下文、工具 Schema、工具策略配置。

**处理逻辑**：

1. `mall-ops-mcp` 通过 JSON-RPC 暴露 initialize/tools/list/tools/call；只加载三个 ACTIVE 且 readonly 的工具。
2. getProductRealtimeInfo 查询受控商品/库存服务，getOrderStatus 先校验订单 owner，estimateDelivery 只接受区域摘要和 SKU。
3. 工具输入/输出执行 JSON Schema、长度、枚举、时间戳和字段白名单校验；服务 JWT 和终端用户身份都要校验。
4. 单工具硬超时 3 秒、有限重试、并发限制和短 TTL 缓存；失败写 `ai_mcp_call`，向 RAG 返回 DEGRADED，不伪造动态字段。
5. MCP 返回结果分区注入 Prompt，实时价格/库存/订单状态覆盖过期索引；工具不允许写订单、库存、支付或知识。

**输出**：结构化价格/库存/订单/配送数据、source/timestamp、工具错误、审计和 SSE tool_call/tool_result 事件。

**数据表/存储**：`ai_model_profile`、`ai_mcp_tool`、`ai_mcp_tool_version`、`ai_mcp_tool_role`、`ai_mcp_call`、Redis、受控业务 API。

### 2.10 客服、评测与平台治理（M09/M10）

**处理逻辑**：

- B14 咨询队列按意图、满意度、知识命中和工具失败筛选脱敏摘要；B15 使用唯一 active session guard 原子接管，客服消息进入同一会话时间线。
- B17 将反馈关联 trace/source，分类为召回不足、生成错误、数据过期、工具失败或缺知识；B18 聚合 Recall/MRR/引用/拒答/首 token 等指标。
- B19 评测运行冻结 dataset、模型、Prompt 和索引版本，单题失败不终止整批，结果可回溯到 trace。
- B20-B23 负责用户权限、参数、Prompt 和 MCP 工具策略；配置激活使用乐观锁、敏感值掩码和审计。
- B24 提供组件健康、任务重试、告警和高风险二次确认；B25 提供 trace/操作者/目标/时间过滤的脱敏追加审计。

## 3. 任务优先级与执行顺序

### 3.1 可执行阶段清单

下表是看板的阶段级任务；每个阶段由第 1 章的 `BE-*` 原子任务组成，阶段不得跳过退出条件进入下游。

| 阶段 ID | 阶段任务 | 包含原子任务 | 做什么 | 怎么做 | 优先级 | 前置条件 | 周次 |
|---|---|---|---|---|---|---|---:|
| P0-01 | 工程与迁移底座 | BE-FND-001~012、BE-QA-001~002 | 建工程、Docker、75 表迁移、统一响应、trace、OpenAPI、加密和测试基线。 | 先拆 V1-V5，Testcontainers 验证空库迁移；再建立错误/ID/时间/金额组件；同步建立单元测试基线和迁移约束测试，最后接入 Actuator。 | P0 | 无 | 1-2 |
| P0-02 | 身份与权限闭环 | BE-AUTH-001~007 | 让游客、消费者和后台角色可安全访问各自 API。 | SecurityFilterChain + JWT + RBAC + ownerId；refresh token hash 和地址加密；用 MockMvc 做越权测试。 | P0 | P0-01 | 2-3 |
| P0-03 | 商品主数据 | BE-CAT-001~007 | 形成分类、商品、SKU、媒体、上下架和公开详情。 | 聚合事务写 MySQL；条件状态机；商品变更在同一事务写 Outbox；公开读只读 ON_SALE。 | P0 | P0-02 | 3-4 |
| P0-04 | 文件能力 | BE-FILE-001~002 | 让 B04/B07 的图片和知识文件可以安全上传和访问。 | 私有桶、流式上传、MIME sniff、哈希去重、短时 URL；业务引用后禁止物理删除。 | P0 | P0-01/P0-02 | 3-6 |
| P0-05 | 库存与购物车 | BE-FUL-001~003、BE-TRADE-001/003 | 让商品能够加入购物车并完成实时结算校验。 | 库存行条件更新/乐观锁；购物车读取重新校验 SKU/库存/价格；previewToken 短 TTL。 | P0 | P0-02/P0-03 | 4 |
| P0-06 | 订单与模拟支付 | BE-TRADE-004~008 | 完成幂等建单、支付、订单状态、取消和确认收货。 | 按 SKU 顺序锁库存；订单/项/地址/日志/流水/Outbox 同事务；支付和回调幂等。 | P0 | P0-05 | 4-5 |
| P0-07 | 履约闭环 | BE-FUL-004~006 | 完成待履约、拣货、发货、扣库存和物流时间线。 | 仓库数据范围 + 状态机；发货事务同时推进 shipment/order/inventory/event；外部物流事件先校验。 | P0 | P0-06 | 5 |
| P0-08 | 商品搜索读模型 | BE-SEARCH-001~006 | 让 C02/C03/B05 可检索、筛选和诊断。 | 建 mapping/alias；Outbox worker 幂等 upsert；BM25+kNN+RRF；ES 故障明确返回 503。 | P0 | P0-03、P0-01 | 5-8 |
| P0-09 | 知识入库 | BE-KB-001~007 | 让运营上传资料并获得可检索 ACTIVE 版本。 | MinIO→Tika/PDFBox→切分→外部 Embedding API→ES；阶段任务和失败重试；按模型契约校验维度与页码。 | P0 | P0-04、P0-01 | 6-8 |
| P0-10 | RAG-only | BE-KB-008/009、BE-RAG-001~010 | 完成有证据回答、无证据拒答、引用和 SSE 流式输出。**BE-RAG-001 持久化边界、BE-RAG-002 规则路由边界和 BE-RAG-006 SSE 契约边界已完成，完整 RAG-only 仍未完成。** | 意图路由→BM25/kNN→RRF/证据门禁→Prompt→ChatClient；SSE 独立线程池；短事务保存 trace。 | P0 | P0-08/P0-09 | 8-10 |
| P0-11 | P0 治理与验收 | BE-OPS-001/004~007、BE-CS-001、BE-AUTH-008 | 支撑后台工作台、健康、任务、审计、咨询队列和 P0 权限管理。 | 角色化聚合 API；health 分层探活；审计追加写；任务重试必须幂等。 | P0 | P0-02/P0-08/P0-10 | 9-10 |
| P1-01 | 售后与异常 | BE-TRADE-002/009、BE-FUL-007、BE-FILE-003 | 完成售后申请、异常订单、转客服和模拟退货入库。 | 校验售后时间窗和数量；事件追加；异常暂停/恢复与库存协作；不接真实退款。 | P1 | P0-06/P0-07/P0-11 | 10-12 |
| P1-02 | 客服与评测 | BE-CS-002~006、BE-OPS-002 | 接管会话、反馈标注、FAQ、黄金集和质量报表。 | active session 唯一约束；客服消息复用会话顺序；评测冻结模型/Prompt/索引版本。 | P1 | P0-10/P0-11 | 10-12 |
| P1-03 | MCP 实时工具 | BE-MCP-001~008、BE-OPS-003 | 接入三个只读工具并增强混合问答。 | 独立 MCP Server→受控业务 API；Schema/ownerId/time 校验；3 秒超时、熔断、脱敏和审计。 | P1 | P0-02/P0-06/P0-07/P0-10 | 11-13 |
| P1-04 | 质量与交付 | BE-QA-003~012 | 完成性能、安全、故障注入、E2E、部署和答辩证据。 | Testcontainers + JMeter + 依赖 Stub；以 AC-E2E 和 NFR 指标阻断发布。 | P0/P1 | P0-01~P1-03 | 13-14 |
| P2-01 | 缓冲增强 | BE-AUTH-009、BE-OPS-008 或一个低风险扩展 | 只选一个增强项，不改变 P0/P1 契约。 | 先评估剩余缺陷和论文价值，独立迁移/验收，禁止挤占主链路。 | P2 | P1-04 | 15-16 |

### 3.2 阶段依赖关系

```mermaid
flowchart TD
    P001["P0-01 工程/迁移/契约"] --> P002["P0-02 身份/RBAC"]
    P002 --> P003["P0-03 商品主数据"]
    P001 --> P004["P0-04 文件能力"]
    P003 --> P005["P0-05 库存/购物车"]
    P004 --> P009["P0-09 知识入库"]
    P005 --> P006["P0-06 订单/支付"]
    P006 --> P007["P0-07 履约/物流"]
    P003 --> P008["P0-08 商品搜索"]
    P008 --> P010["P0-10 RAG-only"]
    P009 --> P010
    P002 --> P011["P0-11 P0治理"]
    P006 --> P011
    P010 --> P011
    P006 --> P101["P1-01 售后/异常"]
    P007 --> P101
    P010 --> P102["P1-02 客服/评测"]
    P011 --> P102
    P010 --> P103["P1-03 MCP"]
    P007 --> P103
    P102 --> P104["P1-04 质量/交付"]
    P103 --> P104
    P104 --> P201["P2-01 缓冲增强"]
```

## 4. 关键业务功能图与实现步骤

### 4.1 登录、刷新与权限校验

```mermaid
sequenceDiagram
    participant C as 前端
    participant A as Auth API
    participant S as Spring Security
    participant R as Redis
    participant DB as MySQL

    C->>A: POST /auth/login(account,password)
    A->>R: 校验账号/IP限流
    A->>DB: 查询 username/mobile_hash
    A->>A: BCrypt 校验与锁定判断
    A->>DB: 写 session token_hash、登录审计
    A-->>C: access token + HttpOnly refresh Cookie
    C->>S: Bearer access token + 请求
    S->>DB: 加载/校验角色权限
    S->>A: 注入 principal(ownerId,roles,permissions)
    A->>DB: 对象归属校验
    A-->>C: 脱敏 DTO 或 401/403
```

实现顺序：

1. 先完成 `sys_user/sys_auth_session` 和错误码，再接入 JWT；不能先把用户信息写死在 Token 中而没有会话撤销能力。
2. refresh endpoint 只接受 HttpOnly Cookie，轮换成功后使旧 session ROTATED；旧 token 重放撤销同 family。
3. `@PreAuthorize` 只做权限点检查，订单/地址/会话还必须显式调用 owner policy；后台仓储 API 追加 warehouse scope。
4. 所有 401/403 响应使用统一 JSON 和 traceId；不能把数据库是否存在对象暴露为越权枚举漏洞。

### 4.2 下单、库存和支付

```mermaid
flowchart TD
    A[提交结算] --> B{登录/地址有效?}
    B -- 否 --> E1[返回 401/INVALID_ARGUMENT]
    B -- 是 --> C[读取 MySQL SKU/价格/库存]
    C --> D[生成 previewToken 与快照]
    D --> F[POST /api/orders + Idempotency-Key]
    F --> G{幂等键已处理?}
    G -- 是 --> H[返回原 orderId/金额]
    G -- 否 --> I[按 skuId 升序锁库存行]
    I --> J{available >= quantity?}
    J -- 否 --> K[事务回滚并返回 OUT_OF_STOCK]
    J -- 是 --> L[reserved_qty + quantity]
    L --> M[写 order/order_item/order_address]
    M --> N[写 inventory_log/status_log/outbox]
    N --> O[提交事务，PENDING_PAYMENT]
    O --> P[模拟支付]
    P --> Q{支付结果}
    Q -- SUCCESS --> R[PAID]
    Q -- CANCEL/失败 --> S[释放预占，CANCELLED/FAILED]
```

核心实现要求：

- 建单必须重新读取 MySQL，previewToken 不能成为价格和库存事实。
- 所有 SKU 按固定顺序锁定，减少多商品订单死锁；条件更新影响行数为 0 即返回冲突/缺货。
- `order + order_item + order_address + inventory_log + order_status_log + outbox` 必须同一事务提交。
- 支付接口只允许 PENDING_PAYMENT，使用 payment idempotency key；重复回调返回第一次结果。
- 取消和释放库存必须同一事务；发货后取消直接返回 INVALID_STATE。

### 4.3 商品发布与 ES 同步

```mermaid
sequenceDiagram
    participant O as 商品运营
    participant API as Catalog API
    participant DB as MySQL
    participant OB as Outbox Worker
    participant ES as Elasticsearch
    participant Q as Admin Query

    O->>API: 保存/发布商品(version)
    API->>DB: 校验分类/SKU/主图与状态
    API->>DB: 商品事务 + outbox(eventVersion)
    API-->>O: productVersion + jobId
    OB->>DB: SKIP LOCKED 抢占任务
    OB->>API: 读取稳定商品 DTO
    OB->>ES: upsert product doc(version)
    ES-->>OB: 成功/失败
    OB->>DB: 更新 index_job、ES version、重试信息
    Q->>DB: 读取 MySQL/ES 版本差异
    Q-->>O: SYNCED/RETRY/FAILED
```

实现要点：

1. 业务事务永远先提交 MySQL，ES 失败不能回滚商品发布；前台显示同步状态。
2. Worker 处理事件时比较目标版本，旧事件直接标记跳过，防止乱序消息覆盖新文档。
3. 单商品重建和全量重建共用 `ops_index_job`，全量重建采用新索引+校验+别名切换，不在旧别名上边删边写。
4. 搜索读模型不得作为成交价格、库存或订单状态来源；商品索引字段带 version 便于对账。

### 4.4 知识入库与版本发布

```mermaid
flowchart LR
    U[上传文件] --> M[MinIO 私有对象]
    M --> S[knowledge_source/version=UPLOADED]
    S --> J[ops_index_job]
    J --> P[PARSE Tika/PDFBox]
    P --> T[SPLIT 800/120]
    T --> E[EMBED 外部 Embedding API dims=契约配置]
    E --> W[WRITE_ES knowledge_chunk]
    W --> V[VERIFY 数量/hash/page/version]
    V --> A{校验通过?}
    A -- 否 --> F[FAILED/NEEDS_REVIEW + 可重试]
    A -- 是 --> X[ACTIVE 版本/knowledge_active 别名]
    X --> R[RAG 检索]
```

实现顺序：

- 先完成受理和任务状态，再实现解析，最后接入 Embedding；上传接口不能同步等待模型。
- 每个分片必须带 sourceId、knowledgeVersionId、productId、sourceType、page 和 contentHash。
- 向量维度、ES mapping、模型 profile 三处必须一致；维度不符直接 FAILED，不写半成品。
- ACTIVE 切换与旧版本停用在 MySQL 事务内完成，ES 通过任务完成；RAG 查询过滤 ACTIVE 别名/版本。
- 重试必须从最近阶段继续，重复 contentHash 不产生第二套分片；历史 citation 保存 quote/version 快照。

### 4.5 RAG-only 问答

```mermaid
sequenceDiagram
    participant C as 前端 SSE
    participant R as RAG Orchestrator
    participant ES as ES BM25/kNN
    participant P as Prompt/ChatModel
    participant DB as MySQL

    C->>R: POST chat/stream(message,sessionId,productIds,mode)
    R->>DB: 创建/校验 session、USER message、trace
    R-->>C: accepted(traceId,messageId)
    R-->>C: status RETRIEVING
    R->>ES: 并行 BM25 + kNN + metadata filter
    ES-->>R: candidates
    R->>R: RRF + threshold 0.72 + evidence gate
    R-->>C: retrieval(count,duration)
    alt 无可靠证据
        R-->>C: error(RAG_NO_EVIDENCE,traceId)
        R->>DB: message=COMPLETED/拒答 + trace
    else 有证据
        R->>P: question + evidence + constraints
        R-->>C: token* / citation*
        P-->>R: done/error
        R-->>C: done(status,duration,traceId)
        R->>DB: assistant message + citations + hits + trace
    end
```

实现要点：

1. 检索和生成阶段不能持有数据库事务；每个阶段短事务写状态或指标。
2. citation 必须来自本次候选，包含 source、page、productId、version；无证据时不生成商品价格、库存或政策结论。
3. `SseEmitter` 使用有界线程池；客户端断开后取消模型订阅，5 秒内标记 CANCELLED 或记录取消。
4. eventId/sequence/messageId 允许前端去重；终态只能发送一次 done 或 error。

### 4.6 RAG + MCP 混合问答

```mermaid
flowchart TD
    Q[用户问题] --> I{Intent/Risk Router}
    I -- 知识 --> K[ES 混合检索]
    I -- 实时/混合 --> K
    I -- 实时/混合 --> T[选择白名单工具]
    T --> C[JWT/ownerId/角色/Schema 校验]
    C --> S[mall-ops-mcp]
    S --> D[受控商品/订单/物流服务]
    D --> V[结果字段/时间戳/时效校验]
    K --> E[证据包]
    V --> E2[实时工具结果]
    E --> P[Prompt 分区组装]
    E2 --> P
    P --> G[ChatModel]
    G --> O[SSE 引用+时间戳+traceId]
    C -->|拒绝/超时| F[DEGRADED，不猜测]
    F --> O
```

工具调用规则：

- `getProductRealtimeInfo` 返回当前展示价、库存、促销、source、timestamp；缓存最多 5-15 秒。
- `getOrderStatus` 必须由主应用再次检查 orderId 与当前用户归属；返回脱敏订单阶段，不返回地址和手机号。
- `estimateDelivery` 只接收 regionCode+skuId，返回 serviceable、日期范围、source、timestamp。
- 工具超时硬上限 3 秒，失败进入 `MCP_TOOL_TIMEOUT` 或 `MCP_TOOL_DENIED`，RAG 可以继续输出静态可靠内容，但必须声明实时信息不可用。

## 5. 数据、接口与模块执行清单

### 5.1 数据库实施顺序

| 顺序 | Flyway/数据任务 | 关键表 | 验收 |
|---:|---|---|---|
| 1 | V1 字典、身份、RBAC、文件和配置 | `sys_dict_*`、`sys_user*`、`sys_role*`、`sys_auth_session`、`sys_file_object`、`sys_config` | 空库迁移；约束、索引、角色权限和敏感字段检查。 |
| 2 | V2 商品、购物车、订单、支付、库存、履约 | `mall_category` 至 `mall_after_sale*` | 状态 CHECK、FK、默认地址/活动购物车唯一、库存不为负。 |
| 3 | V3 知识、RAG、模型、Prompt、MCP | `ai_*` | ACTIVE 版本唯一；向量不进 MySQL；trace/citation 可追溯。 |
| 4 | V4 客服、评测、Outbox、索引任务、告警 | `cs_*`、`ai_eval_*`、`ops_*` | 任务可重试；审计追加写；权限和二次确认。 |
| 5 | V5 基线字典和演示数据 | 字典、角色、权限、模型、Prompt、三个 MCP 工具 | 重复启动不重复插入；演示账号不使用明文密码。 |

### 5.2 API 开发顺序

1. 先冻结统一响应、错误码、分页、时间、金额和 traceId，再实现 Auth API。
2. Auth 完成后实现目录读 API和后台目录写 API，再由 Search 读取 catalog 应用服务装配 ES 文档。
3. Inventory 应用服务先于订单预览和建单；订单模块只能调用库存服务，不直接写库存 Mapper。
4. 交易 API 完成并通过幂等/状态机测试后，才开放履约 API和 MCP order/status 工具。
5. Knowledge API 先实现受理和任务查询，再实现解析/Embedding/ES；RAG API 只能读取 ACTIVE 版本。
6. SSE 契约完成后再接模型；MCP 最后通过 RAG 编排器接入，不让 Controller 直接调用工具。
7. 后台缺口 API 在对应 UI 进入联调前必须有 OpenAPI、权限点、错误场景和 Testcontainers/Mock 测试。

### 5.3 必须补齐的 API 契约

| 缺口 | 影响页面 | 后端动作 | 冻结时间 |
|---|---|---|---:|
| 刷新 Cookie、权限字段、注销 | A01/A02/C13/C16/B00 | 修订 AUTH-003/004，明确 Cookie、Origin、token family 和 P2 注销。 | 第 2 周 |
| 工作台摘要 | B01 | 新增 `GET /api/admin/dashboard`，按角色聚合 counts/health，支持局部失败。 | 第 8 周 |
| 分类/品牌/属性读写 | B02 | 新增管理 CRUD、树查询、启停用和引用阻断错误。 | 第 3 周 |
| 管理商品查询 | B03/B04 | 补充 admin product page/detail、审核动作和 SKU/media/version DTO。 | 第 3 周 |
| 知识 source/chunk/version | B06-B08 | 补充列表、分块预览、版本列表、回滚和任务详情。 | 第 6 周 |
| 库存/异常/退货 | B09-B13 | 补充 inventory page、异常操作和退货入库；明确仓库数据范围。 | 第 8-10 周 |
| 客服消息流 | B14/B15 | 补充 conversation detail、reply、release/transfer、增量 cursor/SSE。 | 第 10 周 |
| FAQ/反馈/评测 | B16-B19 | 补充列表、发布、问题更新、dataset/case/run/result。 | 第 9-10 周 |
| 模型/Prompt/MCP 策略 | B22/B23 | 新增档案/版本/Schema/角色/timeout/redaction 接口。 | 第 11 周 |
| 售后凭证 | C10 | 定义 fileId 绑定、预览、删除和生命周期。 | 第 10 周 |
| SSE 扩展事件 | C11/C12 | 以 `contracts/assistant-chat.md` 和 `contracts/sse-reconnect.md` 为准，冻结 eventId、seq、status、citations、toolCalls、error、done、取消和重试规则。 | 第 2 周 |

## 6. 技术难点、风险与应对

| 风险 ID | 技术难点/风险 | 可能后果 | 应对方案 | 触发的停线条件 |
|---|---|---|---|---|
| R-01 | 75 表 DDL 一次性迁移失败或 FK 顺序错误 | 应用无法启动，后续 Mapper 全部阻塞。 | V1-V5 分批、Testcontainers 空库迁移、禁止 `ddl-auto`；每周验证恢复。 | 空库迁移不能重复通过。 |
| R-02 | 订单与库存并发一致性 | 超卖、重复扣减、死锁、金额错误。 | 固定 SKU 锁序、条件更新、幂等键、库存流水和并发测试；不接受前端金额。 | 任一并发场景库存为负或订单不可对账。 |
| R-03 | Outbox/ES 最终一致性 | 搜索显示旧商品或 RAG 使用旧知识。 | 版本字段、SKIP LOCKED、旧事件跳过、指数退避、别名切换、B05 差异可见。 | 旧事件覆盖新版本或失败任务不可重试。 |
| R-04 | Embedding/ES mapping 维度不一致 | 知识任务批量失败或检索报错。 | 从模型契约读取维度；启动、建索引、批量写入三次校验；模型变更创建新索引并回归。 | 任一向量维度未经校验写入。 |
| R-05 | SSE 线程和客户端断开 | 线程泄漏、模型继续生成、JVM OOM。 | 有界线程池、SseEmitter timeout、订阅取消、5 秒清理、AI 并发 2-5。 | 断开后生成未停止或普通 API 被拖垮。 |
| R-06 | RAG 幻觉/提示词注入 | 错误商品信息、动态事实幻觉、工具越权。 | Evidence Gate、来源引用、输入/文档/工具分区、无证据拒答、MCP Schema/ownerId。 | 无证据返回确定价格/库存/政策。 |
| R-07 | MCP 工具越权或脏数据 | 用户看到他人订单或错误实时库存。 | 独立 Server、服务 JWT、二次 owner check、最小字段、timestamp、3 秒超时、审计。 | 他人 orderId 成功返回或非白名单工具执行。 |
| R-08 | PII 泄露 | 地址/手机号/Token 出现在 DB、日志、ES 或工具审计。 | AES-GCM/HMAC、脱敏 DTO、私有桶、日志扫描、禁止完整 Prompt/工具结果落库。 | 安全扫描发现明文敏感字段。 |
| R-09 | 外部模型 API 限流、超时或预算不足 | RAG 首 token/完整响应超时，影响答辩。 | 外部调用超时、指数退避、熔断、并发隔离、预算计数和可靠检索摘要降级；普通商城独立线程池。 | 连续失败未降级，或 AI 负载导致普通 API 错误率超过 1%。 |
| R-10 | 后台 API 缺口和前后端字段漂移 | 页面只能用假数据，末期大规模返工。 | 第 2 周 OpenAPI；所有缺口按截止周冻结；契约测试和破坏性变更评审。 | P0 页面进入联调仍无契约。 |
| R-11 | 模块边界被绕过 | 订单/管理接口直接改他域表，无法审计和测试。 | 应用服务接口、ArchUnit、Mapper 包可见性、代码评审禁止跨域直接 SQL。 | 出现跨域 Mapper 写入事实表。 |
| R-12 | 任务范围膨胀 | P0/RAG 主链路延期。 | P1/P2 后置；真实支付/退款/推荐/多代理明确排除；每周只接受有验收编号的变更。 | P0 退出条件未达成却新增 P2。 |

## 7. 开发完成门槛

### 7.1 任务 Done 标准

每个阶段或原子任务必须同时满足：

1. 业务逻辑、状态机、输入输出和异常码有实现和 OpenAPI 示例；
2. 领域写操作经过事务、权限、对象归属、幂等和乐观锁校验；
3. 数据库约束、索引、字典、表所有权与设计说明一致；
4. 至少覆盖一个成功、一个业务拒绝、一个重复请求和一个外部依赖失败测试；
5. traceId 能串联 API、MySQL、Redis、ES、外部模型 API、MCP 和异步任务；
6. 日志、AI trace、MCP audit 和错误详情完成脱敏；
7. 失败任务可重试，非幂等外部写操作不自动重试；
8. 对应 UI 页面可以显示正常、加载、空态、权限不足、业务冲突和降级状态。

### 7.2 P0 退出条件

| 退出点 | 必须证明 |
|---|---|
| P0-A 商城 | 注册/登录→商品→搜索→购物车→预览→幂等订单→模拟支付→发货→确认收货；库存和订单可对账。 |
| P0-B RAG | 至少 100 条中文资料可追踪入库；至少 20 条标准问题有来源回答；无证据拒答；SSE 断线可取消。 |
| P0-C 治理 | RBAC/ownerId、健康、任务、审计和 trace 可查询；ES/外部模型 API 故障不造成交易白屏。 |
| P0-NFR | 搜索 p95≤500ms、普通 API p95≤800ms/20 并发、RAG 首 token≤3s/完整≤15s、上传受理≤2s，或有实测偏差说明和缓解措施。 |

### 7.3 最终后端演示路径

```text
注册/登录 → 商品发布 → Outbox/ES 同步 → 搜索/详情
→ 购物车/预览 → 幂等建单/库存预占 → 模拟支付 → 发货/物流
→ 知识上传 → 解析/分块/Embedding → ACTIVE/检索
→ RAG SSE/引用/拒答 → MCP 实时工具/超时降级
→ 客服/FAQ/评测 → 配置/健康/审计/traceId
```

最终演示至少准备：ES 首次写失败、外部模型 API 超时/429、MCP 超时、重复建单、并发库存不足、越权订单、知识无证据和非法状态跳转。后端交付的目标不是“接口返回 200”，而是交易事实一致、AI 结论可追溯、实时工具受控、失败能够恢复或明确降级。

## 8. 追踪索引

| 追踪方向 | 对应章节/文件 |
|---|---|
| 原子任务 → 阶段任务 | 本文第 1.1、3.1；详细字段、页面和周次见后端任务拆分文档。 |
| 模块 → 业务逻辑 | 本文第 2 章给出输入、处理、输出、事务和数据所有权。 |
| 页面 → 后端服务 | 本文第 5.2 和后端任务拆分文档第 4 章覆盖全部 44 个 UI 页面。 |
| 数据库 → 迁移 | 本文第 5.1；完整表字段与 FK 以数据库设计和 DDL 为准。 |
| 阶段 → 依赖/顺序 | 本文第 3.1、3.2 和第 8 周计划。 |
| 阶段 → 验收 | 本文第 7 章与 SRS 的 AC/NFR 编号对应。 |

本计划的执行顺序固定为：工程与迁移 → 身份权限 → 商品目录/文件 → 库存/购物车/订单 → 履约 → 商品搜索 → 知识入库 → RAG-only → P0 治理 → 客服/售后/评测 → MCP → 性能安全与交付。任何任务不得通过绕过领域服务、信任客户端金额、跳过对象归属或让模型生成动态事实来缩短路径。
