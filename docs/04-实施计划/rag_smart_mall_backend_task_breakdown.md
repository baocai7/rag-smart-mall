# RAG 智能购物商城后端开发任务拆分与推进方案

> 文档视角：后端开发工程师
> 编制日期：2026-08-07
> 执行周期：16 周
> 依据文档：[UI 设计说明书](/Users/ahs/Documents/毕设/docs/07-UI设计/rag_smart_mall_ui_design.md)、[产品需求说明书](/Users/ahs/Documents/毕设/docs/02-需求与产品/rag_smart_mall_product_requirements.md)、[软件需求规格说明书](/Users/ahs/Documents/毕设/docs/02-需求与产品/rag_smart_mall_srs.docx)、[项目功能分配方案](/Users/ahs/Documents/毕设/docs/02-需求与产品/rag_smart_mall_function_allocation.md)、[数据库设计说明书](/Users/ahs/Documents/毕设/docs/03-架构与技术方案/rag_smart_mall_database_design.md)、[完整 DDL](/Users/ahs/Documents/毕设/docs/08-数据库脚本/rag_smart_mall_schema.sql)、[技术方案](/Users/ahs/Documents/毕设/docs/03-架构与技术方案/rag_smart_mall_technical_plan.md)

## 1. 审阅结论与后端范围

### 1.1 当前状态

当前工作区仍处于文档和数据基线阶段，未发现 `pom.xml`、`src/main` 或 `src/test` 等后端工程文件。数据库 DDL 已定义 75 张 MySQL 表，其中 `sys_` 13 张、`mall_` 32 张、`ai_` 24 张、`cs_` 2 张、`ops_` 4 张；DDL 未使用触发器、存储过程和物理分区，因此订单、库存、知识版本、客服接管等跨表规则必须由 Spring 领域服务事务实现。

项目经理分配给后端的主要工作包为：

| 工作包 | 后端责任 | 对应模块 | 交付边界 |
|---|---|---|---|
| W03 商城领域后端 | Auth、Catalog、Search API、Cart、Order、Mock Payment、Inventory、Shipment、After-sale | M01-M05 | MySQL 是交易事实源；金额重算、状态机、幂等和 Outbox 必须在服务端落实。 |
| W04 RAG/知识后端 | 文件上传、解析、切分、Embedding、知识索引、检索、Prompt、SSE、引用、评测 | M06-M07、M09 | 只有 ACTIVE 知识进入检索；无证据拒答；向量只写 ES。 |
| W05 MCP/平台后端 | MCP Client/Server、三个只读工具、配置、权限、Schema、超时、脱敏、审计 | M08、M10 | 不开放 SQL/Shell/任意 URL 或写工具；工具结果不能修改交易事实。 |
| W06 测试与运维 | Flyway、Docker Compose、契约/集成/并发/安全/性能测试、监控和演示数据 | M10-M11、全部横切模块 | P0 验收不过不得以 P1/P2 功能代替。 |

### 1.2 优先级执行口径

| 级别 | 后端完成口径 | 计划窗口 |
|---|---|---:|
| P0 | API、事务、权限、数据库约束、异常码、集成测试和可观测性全部可验收；核心链路可在 Docker 环境复现。 | 第 1-10 周完成主体，第 13-14 周验收。 |
| P1 | 在 P0 主链路稳定后交付 MCP、客服接管、知识回滚、售后、评测和高级治理。 | 第 10-13 周。 |
| P2 | 只作为缓冲增强，不影响冻结接口和核心数据。 | 第 15-16 周择一。 |

文档中存在 MCP 优先级冲突：SRS 的 `SCOPE-003` 标为 P0，而产品需求、UI 和项目经理方案将 M08 标为 P1。后端按项目经理最新排期执行：第 6-10 周先交付 RAG-only，第 11-13 周再接入三个只读 MCP 工具。SRS 应同步修订范围标签；MCP 的权限、Schema、超时和审计标准不因降为 P1 而降低。

### 1.3 审阅后的关键决策

| 决策 ID | 决策 | 原因与影响 |
|---|---|---|
| BE-D-001 | 采用同一仓库、两个可执行进程 | `smart-mall-app` 是模块化单体；`mall-ops-mcp` 是独立 MCP Server。除 MCP 外不拆微服务。 |
| BE-D-002 | 75 张表分批迁移、按需实现 Mapper | DDL 是完整基线，不代表第 1 周生成 75 套 CRUD；按模块迭代创建领域代码，P2 评价表只迁移不开放 API。 |
| BE-D-003 | 单体内部按业务模块组织，不按全局 Controller/Service/Mapper 分层 | 避免订单直接修改库存表、RAG 直接修改知识版本等跨域耦合。 |
| BE-D-004 | REST 写 MySQL，Outbox 异步同步 ES | ES 和 Redis 均为可重建副本；业务事务不等待 ES 成功。 |
| BE-D-005 | refresh token 使用受限 HttpOnly Cookie | access token 由登录/刷新响应返回；refresh token 明文不进入浏览器存储、日志或数据库，数据库只保存哈希。 |
| BE-D-006 | POST SSE 使用明确事件协议 | 后端使用 Spring MVC `SseEmitter`；前端通过 fetch 流读取。事件顺序、messageId、traceId、取消和错误必须在联调前冻结。 |
| BE-D-007 | 不在长事务中调用 ES、外部模型 API、MinIO 或 MCP | 外部调用与数据库状态分阶段执行，避免模型流式响应长期占用连接和行锁。 |
| BE-D-008 | P0 后台页面必须补齐读 API | 现有 SRS 偏重写接口，无法完整支撑 B01-B25；缺失契约在第 5 章列为后端任务。 |

## 2. 后端技术与架构方案

### 2.1 技术栈冻结

| 能力 | 明确选型 | 后端使用边界 |
|---|---|---|
| 语言/构建 | Java 21 LTS + Maven 3.9 | 锁定版本，不使用 SNAPSHOT；编译开启参数名和严格告警。 |
| Web | Spring Boot 3.4.5 + Spring MVC | REST 使用同步 MVC；AI 流式接口使用 `SseEmitter`，不为单一 SSE 引入 WebFlux。 |
| 安全 | Spring Security 6 + JWT + BCrypt + RBAC | URL 权限、方法权限和对象归属三层校验；管理员权限不能绕过领域状态机。 |
| 持久化 | MyBatis-Plus 3.5.x + 显式 SQL + Flyway | 简单 CRUD 使用 MP；复杂查询、条件更新、锁和游标分页使用 XML/显式 SQL。 |
| 事务库 | MySQL 8.0.36 | UTC、InnoDB、`utf8mb4_0900_ai_ci`；订单、库存、权限、版本和审计事实源。 |
| 缓存/限流 | Redis 7.2 | 刷新撤销缓存、限流、短 TTL DTO、预览 token、AI 信号量；不保存唯一交易事实。 |
| 文件 | MinIO | 私有桶；文件先进入 UPLOADING，校验成功后置 ACTIVE；关系保存在 `sys_file_object`。 |
| 检索 | Elasticsearch 8.15.3 + IK | `product_v*`/`product_read` 与 `knowledge_chunk_v*`/`knowledge_active`；BM25、kNN、RRF。 |
| AI | Spring AI 1.0.0 + 外部 Chat/Embedding API | 供应商和模型由 `contracts/model-provider.md` 配置；启动时校验模型档案、mapping 和实际维度。 |
| 文档处理 | Apache Tika 2.9.x + PDFBox 3.x | 解析 PDF/DOCX/HTML/TXT；扫描件文本不足进入 NEEDS_REVIEW，不承诺 OCR。 |
| 观测 | Actuator + Micrometer + SLF4J/MDC | HTTP、ES、模型、MCP、任务均使用同一 traceId；PII/JWT/Prompt 原文不入日志。 |
| 测试 | JUnit 5 + Testcontainers + MockMvc + JMeter | MySQL/Redis/ES/MinIO 使用真实容器；外部模型 API/MCP 可使用可控 Stub 做故障测试。 |

### 2.2 工程结构

```text
backend/
├── pom.xml                         # 版本、BOM、插件与统一构建
├── smart-mall-app/                 # 主 Spring Boot 模块化单体
│   └── src/main/java/.../
│       ├── auth/                   # identity、session、RBAC、address
│       ├── file/                   # MinIO 与 sys_file_object
│       ├── catalog/                # category、brand、product、sku
│       ├── search/                 # ES product、Outbox、检索
│       ├── trade/                  # cart、order、payment
│       ├── fulfillment/            # inventory、shipment、after-sale
│       ├── knowledge/              # source/version/chunk/FAQ/index job
│       ├── rag/                    # session/retriever/prompt/SSE/trace
│       ├── mcp/                    # MCP client、工具编排和策略
│       ├── support/                # ticket、quality issue、evaluation
│       ├── admin/                  # config、health、audit、maintenance
│       └── shared/                 # 错误、响应、ID、时间、加密、trace
├── mall-ops-mcp/                   # 第 11 周加入的独立只读 MCP Server
└── deploy/                         # Docker Compose、配置模板和初始化说明
```

每个业务模块内部可使用 `api/application/domain/infrastructure` 四层，但禁止建立全项目共享的巨型 `service` 或 `mapper` 包。模块只能通过应用服务接口协作；ArchUnit 测试阻止 `rag` 直接依赖订单 Mapper、`search` 直接更新商品表、`admin` 绕过领域服务写业务表。

### 2.3 数据所有权

| 后端模块 | 拥有的表/存储 | 只读依赖 | 禁止行为 |
|---|---|---|---|
| auth | `sys_user`、`sys_role`、`sys_permission`、用户角色/权限、`sys_auth_session`、`sys_user_address`、`sys_user_warehouse` | 审计服务 | 其他模块直接查询手机号密文或修改角色。 |
| file | `sys_file_object`、MinIO 私有桶 | 当前用户和业务对象归属 | Controller 直接返回永久公开对象 URL。 |
| catalog | `sys_dict_*`、分类/品牌/属性、商品/SKU/规格/媒体/促销 | file、auth | 直接写 ES；修改订单快照。 |
| search | `mall_search_term`、`mall_search_log`、ES product 读模型 | catalog DTO、ops 任务 | 把 ES 价格/库存当成交事实。 |
| trade | 购物车、订单、订单地址/项/状态、支付 | catalog、inventory、auth | 接受客户端金额；越权读订单；直接推进发货状态。 |
| fulfillment | 仓库、库存/流水、发货/事件、异常、售后 | trade 快照、auth 仓库范围、file | 修改商品售价或支付成功记录。 |
| knowledge | 知识源/版本/分片登记、FAQ、MinIO knowledge、ES knowledge | catalog、file、ops 任务 | 将 FAILED/DISABLED 版本加入 ACTIVE 检索。 |
| rag | 会话、消息、引用、反馈、trace、retrieval hit | search、knowledge、Prompt、MCP 结果 | 保存完整 Prompt/PII；无证据生成确定事实。 |
| mcp | MCP 工具/版本/角色/调用审计、短 TTL 缓存 | 受控实时查询服务 | 直连任意 SQL/Shell/URL；跳过 ownerId。 |
| support | `cs_ticket*`、质量问题、评测数据集/运行/结果 | rag trace、knowledge | 修改库存、支付、模型密钥。 |
| admin/ops | `sys_config`、`sys_audit_log`、`ops_*`、模型/Prompt 档案 | 各模块摘要与健康 | 以管理员接口绕过订单/库存/知识状态机。 |

`ops_outbox_event` 和 `ops_index_job` 由 admin/ops 模块拥有持久化实现，catalog、search、knowledge 只能通过任务应用服务创建或查询，不能各自复制 Mapper。

### 2.4 统一技术规则

1. **API**：基础路径 `/api`；成功响应和错误响应都含 `traceId` 与带时区时间；创建返回 201，删除可返回 204，业务错误使用匹配的 4xx/5xx。
2. **ID**：表主键由应用生成 Snowflake BIGINT；订单号、支付号、工单号和任务号使用独立业务编号；trace/event 使用 ULID，不暴露数据库自增策略。
3. **时间**：MySQL 会话固定 UTC，Java 使用 `Instant`/`OffsetDateTime`；API 转换为 ISO 8601，禁止用服务器默认时区隐式转换。
4. **金额**：领域对象和 DTO 使用 `BigDecimal`，数据库使用 `DECIMAL(12,2)`；禁止 `double` 参与价格、支付或统计。
5. **乐观锁**：商品、SKU、配置、工单等更新必须带旧 `version`；影响行数为 0 返回 `CONFLICT`。
6. **幂等**：建单、支付、库存流水、Outbox、索引任务各自拥有唯一幂等键；只靠前端按钮防连点不算完成。
7. **PII**：手机号、收货人、地址使用 AES-256-GCM；手机号唯一查询使用 HMAC-SHA-256；密钥从环境/秘密管理注入并版本化。
8. **审计**：后台写操作、权限变更、状态流转、工具调用和高风险任务追加审计；审计、库存流水和事件表不提供普通 UPDATE/DELETE Mapper。
9. **外部调用**：MinIO、ES、外部模型 API、物流和 MCP 均设置超时；非幂等写操作不得自动重试；失败必须记录可重试状态或明确降级。
10. **分页**：公开 API 支持 page/size，size 最大 100；后台日志和大表优先使用 `(created_at,id)` 游标，避免深分页。

## 3. 后端子任务拆分

任务编号作为看板、分支、提交、接口评审和验收记录的统一标识。建议分支包含任务编号，例如 `feature/BE-AUTH-001-register`。

### 3.1 BE-FND：工程、迁移与横切基础

| 任务 ID | 具体内容 | 技术要点/交付物 | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---:|
| BE-FND-001 | 初始化 Maven 工程 | 根 BOM、`smart-mall-app`、统一插件、Java 21、Spring Boot 3.4.5、Spring AI BOM。 | P0 | 无 | 1 |
| BE-FND-002 | 建立模块边界 | 按业务包组织；定义应用服务接口；加入 ArchUnit 禁止跨模块 Mapper 访问。 | P0 | BE-FND-001 | 1 |
| BE-FND-003 | 配置体系 | local/test/prod profile、环境变量模板、配置校验、敏感配置禁止回显。 | P0 | BE-FND-001 | 1 |
| BE-FND-004 | 统一响应与异常 | `ApiResponse`、Bean Validation、`ERR-001` 至 `ERR-017` 映射、HTTP 状态和字段错误详情。 | P0 | BE-FND-001 | 1-2 |
| BE-FND-005 | trace 与日志 | 入口生成/透传 ULID traceId、MDC、响应头/响应体、SSE 终止事件；日志脱敏。 | P0 | BE-FND-004 | 1-2 |
| BE-FND-006 | OpenAPI 契约 | 分组消费者/后台 API、JWT 安全声明、分页/错误/SSE 示例、契约导出和变更检查。 | P0 | BE-FND-004 | 2 |
| BE-FND-007 | 拆分 Flyway | 将 75 表 DDL 拆为 V1-V5；保证空库一次迁移和重复启动；禁止运行时 `ddl-auto` 改表。 | P0 | MySQL | 1-2 |
| BE-FND-008 | 持久化基线 | MyBatis-Plus、类型处理器、显式 SQL 目录、乐观锁、UTC、分页和慢 SQL 开关。 | P0 | BE-FND-007 | 2 |
| BE-FND-009 | ID/时间/金额组件 | Snowflake、业务号、ULID、Clock 注入、BigDecimal 工具；测试中可固定时间与 ID。 | P0 | BE-FND-001 | 2 |
| BE-FND-010 | 加密与密钥 | AES-GCM/HMAC 组件、密文版本、TypeHandler、密钥外置、日志禁止输出密文和 JWT。 | P0 | BE-FND-003 | 2 |
| BE-FND-011 | Docker 开发底座 | MySQL、Redis、ES+IK、MinIO、外部模型 API 配置、应用网络、健康检查和数据卷说明。 | P0 | Docker | 1-2 |
| BE-FND-012 | 测试与观测基线 | JUnit/MockMvc/Testcontainers、Actuator/Micrometer、组件健康、构建时单测和覆盖率报告。 | P0 | BE-FND-001/011 | 2 |

### 3.2 BE-AUTH：身份、会话、RBAC 与账户

| 任务 ID | 具体内容 | 技术要点 | 页面/API | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| BE-AUTH-001 | 注册 | 用户名/手机号唯一、标准化 HMAC、AES 密文、BCrypt cost≥10、默认 CUSTOMER 角色。 | A02 / API-AUTH-001 | P0 | FND/数据库 | 2-3 |
| BE-AUTH-002 | 登录与锁定 | 账号查询、恒定时间密码校验、失败计数、Redis 限流、锁定窗口和审计。 | A01/B00 / API-AUTH-002 | P0 | BE-AUTH-001 | 3 |
| BE-AUTH-003 | JWT 与刷新轮换 | 短 access token、HttpOnly refresh Cookie、token hash、family rotation、旧令牌重放撤销。 | API-AUTH-003/004 | P0 | BE-AUTH-002 | 3 |
| BE-AUTH-004 | SecurityFilterChain | CORS、Cookie/Origin、无状态访问令牌、401/403 JSON、后台路径和方法安全。 | 全部私有 API | P0 | BE-AUTH-003 | 3 |
| BE-AUTH-005 | RBAC 权限服务 | 角色/权限加载、缓存、权限变更失效、`@PreAuthorize` 和内置角色保护。 | B20 / API-ADMIN-002 | P0 | BE-AUTH-004 | 3 |
| BE-AUTH-006 | 对象归属与数据范围 | 订单/地址/会话 ownerId；仓储用户 warehouseIds；客服只读脱敏摘要。 | C08/C09/C14、B09-B15 | P0 | BE-AUTH-005 | 3-5 |
| BE-AUTH-007 | 资料与地址 | 本人资料、地址 CRUD、默认地址事务、软删除、下单地址快照接口。 | C13/C14 / API-AUTH-005~008 | P0 | BE-AUTH-004 | 3-4 |
| BE-AUTH-008 | 后台用户与角色管理 | 用户查询/禁用、凭证重置、角色分配、最后管理员保护、全量审计。 | B20 / API-ADMIN-001/002 | P0 | BE-AUTH-005 | 9-10 |
| BE-AUTH-009 | 注销与隐私请求 | PENDING_DELETE 状态、禁止新交易、撤销会话、数据保留任务和非必要 PII 脱敏。 | C16 | P2 | BE-AUTH-003/007、ops | 15-16 |

### 3.3 BE-FILE：MinIO 与文件生命周期

| 任务 ID | 具体内容 | 技术要点 | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---:|
| BE-FILE-001 | 私有桶与对象客户端 | 创建 product/knowledge/after-sale/export/backup 桶；禁匿名访问；连接健康。 | P0 | MinIO/FND | 2-3 |
| BE-FILE-002 | 上传与下载服务 | multipart 流式接收、MIME+扩展名+大小白名单、SHA-256、UPLOADING→ACTIVE、短时 URL/代理下载。 | P0 | BE-FILE-001、auth | 3-6 |
| BE-FILE-003 | 失败清理与对账 | FAILED/孤儿对象清理、被业务引用时 RESTRICT、对象/元数据差异任务和审计。 | P1 | BE-FILE-002、ops | 10-12 |

### 3.4 BE-CAT：字典、目录、商品与 SKU

| 任务 ID | 具体内容 | 技术要点 | 页面/API | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| BE-CAT-001 | 字典读取与缓存 | 读取 `sys_dict_*`，按 typeCode 缓存，停用不改变历史状态，提供前后台展示字典 API。 | 全部状态页 | P0 | Flyway/Redis | 2-3 |
| BE-CAT-002 | 分类/品牌/属性管理 | 分类树无环、排序、启停用、引用阻断；品牌、属性、分类属性约束。 | B02 | P0 | RBAC | 3 |
| BE-CAT-003 | 商品聚合写入 | 商品基础信息、属性、乐观锁、草稿、审核、审计；禁止跨事务部分保存造成孤儿数据。 | B03/B04 / API-CAT-004/005 | P0 | BE-CAT-002 | 3-4 |
| BE-CAT-004 | SKU 与规格 | SKU 编码/规格 hash 唯一、价格 BigDecimal、规格组合去重、已交易 SKU 只停用。 | B04 / API-CAT-008 | P0 | BE-CAT-003 | 3-4 |
| BE-CAT-005 | 商品媒体 | 文件归属、主图条件唯一、排序、ACTIVE 文件校验、删除引用保护。 | B04 / API-CAT-007 | P0 | BE-FILE-002 | 4 |
| BE-CAT-006 | 商品状态机 | DRAFT→PENDING_REVIEW→ON_SALE→OFF_SALE；分类/主图/可售 SKU 检查；同事务写 Outbox/审计。 | B03/B04 / API-CAT-006 | P0 | BE-CAT-003~005 | 4 |
| BE-CAT-007 | 公开目录 API | 分类树、商品分页、详情聚合、只读 ON_SALE、下架 404、SKU/媒体/参数 DTO。 | C01/C02/C04 / API-CAT-001~003 | P0 | BE-CAT-006 | 3-4 |
| BE-CAT-008 | 后台查询与展示促销 | 管理列表/详情、状态/分类筛选、版本/同步摘要；促销仅展示，不参与结算事实。 | B03/B04 | P0/P1 | BE-CAT-003、search | 5/11 |

### 3.5 BE-SEARCH：商品索引、Outbox 与搜索

| 任务 ID | 具体内容 | 技术要点 | 页面/API | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| BE-SEARCH-001 | product 索引与别名 | `product_v*` mapping、IK、nested/扁平字段、模型契约维度向量、`product_read` 别名和启动校验。 | C03/B05 | P0 | ES/外部 Embedding API | 5-6 |
| BE-SEARCH-002 | 商品文档装配 | 从 catalog 查询稳定 DTO，生成反规范化文档和商品 embedding；只索引 ON_SALE。 | M02→M03 | P0 | BE-CAT-006 | 5-6 |
| BE-SEARCH-003 | Outbox 分发与索引任务 | `SKIP LOCKED` 抢占、幂等 upsert、版本防旧事件覆盖、指数退避、DEAD/FAILED 可见。 | B05/B24 | P0 | ops_outbox/index_job | 5-6 |
| BE-SEARCH-004 | 混合搜索 API | BM25+kNN 并行、RRF、品牌/分类/价格/可售过滤、排序、浅分页、搜索日志脱敏。 | C02/C03 / API-SEARCH-001 | P0 | BE-SEARCH-001~003 | 6 |
| BE-SEARCH-005 | 联想与词典 | 前缀联想最多 10 条、热门词、品牌/型号/同义词、禁用词发布。 | C01/C03 / API-SEARCH-002 | P1 | Redis/ES | 10-11 |
| BE-SEARCH-006 | 诊断与同步状态 | BM25/kNN/RRF 排名、耗时、MySQL/ES 版本、单商品重建；不返回向量原值。 | B05 / API-SEARCH-003、CAT-010 | P0 | BE-SEARCH-003/004 | 7-8 |
| BE-SEARCH-007 | 全量重建与校验 | 新索引批量构建、数量/版本校验、原子切别名、二次确认、审计和恢复。 | B05/B24 | P1 | ops maintenance | 11-12 |

### 3.6 BE-TRADE：购物车、订单与模拟支付

| 任务 ID | 具体内容 | 技术要点 | 页面/API | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| BE-TRADE-001 | 账号购物车 | 每人一个 ACTIVE 购物车；加/改/选/删；数量 1-99；读时标记下架/缺货。 | C05 / API-CART-001~004 | P0 | auth/catalog | 4 |
| BE-TRADE-002 | 游客车合并 | SKU 合并规则、失效冲突清单、幂等合并；不允许游客直接建单。 | C05 / API-CART-005 | P1 | BE-TRADE-001 | 11 |
| BE-TRADE-003 | 结算校验与预览 | 重新读取 SKU、价格、库存、地址；返回差异和短 TTL previewToken；不信任客户端金额。 | C06 / API-CART-006、ORDER-001 | P0 | inventory/address | 4 |
| BE-TRADE-004 | 幂等建单事务 | 校验 previewToken 后再查事实；按 skuId 固定顺序预占；写订单/项/地址快照/状态/库存流水/Outbox。 | C06 / API-ORDER-002 | P0 | BE-TRADE-003、BE-FUL-002 | 4-5 |
| BE-TRADE-005 | 模拟支付 | 支付号/幂等键、订单锁、PENDING_PAYMENT→PAID、成功唯一、失败/取消状态和审计。 | C07 / API-ORDER-006 | P0 | BE-TRADE-004 | 5 |
| BE-TRADE-006 | 订单查询 | 本人分页、详情聚合、金额/地址/商品快照、支付/物流/状态时间线；客服/仓储脱敏 DTO。 | C08/C09/B09 / API-ORDER-003/004/008 | P0 | ownerId/RBAC | 5 |
| BE-TRADE-007 | 取消与确认收货 | 待支付取消并幂等释放；发货后拒绝取消；SHIPPED 才能确认 COMPLETED。 | C08/C09 / API-ORDER-005/007 | P0 | BE-FUL-002/005 | 5 |
| BE-TRADE-008 | 订单状态与审计 | 统一状态机服务，合法/拒绝转换、actor/trace、状态日志；其他模块不得直接更新 `mall_order.status`。 | 全订单流程 | P0 | BE-TRADE-004 | 4-5 |
| BE-TRADE-009 | 简化售后申请 | 规则时间窗、本人订单项、数量上限、凭证 fileIds、SUBMITTED 事件；不调用真实退款。 | C10 / API-ORDER-010 | P1 | fulfillment/file | 11 |

### 3.7 BE-FUL：库存、履约、物流与退货

| 任务 ID | 具体内容 | 技术要点 | 页面/API | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| BE-FUL-001 | 仓库与库存查询 | 仓库、SKU 库存初始化、现存/预占/可售、仓库授权过滤和游标分页。 | B09/B11 | P0 | catalog/auth | 3-4 |
| BE-FUL-002 | 预占与释放 | 条件更新/乐观锁、按 skuId 锁序、库存不得为负、幂等流水与死锁有限重试。 | C06/订单事务 | P0 | BE-FUL-001 | 4 |
| BE-FUL-003 | 人工库存调整 | delta/reason/actor/trace、前后量、负数拒绝、同事务写追加流水。 | B11 / API-CAT-009 | P0 | RBAC | 5 |
| BE-FUL-004 | 待履约队列 | PAID/PICKING 队列、仓库范围、最小 PII、原子领取/拣货状态。 | B09 / API-ORDER-008 | P0 | BE-TRADE-005/006 | 5 |
| BE-FUL-005 | 发货事务 | 承运商/单号、shipment/items、扣减现存与预占、订单→SHIPPED、状态/库存/发货事件。 | B10 / API-ORDER-009 | P0 | BE-FUL-004 | 5 |
| BE-FUL-006 | 物流事件与 Mock | 事件 Schema、去重、时间顺序、内部备注隔离、消费者时间线和配送估算基础。 | C09/B10 | P0 | logistics mock | 5-6 |
| BE-FUL-007 | 异常与退货入库 | 缺货/地址/物流异常、暂停/转客服/解决；售后审核后 RETURN_IN 幂等入库和事件。 | B12/B13 | P1 | trade/support | 11-12 |

### 3.8 BE-KB：知识库与异步索引流水线

| 任务 ID | 具体内容 | 技术要点 | 页面/API | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| BE-KB-001 | 知识源与版本 API | source、version、product、sourceType、状态、hash、列表/详情和 owner/RBAC。 | B06/B08 | P0/P1 | auth/catalog | 6 |
| BE-KB-002 | 知识文件受理 | MinIO 上传、SHA-256 去重、文件版本、2 秒内返回 sourceId/jobId；解析异步。 | B07 / API-KB-001 | P0 | BE-FILE-002 | 6 |
| BE-KB-003 | 索引任务编排 | 创建 `ops_index_job`、阶段/进度、幂等键、抢占、心跳、重试和失败摘要。 | B07/B24 / API-KB-002/003 | P0 | ops | 6-7 |
| BE-KB-004 | 文档解析 | Tika/PDFBox，保留页码/标题；PDF/DOCX/HTML/TXT；短文本扫描件→NEEDS_REVIEW。 | B07 | P0 | BE-KB-003 | 7 |
| BE-KB-005 | 清洗与分块 | 统一换行/控制符、约 800 tokens、overlap 120、稳定 chunkNo/contentHash、长度上限。 | Pipeline | P0 | BE-KB-004 | 7 |
| BE-KB-006 | 批量 Embedding | 外部 Embedding API 批处理、模型契约维度校验、超时/批次重试、模型版本记录；向量不写 MySQL。 | Pipeline | P0 | 外部 Embedding API | 7-8 |
| BE-KB-007 | knowledge 索引 | mapping、IK、HNSW/cosine、元数据、bulk 写入、chunk 登记、写后数量/hash 验证。 | B07/C11 | P0 | BE-KB-005/006、ES | 8 |
| BE-KB-008 | 发布、停用与回滚 | 每来源单 ACTIVE；切换旧版、Outbox/别名/过滤一致；历史 citation 保留快照。 | B08 / API-KB-004/005 | P0/P1 | BE-KB-007 | 8/11 |
| BE-KB-009 | 诊断、重试和一致性 | 从失败阶段幂等重试；分块预览；BM25/kNN/RRF 测试；MySQL/ES 版本对账。 | B07/B08 / API-KB-006 | P0 | BE-KB-003~008 | 8-9 |
| BE-KB-010 | FAQ 版本与发布 | FAQ CRUD、审核、有效期、单 ACTIVE 版本；发布生成知识版本并触发索引任务。 | B16 / API-CS-003 | P0/P1 | BE-KB-003/008 | 10-11 |

### 3.9 BE-RAG：会话、检索、生成、SSE 与引用

| 任务 ID | 具体内容 | 技术要点 | 页面/API | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| BE-RAG-001 | 会话与消息持久化 | **已完成持久化边界、会话创建、游客→登录归属迁移和 Chat/SSE 消息受理入口**：登录 owner/游客 hash、会话号、sequenceNo、消息 PENDING/STREAMING/终态和 30 天默认过期；`POST /api/v1/assistant/sessions` 支持 JWT 用户或 HttpOnly 游客 owner cookie；`POST /api/v1/assistant/chat/stream` 已完成请求校验、owner 校验、USER/PENDING assistant 落库、accepted/status/error 和 Redis permit 生命周期接线。游客只保存 SHA-256 hash，登录后可原子绑定未过期会话并写审计。检索→证据→Prompt→Chat 主编排和真实 SSE 成功链路仍待 BE-RAG-012；游客历史读取边界由 BE-RAG-009 补齐。 | C11/C15 | P0/P1 | auth/database | 7-8 |
| BE-RAG-002 | 意图与风险路由 | **已完成 provider-independent 规则路由边界**：KNOWLEDGE/SEARCH/REALTIME_PRODUCT/ORDER/DELIVERY/MIXED/HUMAN、风险级别、商品 ID 提取、认证门禁和高风险写操作拒绝；模型意图/槽位提取、工具授权和 HTTP 仍未开放。 | C04/C11/C12 | P0 | catalog/auth | 8 |
| BE-RAG-003 | 混合知识检索 | **已完成服务层只读检索边界**：MySQL 先筛启用来源、ACTIVE 版本与完整 INDEXED 分块；ES `knowledge_active` alias 执行 BM25+kNN 并行、source/product 过滤，各取 top10 并记录耗时；商品上下文包含通用知识。命中持久化边界已由 BE-RAG-008 补齐；HTTP/SSE 和真实 Embedding 验收仍未完成。 | API-RAG-001 | P0 | search/knowledge ES | 8 |
| BE-RAG-004 | RRF 与证据门禁 | **已完成知识检索接线边界**：BE-RAG-003 的 BM25/kNN 分块按 chunkId 做 RRF；top5 后执行阈值 0.72、最多 5 个分片/500 字符引用、BM25 不冒充 cosine、跨通道投影冲突拒绝；BE-RAG-008 已落库命中和 citation。Chat/SSE、真实 Chat provider 和 HTTP 接线仍未完成。 | C11/C12 | P0 | BE-RAG-003 | 8-9 |
| BE-RAG-005 | Prompt 与 ChatClient | **已完成 provider-neutral Prompt 组装与 Chat provider 适配边界**：system/user/evidence/toolResults/constraints 分区；只接受 ACTIVE/VERIFY 证据；工具来源/时间戳校验；控制字符、分区和总上下文长度限制；新增 OpenAI-compatible Chat completion/SSE 增量端口、配置和安全契约测试。ACTIVE Prompt 版本读取、ChatClient→SseEmitter/HTTP 接线仍未完成，真实供应商 smoke 也未验收。 | API-RAG-001 | P0 | Prompt ACTIVE、外部 Chat API | 9 |
| BE-RAG-006 | SSE 契约与发送器 | **已完成 provider-independent 契约和 Spring MVC `SseEmitter` 发送桥边界**：accepted/status/retrieval/token/citation/tool_call/tool_result/done/error；ULID eventId/traceId、严格递增序号、阶段顺序、工具调用配对、单终态和敏感字段拒绝；新增有序发送、终态关闭、断开/超时标记和传输失败归一化。公开 HTTP 编排、重连重放和 Chat/检索接线仍未完成。 | C11/C12 | P0/P1 | 前端契约评审 | 6、11 |
| BE-RAG-007 | 流式生成与取消 | **已完成 provider-neutral 执行取消边界**：独立有界线程池、任务超时、CancellationToken 和线程中断传播已通过测试；`SseEmitter`/HTTP、心跳背压和 `CANCELLED` 持久化仍未接入。 | API-RAG-001 | P0 | BE-RAG-005/006 | 9 |
| BE-RAG-008 | 引用、trace 与命中 | **已完成独立持久化边界**：复用 V1 `ai_trace`/`ai_retrieval_hit`/`ai_message_citation`；原始 query 只落 SHA-256，候选正文仅在内存校验；citation 必须来自本次 selected 候选并保存 quote/source/page/version；trace 记录检索/首 token/生成耗时；事务失败整体回滚。HTTP/SSE/Chat 接线仍未开放。 | C11/B18/B25 | P0 | BE-RAG-003/007 | 9 |
| BE-RAG-009 | 反馈与会话历史 | **部分完成**：登录用户和持有有效游客 owner cookie 的会话列表/软删除、消息/引用回看已接入 owner 校验与 `sessionNo/messageNo`；无 cookie 或非法 cookie 不会新建 owner，直接返回 401；登录后可用当前浏览器游客 cookie + JWT 绑定未过期游客会话，更新 owner 并写 `sys_audit_log`；反馈仍仅允许本人登录用户的 `ASSISTANT + COMPLETED` 消息，评分为 ±1，原因白名单，重复提交按消息唯一键更新；回看使用游标式 limit+1、一次关联 citation；删除后匿名指标保留仍未开放。 | C15 / API-RAG-002~004 | P1 | BE-RAG-001/008 | 10-11 |
| BE-RAG-010 | 限流、缓存与降级 | **部分完成**：已有全局 429/`Retry-After` 映射；Redis 原子游客/用户+模型并发租约已接入有界生成 worker，正常完成、异常、取消和队列拒绝均在 worker/提交失败路径释放 permit；尚未接入 HTTP/Chat/SSE 主编排。FAQ 安全缓存和 RAG API 的 ES/模型故障、无证据终态仍待端到端接线与验证。 | C11/C12 | P0 | Redis/observability | 9-10 |

### 3.10 BE-MCP：实时只读工具层

| 任务 ID | 具体内容 | 技术要点 | 页面/API | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| BE-MCP-001 | 独立 MCP Server 工程 | `mall-ops-mcp` 可执行模块、HTTP+SSE/JSON-RPC 初始化、tools/list、tools/call、健康检查。 | API-MCP-001 | P1 | FND/Spring AI MCP | 11 |
| BE-MCP-002 | 受控实时查询接口 | 主应用提供仅服务身份可访问的商品/订单/配送内部 API；MCP Server 不直连任意 SQL。 | 内部 API | P1 | trade/fulfillment | 11 |
| BE-MCP-003 | 商品实时工具 | getProductRealtimeInfo；当前展示价、可售库存、促销、source、timestamp、10 秒以内缓存。 | C11/C12 | P1 | BE-MCP-001/002 | 11-12 |
| BE-MCP-004 | 本人订单工具 | getOrderStatus；服务 JWT+用户上下文；主应用二次 ownerId/RBAC；输出最小字段。 | C09/C11 | P1 | auth/trade | 12 |
| BE-MCP-005 | 配送估算工具 | estimateDelivery；regionCode+skuId；物流 Mock Schema、可服务性、日期范围和时间戳。 | C11/C12 | P1 | BE-FUL-006 | 12 |
| BE-MCP-006 | Schema 与安全治理 | 只加载三个 ACTIVE 白名单；输入/输出 JSON Schema；禁止额外字段、提示词指令和未授权工具。 | B23 | P1 | mcp tool tables | 12 |
| BE-MCP-007 | 超时、熔断、缓存与审计 | 单工具硬超时 3 秒、有限重试、并发限制、短 TTL、脱敏 hash、`ai_mcp_call` 全结果记录。 | B24/B25 | P1 | Redis/metrics | 12 |
| BE-MCP-008 | RAG 融合 | 规则/模型路由调用、工具结果校验、实时值覆盖旧索引、SSE 工具事件、失败返回 DEGRADED。 | C11/C12 | P1 | BE-RAG、BE-MCP-003~007 | 12-13 |

### 3.11 BE-CS：客服、质量问题与评测

| 任务 ID | 具体内容 | 技术要点 | 页面/API | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| BE-CS-001 | 咨询队列 | 按意图、满意度、知识命中、工具失败筛选；摘要脱敏；游标分页。 | B14 / API-CS-001 | P0 | rag trace | 10 |
| BE-CS-002 | 原子接管 | 唯一 active_session_guard、乐观锁、抢单 409、AI paused 和 ticket event。 | B15 / API-CS-002 | P1 | BE-CS-001 | 11 |
| BE-CS-003 | 人工回复与结束接管 | AGENT 消息进入同一会话 sequence；回复/转交/结束事件；恢复 AI 状态。 | B15 | P1 | BE-CS-002、SSE/轮询 | 11-12 |
| BE-CS-004 | 反馈标注与质量问题 | trace/feedback/source 关联、问题分类、分配/解决、审计和脱敏。 | B17 / API-CS-004 | P1 | rag feedback/trace | 11 |
| BE-CS-005 | 黄金集与评测任务 | dataset/version/case/source CRUD、PII 拒绝、运行配置冻结、逐题失败隔离、指标聚合。 | B19 / API-KB-007 | P1 | knowledge/rag | 11-12 |
| BE-CS-006 | 质量报表 | 命中、引用、拒答、首 token、错误/路由/模型版本聚合和受控导出。 | B18 / API-CS-005 | P1 | trace/eval | 12 |

### 3.12 BE-OPS：平台配置、健康、任务与审计

| 任务 ID | 具体内容 | 技术要点 | 页面/API | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---|---:|
| BE-OPS-001 | 版本化配置 | schema/范围校验、单 ACTIVE、乐观锁、敏感值加密/不回显、变更审计和缓存失效。 | B21 / API-ADMIN-003 | P0 | auth/config table | 9-10 |
| BE-OPS-002 | 模型与 Prompt 管理 | model profile、Prompt template/version、变量 Schema、灰度验证、黄金集门禁和回滚。 | B22 | P1 | rag/eval | 12 |
| BE-OPS-003 | MCP 工具策略 | 工具/版本/角色、Schema、timeout≤3000、retry/concurrency/cache/redaction、单 ACTIVE。 | B23 | P1 | BE-MCP-006 | 12 |
| BE-OPS-004 | 角色化工作台摘要 | 履约、失败任务、未解决咨询、组件健康；按权限返回，单组件失败局部降级。 | B01 | P0 | 各模块摘要 | 9-10 |
| BE-OPS-005 | 深浅健康检查 | MySQL/Redis/ES/MinIO/Model API/MCP/Indexer UP/DEGRADED/DOWN、延迟、受保护 deep=true。 | B24 / API-ADMIN-004 | P0 | Actuator | 9-10 |
| BE-OPS-006 | 审计查询 | actor/action/target/time/trace 游标查询、before/after 脱敏、追加写保护。 | B25 / API-ADMIN-005/006 | P0 | trace/auth | 9-10 |
| BE-OPS-007 | 索引/维护/告警任务 | 查询、重试、全量重建、清缓存、告警确认；高风险操作 confirmation hash 与审计。 | B24 / API-ADMIN-007 | P0/P1 | search/knowledge | 10-12 |
| BE-OPS-008 | 保留、备份和恢复 | 会话/搜索/审计归档、MySQL/MinIO 备份说明、ES 可重建、一次 RPO/RTO 演练。 | B24 | P2 | maintenance job | 15-16 |

### 3.13 BE-QA：测试、性能、安全与交付

| 任务 ID | 具体内容 | 验证重点 | 优先级 | 依赖 | 周次 |
|---|---|---|---|---|---:|
| BE-QA-001 | 单元测试 | 状态机、金额、权限、RRF、证据门禁、Schema、加密；核心领域覆盖率目标≥70%。 | P0 | 持续 | 1-14 |
| BE-QA-002 | 数据库迁移测试 | 空库 V1-V5、约束、FK、唯一键、非法状态/负数、默认地址/ACTIVE 版本唯一。 | P0 | Flyway | 2 |
| BE-QA-003 | MySQL 并发与幂等 | 重复建单/支付/释放、并发预占、死锁恢复、库存不为负、流水对账。 | P0 | trade/fulfillment | 5、13 |
| BE-QA-004 | API/前端契约测试 | OpenAPI、响应/错误、分页、金额、时间、Cookie/JWT、44 页面所需接口和 SSE 事件。 | P0 | 各 API | 2-13 |
| BE-QA-005 | 搜索与索引集成 | Testcontainers ES、mapping、维度、Outbox 重试、版本防旧写、别名切换和 60 秒同步目标。 | P0 | search/knowledge | 6-13 |
| BE-QA-006 | 知识与 RAG 评测 | PDF/DOCX/TXT、100 条资料、20 条标准问题、Recall@5/MRR/引用/拒答、模型故障。 | P0 | KB/RAG | 8-14 |
| BE-QA-007 | SSE 测试 | 事件顺序、中文拆包、done/error、断开 5 秒内取消、超时、并发 2-5 和普通商城隔离。 | P0 | RAG | 9、13 |
| BE-QA-008 | 权限与安全 | 水平/垂直越权、最后管理员、JWT 重放、限流、文件/XSS/Prompt 注入、PII/JWT 日志扫描。 | P0 | auth/all | 10-14 |
| BE-QA-009 | MCP 契约与故障 | 三工具、伪造工具、他人订单、脏 Schema、过期时间、>3 秒超时、熔断和审计。 | P1 | MCP | 12-13 |
| BE-QA-010 | 性能与容量 | 搜索 p95≤500ms、普通 API p95≤800ms/20 并发、RAG 首 token≤3s/完整≤15s、上传受理≤2s。 | P0 | 完整环境 | 13-14 |
| BE-QA-011 | 端到端与故障注入 | AC-E2E-001/002；模拟 ES/外部模型 API/MCP/MinIO；交易可用、AI/搜索明确降级。 | P0 | 全部 P0/P1 | 13-14 |
| BE-QA-012 | 部署与答辩证据 | Docker Compose、新环境迁移、演示账号/数据、OpenAPI、JMeter 报告、traceId 和恢复说明。 | P0 | 全部 | 14-16 |

## 4. UI 页面到后端任务映射

### 4.1 前台页面

| 页面 | 后端能力/API | 主任务 | 优先级 |
|---|---|---|---|
| A01 登录 | register/login/refresh/logout、限流和 returnUrl 所需角色数据 | BE-AUTH-002~004 | P0 |
| A02 注册 | `POST /api/auth/register`、唯一校验、默认角色 | BE-AUTH-001 | P0 |
| C01 首页 | 分类、公开商品、搜索入口、公开 AI 限流 | BE-CAT-007、BE-SEARCH-004、BE-RAG-010 | P0 |
| C02 分类浏览 | 分类树、商品过滤/排序/分页 | BE-CAT-007、BE-SEARCH-004 | P0 |
| C03 搜索结果 | 混合搜索、联想、无结果、ES 故障 | BE-SEARCH-004/005 | P0/P1 |
| C04 商品详情 | 商品聚合、SKU、媒体、加购、productId 上下文问答 | BE-CAT-007、BE-TRADE-001、BE-RAG-002 | P0 |
| C05 购物车 | API-CART-001~005、失效/缺货冲突 | BE-TRADE-001/002 | P0/P1 |
| C06 结算 | 地址、validate、preview、幂等 create | BE-AUTH-007、BE-TRADE-003/004、BE-FUL-002 | P0 |
| C07 支付结果 | mock-pay、幂等结果、订单恢复 | BE-TRADE-005/006 | P0 |
| C08 订单列表 | 本人分页、合法操作和状态 | BE-TRADE-006~008 | P0 |
| C09 订单详情 | 快照、支付、物流、取消/确认、MCP 本人状态 | BE-TRADE-006~008、BE-FUL-006、BE-MCP-004 | P0/P1 |
| C10 售后申请 | 售后规则、凭证、事件 | BE-TRADE-009、BE-FILE-002、BE-FUL-007 | P1 |
| C11 AI 助手全页 | session、SSE、RAG、引用、反馈、MCP 工具 | BE-RAG-001~010、BE-MCP-003~008 | P0/P1 |
| C12 AI 助手抽屉 | productId 上下文、同一 SSE 和登录后实时查询 | BE-RAG-002~010、BE-MCP-003/008 | P0/P1 |
| C13 个人中心 | me、订单摘要、会话摘要 | BE-AUTH-007、BE-TRADE-006、BE-RAG-009 | P0/P1 |
| C14 地址管理 | 本人地址 CRUD、默认唯一、加密 | BE-AUTH-007 | P0 |
| C15 会话历史 | session page/delete、消息/引用回看 | BE-RAG-001/008/009 | P1 |
| C16 账号与隐私 | 注销申请、禁止新交易、保留/脱敏 | BE-AUTH-009 | P2 |

### 4.2 后台页面

| 页面 | 后端能力/API | 主任务 | 优先级 |
|---|---|---|---|
| B00 后台登录 | login、角色/权限、后台限流 | BE-AUTH-002~005 | P0 |
| B01 工作台 | 角色化 counts、health、失败隔离 | BE-OPS-004/005 | P0 |
| B02 分类/品牌 | 分类/品牌/属性 CRUD、引用阻断 | BE-CAT-002 | P0 |
| B03 商品列表 | 管理查询、审核/上下架、版本/同步状态 | BE-CAT-003/006/008、BE-SEARCH-006 | P0 |
| B04 商品编辑 | 商品、SKU、媒体、知识入口 | BE-CAT-003~006、BE-FILE-002 | P0 |
| B05 索引同步 | Outbox/index job、诊断、重建 | BE-SEARCH-003/006/007、BE-OPS-007 | P0/P1 |
| B06 知识列表 | source/version/status/hash 分页 | BE-KB-001 | P0 |
| B07 上传/任务 | upload、job、chunks、retry | BE-KB-002~007/009 | P0 |
| B08 知识版本 | publish/disable/rollback | BE-KB-008 | P1 |
| B09 待履约 | 脱敏订单、仓库范围、拣货 | BE-TRADE-006、BE-FUL-004 | P0 |
| B10 发货 | shipment、扣库存、状态/事件 | BE-FUL-005/006 | P0 |
| B11 库存盘点 | inventory page、adjustment、audit | BE-FUL-001/003 | P0 |
| B12 异常订单 | exception queue、pause/transfer/resolve | BE-FUL-007 | P1 |
| B13 退货入库 | after-sale、receive、RETURN_IN | BE-FUL-007 | P1 |
| B14 咨询队列 | support conversations、trace/feedback 摘要 | BE-CS-001 | P0 |
| B15 会话接管 | takeover/reply/release、AI pause | BE-CS-002/003 | P1 |
| B16 FAQ | FAQ CRUD/version/publish/index job | BE-KB-010 | P0/P1 |
| B17 反馈标注 | quality issue CRUD/trace | BE-CS-004 | P1 |
| B18 质量报表 | trace/eval 聚合 | BE-CS-006 | P1 |
| B19 黄金问题集 | dataset/case/run/result | BE-CS-005 | P1 |
| B20 用户/角色 | users、roles、permissions、audit | BE-AUTH-005/008 | P0 |
| B21 系统参数 | versioned config、mask、audit | BE-OPS-001 | P0 |
| B22 模型/Prompt | profile/template/version/rollback | BE-OPS-002 | P1 |
| B23 MCP 策略 | tool/version/role/schema/policy | BE-MCP-006、BE-OPS-003 | P1 |
| B24 健康与任务 | health、index/maintenance/alerts | BE-OPS-005/007 | P0/P1 |
| B25 审计日志 | audit/mcp calls、trace 查询 | BE-OPS-006、BE-MCP-007 | P0/P1 |

## 5. 必须补齐和冻结的接口契约

SRS 已定义交易主链路和主要 AI API，但不足以支撑 UI 的全部后台页面。以下项目由后端负责在相应周次前提供 OpenAPI，不得留到第 13 周集中补接口。

| 缺口 ID | 影响页面 | 建议最小端点/契约 | 责任任务 | 截止周次 | 阻塞级别 |
|---|---|---|---|---:|---|
| BE-GAP-001 | A01/A02 | refresh Cookie、token family、Origin/CSRF 行为、roles/permissions 响应。 | BE-AUTH-003/004 | 2 | P0 阻塞 |
| BE-GAP-002 | B01 | `GET /api/admin/dashboard`：按权限返回 counts/health，单项错误可空。 | BE-OPS-004 | 8 | P0 |
| BE-GAP-003 | B02 | `/api/admin/categories`、`/brands`、`/attributes` 的 list/create/update/status。 | BE-CAT-002 | 3 | P0 阻塞 |
| BE-GAP-004 | B03/B04 | `GET /api/admin/products`、`GET /{id}`、审核/提交动作及完整 SKU/媒体/version DTO。 | BE-CAT-003/008 | 3 | P0 阻塞 |
| BE-GAP-005 | B06-B08 | sources page/detail、chunks page、versions、publish/disable/rollback。 | BE-KB-001/008/009 | 6/10 | P0/P1 |
| BE-GAP-006 | B09-B13 | inventory page、fulfillment queue、exceptions、pause/transfer/resolve、return receive。 | BE-FUL-001/004/007 | 8/10 | P0/P1 |
| BE-GAP-007 | B15 | conversation detail、reply、release/transfer、增量 message cursor 或客服 SSE。 | BE-CS-002/003 | 10 | P1 |
| BE-GAP-008 | B16-B19 | FAQ page/publish、issue page/update、dataset/case CRUD、eval run/status/result。 | BE-KB-010、BE-CS-004~006 | 9-10 | P0/P1 |
| BE-GAP-009 | B22/B23 | model/prompt/profile/version API；MCP tool/policy/version/role API。 | BE-OPS-002/003 | 11 | P1 |
| BE-GAP-010 | C10 | after-sale 文件上传/绑定/预览/删除契约。 | BE-FILE-002、BE-TRADE-009 | 10 | P1 |
| BE-GAP-011 | C11/C12 | 完整 SSE 事件 Schema、eventId/messageId、状态、MCP 事件、error/done、取消与重复请求规则。 | BE-RAG-006/007 | 6/11 | P0/P1 阻塞 |
| BE-GAP-012 | C16 | 注销申请、状态查询、撤销和数据保留 API。 | BE-AUTH-009 | 15 | P2 |

### 5.1 SSE 契约最低要求

| 事件 | 必需数据 | 后端规则 |
|---|---|---|
| `accepted` | eventId、traceId、sessionId、messageId | 首事件；消息已创建但尚未生成。 |
| `status` | stage、sequence | RETRIEVING/TOOL_CALLING/GENERATING/DEGRADED；顺序单调。 |
| `retrieval` | count、durationMs | 不返回向量；可返回脱敏来源摘要。 |
| `token` | sequence、text | 保证 UTF-8；客户端按 sequence 去重。 |
| `citation` | index、sourceId、sourceTitle、pageFrom/pageTo、productId、quote | 必须来自本次检索候选。 |
| `tool_call` | callId、toolCode | 只暴露友好工具码，不返回凭证/完整参数。 |
| `tool_result` | callId、status、source、timestamp、data | data 已通过输出 Schema 和脱敏。 |
| `done` | status、messageId、durationMs、traceId | COMPLETED/DEGRADED；只发送一次。 |
| `error` | code、message、retryable、traceId | FAILED 终态；不得随后发送 done。 |

## 6. 关键事务与异步流程

### 6.1 建单事务

```text
校验 JWT/owner → 校验 previewToken → 重查地址/SKU/价格/库存
→ 按 skuId 排序条件预占库存 → 写 inventory_log
→ 写 order/order_item/order_address/status_log
→ 写 Outbox → 提交事务 → 返回 orderId
```

- 同一 `(user_id,idempotency_key)` 只允许一个订单；重复请求返回原结果。
- 任一 SKU 预占失败必须回滚全部订单与库存变化。
- 外部支付、ES、MinIO、外部模型 API 和 MCP 不得出现在建单事务内。

### 6.2 发货事务

```text
锁定订单并校验 PAID/PICKING → 校验仓库授权和发货数量
→ 写 shipment/item → reserved/stock 同步扣减 → 写 inventory_log
→ 订单转 SHIPPED → 写 order_status_log/shipment_event → 提交
```

### 6.3 商品与知识索引

```text
业务事务写 MySQL + Outbox
→ Worker 使用 SKIP LOCKED 抢占
→ 创建/推进 ops_index_job
→ 调用 ES 幂等写入或删除
→ 校验文档数量/版本/hash
→ 标记 SUCCEEDED；失败进入 RETRY_WAIT/FAILED
```

ES 失败不得回滚已提交的商品或知识事务。旧 Outbox 事件发现目标版本更高时必须跳过，防止旧数据覆盖新索引。

### 6.4 RAG 流式流程

```text
短事务创建会话/用户消息/trace
→ 检索 BM25+kNN → RRF/证据门禁 → 保存 retrieval hit
→ 可选 MCP 调用并校验 → 构建 Prompt
→ 流式调用 ChatModel/SSE token
→ 短事务写 AI 消息终态、引用、trace 指标
```

不得在模型生成的 3-15 秒期间保持 MySQL 事务。客户端断开后取消生成或在 5 秒内将消息/trace 标为 CANCELLED。

## 7. 模块依赖关系

```mermaid
flowchart LR
    FND["BE-FND 工程/迁移/契约"] --> AUTH["BE-AUTH 身份/RBAC"]
    FND --> OPS["BE-OPS 任务/审计/观测"]
    AUTH --> CAT["BE-CAT 商品目录"]
    AUTH --> TRADE["BE-TRADE 交易"]
    CAT --> SEARCH["BE-SEARCH 商品索引"]
    CAT --> FUL["BE-FUL 库存履约"]
    FUL --> TRADE
    TRADE --> FUL
    CAT --> KB["BE-KB 知识流水线"]
    SEARCH --> RAG["BE-RAG 检索生成/SSE"]
    KB --> RAG
    RAG --> CS["BE-CS 客服评测"]
    TRADE --> MCP["BE-MCP 实时工具"]
    FUL --> MCP
    RAG --> MCP
    OPS --> SEARCH
    OPS --> KB
    AUTH --> OPS
    FND --> QA["BE-QA 测试交付"]
    TRADE --> QA
    RAG --> QA
    MCP --> QA
    CS --> QA
```

| 上游能力 | 下游任务 | 阻塞原因 |
|---|---|---|
| Flyway V1-V5 | 所有持久化任务 | 表、约束、字典和权限基线未稳定时不能生成可靠 Mapper/测试。 |
| Auth/RBAC/ownerId | 所有个人与后台 API | 页面隐藏不能替代后端权限；对象归属必须服务端校验。 |
| Catalog/SKU | Search、Cart、Order、Inventory、Knowledge | 统一 productId/skuId 和发布状态。 |
| Inventory | Preview、Order、Shipment、MCP | 预占/释放/扣减和实时库存事实。 |
| Outbox/Index job | 商品搜索、知识发布 | MySQL 与 ES 最终一致及失败重试。 |
| ACTIVE knowledge | RAG | 未发布/失败版本不能作为证据。 |
| RAG trace/session | 客服、反馈、评测 | 无 trace 就无法定位问题或比较版本。 |
| Order/Fulfillment | MCP | 三个工具必须读取真实、授权、结构化数据。 |

## 8. 16 周推进计划

### 8.1 周计划和退出条件

| 周次 | 后端重点 | 必须完成的任务 | 周退出条件 |
|---:|---|---|---|
| 1 | 工程、Docker、迁移 | BE-FND-001~007/011；技术 POC | 工程可启动；MySQL/Redis/ES/MinIO 可探活，外部模型 API 由 Stub/健康检查验证；Flyway 前两批迁移可执行。 |
| 2 | 横切基线与契约 | BE-FND-004~012；BE-AUTH-001 初版；OpenAPI/错误/SSE 初审 | 空库 V1-V5 成功；统一错误/trace 可用；100 条样例完成一次 ES+模型 POC。 |
| 3 | 身份与商品目录 | BE-AUTH-001~007；BE-CAT-001~003/007；BE-FILE-001/002 | 注册登录、刷新、RBAC、分类和公开商品 API 可联调。 |
| 4 | SKU、购物车、库存、建单 | BE-CAT-004~006；BE-TRADE-001/003/004/008；BE-FUL-001/002 | 从商品到幂等订单成立；库存预占不为负；金额全部服务端重算。 |
| 5 | 支付、订单、发货与 Outbox | BE-TRADE-005~007；BE-FUL-003~006；BE-SEARCH-002/003 | 模拟支付和发货闭环通过；订单/库存可对账；商品 Outbox 可重试。 |
| 6 | 商品搜索与知识受理 | BE-SEARCH-001~004；BE-KB-001~003；BE-RAG-006 P0 契约 | 搜索筛选/分页可用；知识文件 2 秒内受理；SSE Schema 冻结。 |
| 7 | 解析、分块、向量化 | BE-KB-004~006；BE-SEARCH-006；后台商品/知识读 API | PDF/DOCX/HTML/TXT 可追踪到 SPLIT/EMBED；失败阶段明确。 |
| 8 | 知识索引与检索 | BE-KB-007~009；BE-RAG-001~004 | ACTIVE 知识进入 ES；BM25/kNN/RRF 可返回可追溯候选。 |
| 9 | Prompt、SSE、引用 | BE-RAG-005~008/010；BE-OPS-001/004/005 | 真实流式回答、引用、拒答、trace 可用；模型失败不影响普通商城。 |
| 10 | P0 后台与 RAG 收口 | BE-KB-010；BE-CS-001；BE-AUTH-008；BE-OPS-004~007；P0 验收修复 | B01/B14/B16/B20/B21/B24/B25 有完整 API；P0 RAG 主链路通过。 |
| 11 | P1 运营、售后和 MCP 起步 | BE-TRADE-002/009；BE-FUL-007；BE-RAG-009；BE-CS-002~005；BE-MCP-001/002 | 客服/售后/评测基本闭环；独立 MCP Server 可列出三个工具。 |
| 12 | MCP 与平台治理 | BE-MCP-003~008；BE-CS-006；BE-OPS-002/003/007 | 实时结果有 source/timestamp；他人订单拒绝；超时明确降级并审计。 |
| 13 | 全链路联调 | BE-QA-003~011；缺陷修复 | AC-E2E-001/002 可重复执行；P0/P1 阻塞缺陷清零。 |
| 14 | 性能、安全与部署 | BE-QA-006~012 | 达成 p95/并发目标或形成实测说明；权限、故障、日志和新环境部署通过。 |
| 15 | 缓冲与冻结 | 只修缺陷；可选 BE-OPS-008/BE-AUTH-009 | API、DDL、状态和模型版本冻结；不再引入高风险功能。 |
| 16 | 答辩准备 | BE-QA-012 | 固定数据、账号、OpenAPI、测试报告、trace 和演示脚本齐备。 |

### 8.2 并行建议

- 若有两名后端人员：A 负责 BE-AUTH/CAT/TRADE/FUL/SEARCH，B 负责 BE-KB/RAG/MCP/CS/OPS；Flyway、OpenAPI、错误码和测试基线共同评审。
- 若只有一名后端人员：必须按关键路径顺序开发，不提前实现 P1 表的全套 CRUD；先实现每个模块的最小可验收纵向链路，再补后台高级查询。
- 前端可依据 OpenAPI 和 Mock 并行，但后端每周至少发布一次可运行契约环境；字段删除、类型变更和枚举重命名作为破坏性变更评审。

## 9. 完成定义与验收门槛

### 9.1 单个后端任务完成定义

任务同时满足以下条件才可标记 Done：

1. API 输入、输出、权限、错误码、分页和 OpenAPI 示例完整，能够支持对应 UI 的正常/空态/拒绝/故障场景；
2. 领域规则在服务端实现，事务边界明确，不依赖前端校验或数据库外部副本作为事实；
3. 表、索引、FK、唯一/检查约束、乐观锁和字典与数据库设计一致；
4. 成功、业务拒绝、重复请求、越权和依赖失败至少各有一个自动化测试；
5. traceId、耗时、结果码和必要指标完整，日志中无 JWT、密码、完整地址/手机号、模型密钥或 Prompt/工具 PII 原文；
6. 外部依赖有超时和降级/重试策略，非幂等写不自动重试；
7. 任务 ID 能追溯到 UI 页面、FR/API/AC 编号、表和测试用例。

### 9.2 P0 后端验收清单

| 验收项 | 后端通过条件 | 对应任务 |
|---|---|---|
| AC-AUTH | 注册/登录/刷新、RBAC、ownerId、地址加密、限流和最后管理员保护。 | BE-AUTH-001~008 |
| AC-CAT/SEARCH | 上下架规则、商品/SKU/媒体、Outbox、混合搜索、版本同步和故障可见。 | BE-CAT-001~008、BE-SEARCH-001~006 |
| AC-CART/ORDER | 服务端重算、previewToken、幂等订单/支付、快照、状态机和本人查询。 | BE-TRADE-001/003~008 |
| AC-FULFILL | 并发预占/释放/发货不重复，库存不为负，事件和流水可对账。 | BE-FUL-001~006、BE-QA-003 |
| AC-KB | 文件 2 秒内受理、解析/切分/模型契约维度向量/索引可追踪，失败可重试。 | BE-KB-001~009 |
| AC-RAG | 有证据回答带引用，无证据拒答，SSE 顺序合法，断线取消，trace 完整。 | BE-RAG-001~010 |
| AC-ADMIN/NFR | 配置、健康、任务、审计、20 并发、故障降级、Docker 新环境可复现。 | BE-OPS-001/004~007、BE-QA-008~012 |

### 9.3 最终后端演示链路

```text
注册/登录 → 商品发布 → Outbox/ES 同步 → 搜索/详情
→ 购物车/预览 → 幂等建单/库存预占 → 模拟支付 → 发货/物流
→ 知识上传 → 解析/分块/Embedding → ACTIVE/检索
→ RAG SSE/引用/拒答 → MCP 实时工具/超时降级
→ 客服/FAQ/评测 → 配置/健康/审计/traceId
```

演示环境至少准备以下可重复故障：ES 首次写失败、外部模型 API 超时/429、MCP 超时、重复建单、并发库存不足、越权订单、知识无证据和非法状态跳转。后端交付的目标不是“接口返回 200”，而是交易事实一致、AI 结论可追溯、实时工具受控、失败能够恢复或明确降级。

## 10. 追踪索引

| 追踪方向 | 落地位置 |
|---|---|
| 项目工作包 → 后端任务 | W03 对应 BE-AUTH/CAT/SEARCH/TRADE/FUL；W04 对应 BE-FILE/KB/RAG/CS；W05 对应 BE-MCP/OPS；W06 对应 BE-FND/QA。 |
| UI 页面 → 服务任务 | 第 4 章覆盖 A01-A02、C01-C16、B00-B25，共 44 个页面。 |
| 数据库 → 模块 | 第 2.3 节按 `sys_`、`mall_`、`ai_`、`cs_`、`ops_` 明确所有权；Flyway 任务覆盖全部 75 表。 |
| 接口缺口 → 责任人 | 第 5 章列出 BE-GAP-001 至 BE-GAP-012、责任任务和冻结周次。 |
| 任务 → 排期 | 第 8 章按第 1-16 周定义交付与退出条件。 |
| 任务 → 验收 | 第 9 章映射 AC-AUTH/CAT/SEARCH/CART/ORDER/FULFILL/KB/RAG/ADMIN/NFR。 |

本方案的执行原则是：先完成工程、数据库迁移、契约、身份和交易事实链路，再交付 ES 搜索与知识 RAG，最后接入 MCP、客服评测和高级治理。任何模块都不得通过直接改表、信任客户端金额、跳过对象归属或让模型生成动态事实来缩短开发时间。
