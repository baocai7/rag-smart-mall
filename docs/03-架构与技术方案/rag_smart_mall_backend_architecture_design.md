# RAG 智能购物商城后端总体架构设计

> 文档角色：后端总体架构与工程搭建基线
> 编制日期：2026-08-08
> 适用项目：基于 Spring AI 与 Elasticsearch 的 RAG 智能购物商城
> 依据文档：当前权威交接包 `/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/`（优先采用其中的 `HANDOFF.md`、`backend-owner-database-design.md`、`plan.md` 和 `contracts/`），以及本文件列出的历史设计材料。若历史材料与交接包冲突，以交接包为准。

## 1. 架构结论

### 1.1 总体方案

后端采用“一个模块化单体 + 一个独立 MCP Server”的落地形态：

- `smart-mall-app`：唯一面向前台和后台的 Spring Boot API 入口，内部按身份、商品、搜索、交易、履约、知识、RAG、MCP 编排、客服和治理划分模块。
- `mall-ops-mcp`：独立 Spring Boot 进程，只暴露商品实时信息、本人订单状态和配送估算三个只读 MCP 工具。
- MySQL 是交易、身份、权限、知识版本、配置和审计的事实源；Elasticsearch 是商品与知识的可重建读模型。
- Redis 只保存缓存、限流、短期结算预览、撤销标识和 AI 并发信号量；Redis 数据丢失不得造成订单、库存或知识事实丢失。
- MinIO 保存商品图片、知识原件、售后凭证和导出文件；MySQL `sys_file_object` 保存对象元数据和业务归属。
- 通过配置化的外部 Chat API 和外部 Embedding API 接入模型；Spring AI 负责模型适配、Prompt、Embedding 和 MCP Client 集成。供应商、模型名、维度、超时和预算由 `contracts/model-provider.md` 锁定后才能进入正式索引。

本项目不拆分商品、订单、库存等微服务。3-4 个月的毕设周期内，微服务会增加注册发现、分布式事务、部署和调试成本，却不能改善当前 20 并发的核心问题。模块化单体通过包边界、应用服务接口、ArchUnit 和表所有权保留未来拆分能力。

### 1.2 关键架构决策

| 决策 ID | 明确决策 | 设计理由 |
|---|---|---|
| ADR-001 | Java 21 + Spring Boot 3.4.5 | 版本稳定、生态成熟，与 Spring AI 1.0.0 和 Spring Security 6 兼容。 |
| ADR-002 | 模块化单体，不拆交易微服务 | 保证毕设周期内可完成强事务交易与 RAG 闭环，降低部署和分布式一致性成本。 |
| ADR-003 | MCP Server 独立进程 | 隔离工具协议和权限边界，MCP 故障不影响商城 REST API。 |
| ADR-004 | Spring MVC + `SseEmitter` | 普通 REST 为主，只有问答需要流式；不为单一 SSE 链路引入全栈 WebFlux。 |
| ADR-005 | MySQL 事务事实 + ES 检索读模型 | 订单、库存、价格保持强一致；全文、向量和聚合查询交给 ES。 |
| ADR-006 | Outbox + 幂等 Worker 同步 ES | 业务事务不依赖 ES 可用性，支持版本防乱序、失败重试和全量重建。 |
| ADR-007 | MyBatis-Plus + 显式 SQL | 简单 CRUD 提效，复杂锁、条件更新、游标和统计 SQL 保持可控。 |
| ADR-008 | JWT RS256 + refresh token family 轮换 | 主应用持有私钥，MCP 只需公钥即可验签；支持短 access token、撤销和重放检测。 |
| ADR-009 | RAG 与 MCP 分工 | RAG 提供稳定知识和引用，MCP 提供需要身份校验的实时事实；动态值不能由模型猜测。 |
| ADR-010 | 外部依赖调用不进入长数据库事务 | 避免 ES、外部模型 API、MinIO、MCP 或物流故障长期占用连接和行锁。 |

### 1.3 质量目标与约束

| 指标 | 目标 | 架构措施 |
|---|---:|---|
| 商品搜索 | p95 ≤ 500 ms | ES `product_read`、结构化过滤、BM25+kNN 并行、浅分页。 |
| 普通 API | p95 ≤ 800 ms，错误率 <1% | 联合索引、短事务、HikariCP、热点缓存、外部调用隔离。 |
| 普通并发 | ≥20 用户 | 无状态 REST、数据库连接池、Redis 限流和线程池隔离。 |
| RAG | 首 token p95 ≤3 s；完整回答 p95 ≤15 s | 并行召回、有界上下文、量化 7B 模型、AI 并发 2-5、SSE。 |
| MCP | 单工具 p95 ≤500 ms；硬超时 ≤3 s | 只读最小查询、短 TTL 缓存、Resilience4j 超时/熔断。 |
| 索引时效 | 变更后 p95 ≤60 s 可检索 | Outbox 轮询、批量 upsert、失败重试和积压告警。 |
| 文件受理 | ≤2 s | 上传只登记文件/任务；解析、Embedding 和写 ES 全部异步。 |
| 容量 | 1-10 万商品；5-30 万知识分片 | MySQL 联合索引、ES HNSW、分批入库和别名切换。 |
| 可用性 | 核心商城目标 99.9% | AI/ES/MCP 与交易隔离、健康探针和明确降级。单机 Compose 只能验证行为，不能提供真正基础设施高可用。 |

## 2. 技术栈选型与对比

### 2.1 核心技术栈

| 能力 | 最终选型 | 对比方案 | 选择结论 |
|---|---|---|---|
| 语言 | Java 21 LTS | Kotlin、Node.js、Python | Java 与 Spring AI/Security/事务生态匹配，静态类型适合订单和库存规则；不额外引入语言栈。 |
| 构建 | Maven 3.9 | Gradle | Maven 配置直观、教学和 CI 环境普及；使用 BOM 锁定版本，不使用 SNAPSHOT。 |
| Web 框架 | Spring Boot 3.4.5 + Spring MVC | Quarkus、NestJS、Spring WebFlux | 现有技术基线和团队成本最优；SSE 使用 `SseEmitter` 已足够，不需要响应式改造全部持久层。 |
| AI 框架 | Spring AI 1.0.0 BOM | LangChain4j、直接调用供应商 HTTP | Spring AI 与 Spring Boot 配置、ChatClient、EmbeddingModel、Document 和 MCP Client 一致集成。 |
| 安全 | Spring Security 6 + JWT RS256 + BCrypt | Session Cookie、网关统一鉴权 | 单体无需独立网关；JWT 便于前后台和 MCP 传递身份，refresh 会话仍在 MySQL 可撤销。 |
| 持久层 | MyBatis-Plus 3.5.x + MyBatis XML/显式 SQL | Spring Data JPA | 订单锁、库存条件更新、Outbox 抢占和复杂报表需要精确 SQL；简单 CRUD 仍使用 MP。 |
| 数据库迁移 | Flyway | `ddl-auto`、Liquibase | 75 张表和字典数据需要确定的 V1-V5 迁移顺序；生产禁止运行时自动改表。 |
| 事务数据库 | MySQL 8.0.36/InnoDB | PostgreSQL、MongoDB | 当前 DDL、索引、检查约束和团队基线已经围绕 MySQL；商城交易需要关系事务和外键。 |
| 检索/向量 | Elasticsearch 8.15.3 + IK Analyzer | Milvus、pgvector、MySQL 全文 | ES 同时支持中文 BM25、dense_vector、kNN、过滤、聚合和别名，无需维护第二套向量数据库。 |
| 缓存/限流 | Redis 7.2 + Spring Data Redis | Caffeine-only、数据库缓存表 | 多实例共享限流和短期状态需要 Redis；进程内 Caffeine 只允许用于无一致性要求的极短本地缓存。 |
| 文件存储 | MinIO 私有桶 | 本地目录、数据库 BLOB、云 OSS | 对象 API、预签名 URL 和 Docker 部署适合毕设；避免应用容器本地磁盘和数据库大字段。 |
| Chat 模型 | 外部 Chat API（OpenAI-compatible 优先） | 具体供应商待 OQ-01 锁定 | 通过配置切换模型；超时、重试、预算和数据区域由模型契约管理。 |
| Embedding | 外部 Embedding API（OpenAI-compatible 优先） | 具体供应商和维度待 OQ-02 锁定 | 实际维度在启动、建索引和批量写入时强校验；变更需新索引。 |
| 文档解析 | Apache Tika 2.9.x + PDFBox 3.x | 自写解析、OCR 全量接入 | 可统一读取 PDF/DOCX/HTML/TXT 并保留 PDF 页码；扫描件首期进入人工复核，不承诺 OCR。 |
| 熔断与重试 | Resilience4j Spring Boot 3 | 手写重试循环 | 统一管理 ES、外部模型 API、MCP、MinIO 和 Mock 服务超时、熔断、隔离；非幂等写禁止自动重试。 |
| API 文档 | springdoc-openapi 2.x | 手写接口文档 | 从 Controller/DTO 生成 OpenAPI，支持前后端契约评审和回归检查。 |
| 观测 | Actuator + Micrometer + SLF4J/MDC | 仅文件日志 | 提供健康、JVM、HTTP、ES、AI、MCP 和任务指标，并以 traceId 串联。 |
| 测试 | JUnit 5 + MockMvc + Testcontainers + JMeter | H2、仅单元测试 | MySQL/Redis/ES/MinIO 使用真实容器，避免 H2 与生产 SQL 差异；JMeter验证 NFR。 |
| 部署 | Docker Compose + Nginx | Kubernetes、裸机进程 | 毕设环境一键复现；未来水平扩展时可迁移 Kubernetes，但不作为本期依赖。 |

### 2.2 明确不引入的组件

- 不引入 Kafka/RabbitMQ：当前 Outbox 任务规模可由 MySQL `SKIP LOCKED` Worker 可靠处理；消息中间件会增加部署和一致性链路。未来跨服务事件吞吐显著增长后再引入。
- 不引入独立 API Gateway、注册中心和配置中心：单体和一个内部 MCP Server 不需要这组基础设施；Nginx 完成 TLS、静态资源和反向代理。
- 不引入 Milvus：ES 已覆盖本期商品和知识向量场景，避免双检索平台。
- 不引入真实支付/退款、多智能体、开放 SQL/Shell/任意 URL 工具和自动下单，这些超出本期安全及验收边界。

## 3. 总体架构

### 3.1 系统容器架构图

```mermaid
flowchart TB
    subgraph CLIENT["客户端"]
        WEB["Vue 消费者前台"]
        ADMIN["Vue 管理后台"]
    end

    EDGE["Nginx/TLS/静态资源/反向代理"]

    subgraph APP["应用层容器"]
        MAIN["smart-mall-app :8080\nREST + SSE + Jobs"]
        MCPS["mall-ops-mcp :8081\nHTTP+SSE JSON-RPC"]
    end

    subgraph DATA["数据与中间件"]
        MYSQL[("MySQL 8.0\n交易和配置事实")]
        REDIS[("Redis 7.2\n缓存/限流/短期状态")]
        ES[("Elasticsearch 8.15\nproduct/knowledge")]
        MINIO[("MinIO\n私有对象")]
        MODEL["外部模型 API\nChat + Embedding"]
        MOCK["支付/物流 Mock"]
    end

    WEB -->|"HTTPS /api / SSE"| EDGE
    ADMIN -->|"HTTPS /api/admin"| EDGE
    EDGE --> MAIN
    MAIN --> MYSQL
    MAIN --> REDIS
    MAIN --> ES
    MAIN --> MINIO
    MAIN --> MODEL
    MAIN --> MOCK
    MAIN -->|"内部服务 JWT + 用户上下文"| MCPS
    MCPS -->|"受控只读 REST"| MAIN
    MCPS --> REDIS
```

`mall-ops-mcp` 不能直连通用 SQL、Shell 或外部 URL。它通过主应用提供的内部只读接口获取实时商品、本人订单和配送信息；主应用再次执行 ownerId、角色、参数和字段白名单校验。

### 3.2 模块关系图

```mermaid
flowchart LR
    AUTH["M01 auth\n身份/RBAC/地址"]
    FILE["M11 file\nMinIO 元数据"]
    CAT["M02 catalog\n商品/SKU/媒体"]
    SEARCH["M03 search\n商品索引/检索"]
    TRADE["M04 trade\n购物车/订单/支付"]
    FUL["M05 fulfillment\n库存/履约/售后"]
    KB["M06 knowledge\n解析/分块/向量"]
    RAG["M07 rag\n检索/Prompt/SSE"]
    MCP["M08 mcp\n实时工具编排"]
    SUPPORT["M09 support\n客服/反馈/评测"]
    OPS["M10 admin/ops\n配置/任务/审计"]

    AUTH --> CAT
    AUTH --> TRADE
    AUTH --> FUL
    AUTH --> RAG
    FILE --> CAT
    FILE --> KB
    FILE --> FUL
    CAT -->|"Outbox"| SEARCH
    CAT --> TRADE
    CAT --> FUL
    CAT --> KB
    TRADE <-->|"库存预占/履约状态"| FUL
    SEARCH --> RAG
    KB --> RAG
    RAG <-->|"实时工具结果"| MCP
    MCP --> CAT
    MCP --> TRADE
    MCP --> FUL
    RAG --> SUPPORT
    SUPPORT --> KB
    OPS -.-> AUTH
    OPS -.-> SEARCH
    OPS -.-> KB
    OPS -.-> RAG
    OPS -.-> MCP
    OPS -.-> SUPPORT
```

完整业务流和 75 张表映射见[功能模块与数据表映射](/Users/ahs/Documents/毕设/docs/02-需求与产品/rag_smart_mall_module_relationship_and_table_mapping.md)。

### 3.3 请求与异步数据流

```mermaid
flowchart TD
    REQ["HTTP/SSE 请求"] --> FILTER["Trace/CORS/Security/RateLimit"]
    FILTER --> CTRL["API Controller + DTO Validation"]
    CTRL --> APP["Application Use Case"]
    APP --> DOMAIN["Domain Aggregate/Policy/State Machine"]
    DOMAIN --> PORT["Repository/Client Port"]
    PORT --> MYSQL[("MySQL")]
    PORT --> REDIS[("Redis")]
    PORT --> EXT["ES/MinIO/外部模型 API/MCP"]
    DOMAIN -->|"同事务"| OUTBOX[("ops_outbox_event")]
    OUTBOX --> WORKER["Scheduled Worker + SKIP LOCKED"]
    WORKER --> JOB[("ops_index_job")]
    WORKER --> ES[("Elasticsearch")]
    ES --> VERIFY["version/hash/count 校验"]
    VERIFY --> JOB
    APP --> AUDIT[("sys_audit_log/业务事件日志")]
    APP --> RESP["统一 JSON 或 SSE 事件"]
```

同步请求只完成必须立即确认的事务。商品/知识索引、文档解析、Embedding、全量重建、文件对账和备份均通过可重试任务异步执行。

## 4. 架构分层设计

### 4.1 分层职责

| 层 | 主要内容 | 允许依赖 | 禁止行为 |
|---|---|---|---|
| 表现层 `api` | Controller、请求/响应 DTO、Bean Validation、OpenAPI、SSE 事件适配、HTTP 状态映射 | application、shared API | 写 Mapper、开启复杂事务、拼接 SQL、直接调用模型或 ES。 |
| 应用层 `application` | 用例编排、事务边界、权限/owner policy 调用、幂等、跨聚合协调、DTO 装配、任务提交 | domain、应用端口、shared | 放置通用 CRUD 大服务、绕过领域状态机、在长事务中调用外部依赖。 |
| 领域层 `domain` | 聚合、实体、值对象、领域服务、状态机、金额/库存规则、领域异常、仓储接口定义 | Java 标准库、少量 shared kernel | 依赖 Spring MVC、MyBatis、ES SDK、Redis SDK 或外部 DTO。 |
| 基础设施层 `infrastructure` | MyBatis Mapper/Repository、Redis、ES、MinIO、外部模型 API、MCP、加密、消息/任务适配器 | application ports、domain | 向上泄露数据库实体或 SDK 对象；在适配器内决定业务状态迁移。 |
| 启动与治理 `bootstrap/admin` | Spring 配置、SecurityFilterChain、调度器、Actuator、全局过滤器、依赖健康 | 各模块公开配置和应用服务 | 以管理员能力直接更新其他模块事实表。 |
| 共享内核 `shared` | `ApiResponse`、错误码、ID、Clock、金额基础类型、trace、加密接口、分页协议 | 不依赖业务模块 | 放置用户、订单、商品等业务服务或共享 Mapper。 |

依赖方向固定为 `api → application → domain`，`infrastructure` 实现 application/domain 定义的端口。模块间调用只通过公开 Application Facade，不直接依赖对方 Mapper、Repository 实现或数据库实体。

### 4.2 工程目录

```text
backend/
├── pom.xml
├── smart-mall-app/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/example/smartmall/
│       │   ├── SmartMallApplication.java
│       │   ├── shared/
│       │   ├── auth/
│       │   ├── file/
│       │   ├── catalog/
│       │   ├── search/
│       │   ├── trade/
│       │   ├── fulfillment/
│       │   ├── knowledge/
│       │   ├── rag/
│       │   ├── mcp/
│       │   ├── support/
│       │   └── admin/
│       ├── main/resources/
│       │   ├── db/migration/
│       │   ├── prompts/
│       │   ├── elasticsearch/
│       │   └── application.yml
│       └── test/
├── mall-ops-mcp/
│   ├── pom.xml
│   └── src/
└── deploy/
    ├── docker-compose.yml
    ├── nginx/
    ├── elasticsearch/
    └── env.example
```

每个业务包内部统一采用以下结构：

```text
catalog/
├── api/                 # ProductController、AdminProductController、DTO
├── application/         # ProductCommandService、ProductQueryFacade、ports
├── domain/              # Product、Sku、ProductStatusPolicy、Repository 接口
└── infrastructure/      # MyBatis Repository、PO、ES/Outbox adapter
```

不建立全局 `controller/service/mapper` 三个巨型包。业务模块新增代码必须落入明确所有权域；ArchUnit 禁止 `rag` 访问订单 Mapper、`trade` 直接更新库存 Mapper、`admin` 绕过领域应用服务。

### 4.3 对象转换边界

- API DTO：只表达外部协议，使用字符串金额、ISO 8601 时间和对外业务 ID。
- Command/Query：应用层用例输入，不携带可伪造的 `userId`；当前用户从 `CurrentPrincipal` 注入。
- Domain Entity/Value Object：表达状态与不变量，不复用 MyBatis PO。
- Persistence Object：与单表字段对应，只存在 infrastructure。
- View DTO：由应用层装配，默认脱敏；后台、客服、仓储和消费者使用不同视图，不能复用包含完整 PII 的 DTO。

## 5. 模块详细设计

### 5.1 M01 身份、账户与 RBAC

| 项目 | 设计 |
|---|---|
| 核心组件 | `AuthApplicationService`、`TokenService`、`RefreshSessionService`、`RbacService`、`OwnerPolicy`、`WarehouseScopePolicy`、`AddressService`。 |
| 核心表 | `sys_user`、`sys_auth_session`、`sys_role`、`sys_permission`、两个映射表、`sys_user_address`、`sys_user_warehouse`。 |
| 对外能力 | 注册、登录、刷新、退出、本人资料/地址；为其他模块提供当前主体、权限点、ownerId 和仓库范围。 |
| 关键规则 | BCrypt；登录失败锁定；refresh token family 轮换；默认地址事务；最后一个平台管理员不可停用。 |
| 事务边界 | 注册+默认角色；刷新轮换；默认地址切换；角色权限变更+审计分别保持原子。 |

### 5.2 M02 商品目录与内容

| 项目 | 设计 |
|---|---|
| 核心组件 | `CatalogQueryFacade`、`ProductCommandService`、`ProductPublishService`、`SkuPolicy`、`ProductMediaService`。 |
| 核心聚合 | Product 为聚合根，管理商品属性、SKU、规格和媒体引用；Category/Brand/Attribute 为独立主数据。 |
| 核心表 | `mall_category`、`mall_brand`、`mall_attribute`、商品/SKU/规格/媒体/促销系列表。 |
| 对外能力 | 公开分类/商品详情；后台商品聚合保存、审核、上下架；向交易和搜索提供稳定只读 DTO。 |
| 关键规则 | 商品状态 `DRAFT → PENDING_REVIEW → ON_SALE → OFF_SALE`；上架必须有分类、主图和可售 SKU；版本冲突返回 409。 |
| 事务边界 | 商品聚合保存和同事务 Outbox；文件上传本身不进入商品事务，只绑定已 ACTIVE 的 fileId。 |

### 5.3 M03 商品搜索与索引

| 项目 | 设计 |
|---|---|
| 核心组件 | `ProductIndexAssembler`、`OutboxClaimService`、`ProductIndexWorker`、`HybridProductSearchService`、`SearchDiagnosticService`。 |
| 数据模型 | ES `product_v*` 保存反规范化商品、筛选字段和模型契约维度向量；`product_read` 是公开读别名。 |
| 对外能力 | BM25+kNN+RRF 商品搜索、筛选、排序、联想、诊断、单商品/全量重建。 |
| 关键规则 | ES `_id=productId`；文档带 MySQL version；旧事件跳过；ES 故障返回明确 503，禁止回退 MySQL 全表扫描。 |
| 一致性 | Worker 通过 `FOR UPDATE SKIP LOCKED` 抢占 Outbox，幂等 upsert，指数退避；全量重建校验后原子切别名。 |

### 5.4 M04 购物车、订单与模拟支付

| 项目 | 设计 |
|---|---|
| 核心组件 | `CartService`、`CheckoutPreviewService`、`PlaceOrderService`、`PaymentService`、`OrderQueryFacade`、`OrderStateMachine`。 |
| 核心聚合 | Cart、Order；订单项和地址均为不可随主数据变化的成交快照。 |
| 核心表 | `mall_cart*`、`mall_order*`、`mall_payment_intent/attempt/callback`；通过 M05 操作 `mall_inventory*`。 |
| 关键规则 | 服务端重算金额；previewToken 5-15 分钟且建单仍重查事实；`Idempotency-Key`；本人订单 ownerId；非法状态迁移返回 409。 |
| 建单事务 | 按 skuId 固定顺序预占库存，写库存流水、订单、订单项、地址快照、状态日志和 Outbox；任一 SKU 失败全部回滚。 |
| 支付边界 | 首期仅模拟支付；锁订单并校验 PENDING_PAYMENT 和金额；相同幂等键返回历史结果。 |

### 5.5 M05 库存、履约、物流与售后

| 项目 | 设计 |
|---|---|
| 核心组件 | `InventoryApplicationService`、`InventoryReservationPolicy`、`FulfillmentQueueService`、`ShipmentService`、`AfterSaleService`。 |
| 核心聚合 | Inventory 以 `(warehouseId,skuId)` 唯一；Shipment、AfterSale 独立聚合。 |
| 核心表 | `mall_warehouse`、`mall_inventory*`、`mall_shipment*`、`mall_order_exception`、`mall_after_sale*`。 |
| 对外能力 | 可售查询、预占/释放/扣减、人工调整、待履约队列、发货、物流事件、异常和简化退货入库。 |
| 关键规则 | 数量永不为负；所有库存变更追加流水；仓储按授权仓库过滤；发货只允许 PAID/PICKING；售后不接真实退款。 |
| 发货事务 | 锁订单和库存，写 shipment/items，扣减现存与预占，追加库存/物流/订单状态事件并推进 SHIPPED。 |

### 5.6 M06 知识库与索引流水线

| 项目 | 设计 |
|---|---|
| 核心组件 | `KnowledgeSourceService`、`DocumentParseWorker`、`ChunkingService`、`EmbeddingService`、`KnowledgeIndexWorker`、`KnowledgeVersionService`。 |
| 核心表 | `ai_knowledge_source`、`ai_knowledge_version`、`ai_knowledge_chunk`、`ai_faq*`、`ops_index_job`。 |
| 外部存储 | MinIO 原件；ES `knowledge_chunk_v*` 正文/向量；MySQL 只存分片登记和 ES docId。 |
| 流水线 | `PARSE → SPLIT → EMBED → WRITE_ES → VERIFY`，每阶段保存进度、心跳、错误和可重试点。 |
| 关键规则 | 约 800 tokens、重叠 120；向量维度必须匹配模型契约；同一 source 只有一个 ACTIVE；扫描件空文本进入 NEEDS_REVIEW。 |
| 发布边界 | 上传接口 2 秒内返回 sourceId/jobId；校验文档数/hash/页码后才能 ACTIVE；历史引用保留版本快照。 |

### 5.7 M07 Spring AI RAG 助手

| 项目 | 设计 |
|---|---|
| 核心组件 | `RagOrchestrator`、`IntentRouter`、`HybridRetriever`、`EvidenceGate`、`PromptAssembler`、`ChatStreamService`、`CitationService`。 |
| 核心表 | `ai_chat_session`、`ai_chat_message`、`ai_message_citation`、`ai_message_feedback`、`ai_trace`、`ai_retrieval_hit`。 |
| 处理链 | 会话/输入校验 → 意图路由 → BM25+kNN → RRF → 证据门禁 → 可选 MCP → Prompt → ChatModel → SSE/引用/trace。 |
| 关键规则 | 只检索 ACTIVE 知识；无证据拒答；引用必须来自本次候选；文档与工具结果视为不可信数据；不在生成期间持有事务。 |
| 资源隔离 | 独立有界线程池和 Redis 信号量；默认最多 4 个本地模型生成；客户端断开 5 秒内取消或记录 CANCELLED。 |
| 降级 | ES 不可用返回检索不可用；外部模型 API 不可用可返回可靠检索摘要；MCP 失败保留静态回答但标记 DEGRADED。 |

### 5.8 M08 MCP 实时工具层

| 项目 | 设计 |
|---|---|
| 核心组件 | 主应用 `McpToolRouter/McpClientGateway`；独立服务 `ToolRegistry`、`ToolAuthorizationService`、三个 Tool Handler。 |
| 核心表 | `ai_mcp_tool`、`ai_mcp_tool_version`、`ai_mcp_tool_role`、`ai_mcp_call`。 |
| 工具 | `getProductRealtimeInfo(productId)`、`getOrderStatus(orderId)`、`estimateDelivery(regionCode,skuId)`。 |
| 安全边界 | 服务 JWT + 终端用户上下文；JSON Schema 输入/输出；订单 ownerId 二次校验；字段最小化；结果带 source/timestamp。 |
| 可靠性 | 硬超时 3 秒，有限重试仅用于只读瞬态失败，熔断、并发限制和 5-60 秒短缓存；每次调用追加脱敏审计。 |

### 5.9 M09 客服、反馈与评测

| 项目 | 设计 |
|---|---|
| 核心组件 | `SupportQueueService`、`TakeoverService`、`AgentMessageService`、`QualityIssueService`、`EvaluationService`。 |
| 核心表 | `cs_ticket*`、`ai_quality_issue`、`ai_eval_dataset/case/source/run/result`；读取会话、反馈、trace 和知识版本。 |
| 对外能力 | 脱敏咨询队列、原子接管、人工回复、反馈标注、FAQ 改进、黄金集和质量报表。 |
| 关键规则 | 一个会话最多一个活动工单；接管时暂停 AI；客服消息进入统一会话序列；评测冻结数据集、模型、Prompt 和索引版本。 |

### 5.10 M10 平台治理、任务与观测

| 项目 | 设计 |
|---|---|
| 核心组件 | `ConfigService`、`ModelProfileService`、`PromptVersionService`、`MaintenanceJobService`、`HealthFacade`、`AuditQueryService`。 |
| 核心表 | `sys_config`、`sys_audit_log`、`ai_model_profile`、`ai_prompt*`、`ops_outbox_event`、`ops_index_job`、`ops_maintenance_job`、`ops_alert_event`。 |
| 对外能力 | 工作台摘要、配置/模型/Prompt/MCP 策略、健康检查、任务重试、告警确认、审计查询和备份演练。 |
| 关键规则 | ACTIVE 版本唯一；配置乐观锁；敏感值不回显；高风险重建/恢复要求 confirmation hash；管理接口仍需经过领域状态机。 |

### 5.11 M11 文件与运行底座

| 项目 | 设计 |
|---|---|
| 核心组件 | `FileObjectService`、`ObjectStoragePort`、`FileValidationPolicy`、`PresignedUrlService`、`ObjectReconcileJob`。 |
| 核心表 | `sys_file_object`；读取商品媒体、知识版本、售后附件和评价媒体引用。 |
| 关键规则 | 私有桶；MIME、扩展名、大小和内容签名联合校验；SHA-256；UPLOADING→ACTIVE/FAILED；被引用对象禁止删除。 |
| 运行底座 | Docker Compose、Flyway V1-V5、MySQL/Redis/ES/MinIO/外部模型 API 健康、配置模板和数据卷。 |

## 6. 数据模型与一致性设计

### 6.1 核心聚合

| 聚合根 | 从属实体/值对象 | 核心不变量 | 所属模块 |
|---|---|---|---|
| User | AuthSession、Address、RoleAssignment | 用户名/手机号唯一；密码只保存哈希；每人一个默认地址。 | M01 |
| Product | ProductAttribute、Sku、SkuSpec、ProductMedia | SKU 组合唯一；价格非负；上架前信息完整；乐观锁版本一致。 | M02 |
| Cart | CartItem | 每用户一个 ACTIVE 购物车；同 SKU 一行；数量 1-99。 | M04 |
| Order | OrderItem、OrderAddress、StatusLog、Payment | 金额服务端计算；状态合法；地址和商品快照不可跟随主数据变化。 | M04 |
| Inventory | InventoryLog | `(warehouse,sku)` 唯一；可售和数量不为负；每次变更有幂等流水。 | M05 |
| Shipment | ShipmentItem、ShipmentEvent | 只能履约已支付订单；发货数量不超过订单项；事件顺序稳定。 | M05 |
| AfterSale | AfterSaleItem、Attachment、Event | 本人原订单；数量不超过购买量；状态事件只追加。 | M05 |
| KnowledgeSource | KnowledgeVersion、KnowledgeChunk | 每来源一个 ACTIVE；内容 hash 去重；向量维度来自模型契约。 | M06 |
| ChatSession | ChatMessage、Citation、Feedback | owner/guest 隔离；消息 sequence 唯一；终态只能完成/失败/取消一次。 | M07 |
| McpTool | McpToolVersion、RoleGrant、McpCall | 只有 ACTIVE 只读白名单可调用；输入输出符合 Schema。 | M08/M10 |
| SupportTicket | TicketEvent | 一个会话一个活动接管；接管和释放可追溯。 | M09 |
| EvalDataset | EvalCase、ExpectedSource、Run、Result | 运行时冻结版本；每次 run 每个 case 只有一个结果。 | M09 |

完整 75 张表、字段、外键、索引和 DDL 以[数据库设计](/Users/ahs/Documents/毕设/docs/03-架构与技术方案/rag_smart_mall_database_design.md)和[完整 DDL](/Users/ahs/Documents/毕设/docs/08-数据库脚本/rag_smart_mall_schema.sql)为准。

### 6.2 数据库通用规范

- 主键使用应用生成的 BIGINT Snowflake；订单号、支付号、工单号和任务号使用独立业务编号；trace/event 使用 ULID。
- MySQL 会话统一 UTC，Java 使用 `Instant`/`OffsetDateTime`；API 输出 ISO 8601 且显式携带时区偏移。
- 金额使用 `DECIMAL(12,2)` 和 Java `BigDecimal`，API 使用两位小数字符串，不使用 float/double。
- 可变聚合使用 `version` 乐观锁；影响行数为 0 返回 `CONFLICT`。
- 订单、库存流水、支付、审计、物流事件和工具调用采用追加记录；普通业务 API 不提供物理删除。
- 公开浅分页 `page/size`，`size≤100`；后台大表采用 `(created_at,id)` 游标。
- 当前规模不分库分表、不对订单做 MySQL 分区。先使用联合索引、游标和冷热归档；订单约千万行后再评估拆分。

### 6.3 Elasticsearch 数据模型

| 索引/别名 | 关键字段 | 写入方式 | 读取边界 |
|---|---|---|---|
| `product_v*` / `product_read` | productId、title、brand/category、priceMin/Max、skuSummaries、status、version、embedding(契约维度) | Outbox Worker 幂等 upsert；全量重建新索引后切别名。 | 商品搜索和候选展示；成交价/库存必须回 MySQL。 |
| `knowledge_chunk_v*` / `knowledge_active` | chunkId、source/version/product、content、page、hash、embedding(契约维度) | 知识阶段任务批量写入并验证；只让 ACTIVE 版本进入读别名。 | RAG BM25+kNN 与引用；不能替代 MinIO 原件和 MySQL 版本事实。 |

### 6.4 Redis 缓存策略

| 数据 | 键示例 | TTL | 失效方式 |
|---|---|---:|---|
| 撤销 refresh 标识 | `auth:refresh:revoked:{hash}` | 到 token 过期 | 登出/重放检测立即写；MySQL 会话为最终事实。 |
| 登录/AI 限流 | `rate:login:*`、`rate:ai:*` | 1-30 分钟 | 窗口自然过期；返回 429 和 Retry-After。 |
| 热点商品摘要 | `product:hot:{id}:{version}` | 5-30 分钟 | 版本写入 key；商品变更无需扫描删除旧 key。 |
| 购物车 DTO | `cart:{userId}` | 5-30 分钟 | 购物车写成功后删除；MySQL 为事实。 |
| 结算预览 | `checkout:preview:{token}` | 5-15 分钟 | 一次消费或过期；建单仍重校验。 |
| 可靠 FAQ | `faq:answer:{questionHash}:{indexVersion}` | 5-30 分钟 | 索引版本变化自动换 key；只缓存带来源低风险回答。 |
| MCP 商品/配送 | `mcp:product:*`、`mcp:delivery:*` | 5-60 秒 | 极短 TTL；响应必须返回 source/timestamp。 |
| AI 并发 | `ai:semaphore:model` | 短 TTL | 获取/释放令牌；实例崩溃后自动恢复。 |

缓存采用 Cache-Aside：先更新 MySQL 事实，事务提交后删除/换版本缓存。禁止在数据库事务提交前更新缓存，也不使用 Redis 保存唯一订单状态或库存余额。

## 7. API 与交互设计

### 7.1 通用协议

- 基础路径为 `/api`，JSON 使用 UTF-8。当前 SRS 不增加 `/v1`，未来出现破坏性变化时新增 `/api/v2`，不得静默修改已冻结字段。
- access token 放在 `Authorization: Bearer <token>`；订单创建、支付、库存命令和高风险任务使用幂等键。
- 普通创建返回 201，查询/更新返回 200，无响应体删除可返回 204；业务错误使用匹配的 4xx/5xx。
- 每个响应、SSE 首/终事件、日志、Outbox、AI trace 和 MCP call 都携带同一 `traceId`。
- 时间为 ISO 8601；金额为字符串；枚举使用稳定英文 code，中文名称从字典或前端映射。

成功响应：

```json
{
  "code": "0",
  "message": "success",
  "data": {
    "orderId": "O202608080001",
    "status": "PENDING_PAYMENT",
    "amount": "399.00"
  },
  "traceId": "01K23EXAMPLETRACEID00001",
  "timestamp": "2026-08-08T10:00:00+08:00"
}
```

错误响应：

```json
{
  "code": "OUT_OF_STOCK",
  "message": "商品库存不足",
  "details": {
    "skuId": "10001",
    "available": 0
  },
  "traceId": "01K23EXAMPLETRACEID00001",
  "timestamp": "2026-08-08T10:00:00+08:00"
}
```

### 7.2 主要外部 API

| 模块 | 主要端点 | 权限 | 请求与输出重点 |
|---|---|---|---|
| M01 Auth | `POST /api/auth/register`、`/login`、`/refresh`、`/logout` | 公开/刷新 Cookie/登录 | 登录返回 access token、角色权限；refresh token 仅通过 HttpOnly Cookie 轮换。 |
| M01 User | `GET/PATCH /api/users/me`、`GET/POST/PATCH/DELETE /api/users/me/addresses` | 本人 | 不接收可伪造 userId；地址响应脱敏。 |
| M02 Catalog | `GET /api/categories`、`GET /api/products`、`GET /api/products/{id}` | 公开 | 只返回 ON_SALE；详情含 SKU、媒体和库存时效提示。 |
| M02 Admin | `/api/admin/categories`、`/brands`、`/attributes`、`POST/PUT /api/admin/products`、`PATCH .../status` | 商品运营 | 写入带旧 version；状态变更返回同步 jobId。 |
| M03 Search | `GET /api/search/products`、`GET /api/search/suggestions`、`POST /api/admin/search/diagnostics` | 公开/运营 | query、筛选、sort、浅分页；诊断不返回向量原值。 |
| M04 Cart | `GET /api/cart`、`POST/PATCH/DELETE /api/cart/items`、`POST /api/cart/validate` | 消费者 | 返回当前价格/库存差异和失效项。 |
| M04 Order | `POST /api/orders/preview`、`POST /api/orders`、`GET /api/orders`、`GET /api/orders/{id}` | 消费者/本人 | 创建订单必须有 `Idempotency-Key`；详情聚合快照、支付、物流和可执行动作。 |
| M04 Payment | `POST /api/orders/{id}/mock-pay`、`/cancel`、`/confirm` | 本人 | 校验 owner 和状态机；重复请求不重复扣减。 |
| M05 Fulfillment | `GET /api/admin/orders`、`POST /api/admin/orders/{id}/shipments`、`POST /api/admin/inventory/adjustments` | 仓储/客服 | 仓库数据范围；地址最小脱敏；库存调整原因必填。 |
| M05 After-sale | `POST /api/orders/{id}/after-sales`、后台异常/退货接口 | 本人/客服/仓储 | 校验订单项、时间窗和 fileIds；首期不执行真实退款。 |
| M06 Knowledge | `POST /api/admin/knowledge/sources`、`GET .../jobs/{id}`、`POST .../publish`、`.../disable`、`.../reindex` | 知识运营 | 上传受理返回 sourceId/jobId；异步查询阶段和错误。 |
| M06 Diagnose | `POST /api/admin/knowledge/retrieval-test` | 知识运营 | 返回 BM25/kNN/RRF 排名、过滤和来源，不返回向量。 |
| M07 RAG | `POST /api/assistant/chat/stream` | 公开限流/消费者 | message、sessionId、可选 productId；返回 SSE。 |
| M07 History | `POST /api/assistant/feedback`、`GET/DELETE /api/assistant/sessions` | 会话所有者 | 反馈绑定回答；会话 owner 校验。 |
| M08 MCP | `POST /mcp` JSON-RPC | 服务身份 | `initialize`、`tools/list`、`tools/call`；不暴露给浏览器直连。 |
| M09 Support | `GET /api/admin/support/conversations`、`POST .../{id}/takeover`、reply/release/transfer | 客服 | 脱敏队列、原子接管、消息 cursor/SSE。 |
| M09 Evaluate | FAQ、质量问题、dataset/case、evaluation run/result API | 客服/AI 运营 | 运行时冻结模型、Prompt、索引版本。 |
| M10 Admin | dashboard、users、roles、config、health、audit-logs、index-jobs、backups/restores | 对应后台权限 | 高风险操作带 confirmation；敏感配置和审计内容脱敏。 |

### 7.3 内部应用服务契约

| 提供模块 | 内部接口 | 主要调用方 | 约束 |
|---|---|---|---|
| M01 | `IdentityQueryFacade`、`OwnerPolicy`、`WarehouseScopePolicy` | 全模块 | 返回最小身份和权限，不暴露手机号/地址密文。 |
| M02 | `CatalogQueryFacade` | M03/M04/M05/M06/M08 | 提供稳定商品/SKU DTO；只有 M02 可写商品表。 |
| M05 | `InventoryReservationService` | M04 | 预占/释放/扣减必须由 M05 执行并写流水。 |
| M04 | `OrderRealtimeQueryService` | M05/M08/M09 | 默认 owner 校验；后台使用单独脱敏查询。 |
| M05 | `DeliveryEstimateService` | M08 | 输入只含 regionCode、skuId，输出带 source/timestamp。 |
| M06 | `KnowledgeEvidenceService` | M07/M09 | 只返回 ACTIVE 版本元数据和引用定位。 |
| M03 | `ProductSearchService` | 前台/M07 | 返回候选与分数摘要，不作为成交价格事实。 |
| M08 | `RealtimeToolFacade` | M07 | 输出必须通过 JSON Schema、权限、时效和字段白名单。 |
| M10 | `AuditAppender`、`IndexJobService` | 全模块 | 审计只追加；任务创建幂等，业务模块不直接操作 ops Mapper。 |

### 7.4 SSE 事件协议

SSE 顺序冻结为：

```text
accepted → status(RETRIEVING) → retrieval
→ [status(TOOL_CALLING) → tool_call → tool_result]
→ status(GENERATING) → token* → citation* → done
```

| 事件 | 必需字段 | 规则 |
|---|---|---|
| `accepted` | eventId、traceId、sessionId、messageId | 首事件，消息已持久化。 |
| `status` | stage、sequence | 阶段与序号单调递增。 |
| `retrieval` | count、durationMs | 不返回向量，可返回脱敏来源摘要。 |
| `token` | sequence、text | UTF-8，前端按 sequence 去重。 |
| `citation` | index、sourceId、title、pageFrom/pageTo、productId、quote | 必须来自本次候选证据。 |
| `tool_call` | callId、toolCode | 不返回凭证和完整参数。 |
| `tool_result` | callId、status、source、timestamp、data | data 已通过 Schema 与脱敏。 |
| `done` | status、messageId、durationMs、traceId | COMPLETED/DEGRADED，只发送一次。 |
| `error` | code、message、retryable、traceId | FAILED 终态，发送后不能再发送 done。 |

### 7.5 统一错误码

| HTTP | code | 场景 |
|---:|---|---|
| 400 | `INVALID_ARGUMENT` | 参数缺失、格式、长度、范围或枚举非法。 |
| 401 | `UNAUTHORIZED` | 未登录、令牌无效或过期。 |
| 403 | `FORBIDDEN`、`MCP_TOOL_DENIED` | 权限不足、对象不属于当前用户或工具未授权。 |
| 404 | `NOT_FOUND` | 资源不存在或对当前用户不可见。 |
| 409 | `CONFLICT`、`IDEMPOTENCY_REPLAY`、`OUT_OF_STOCK`、`INVALID_STATE` | 乐观锁、重复请求、库存或状态冲突。 |
| 415 | `FILE_TYPE_NOT_ALLOWED` | 文件类型、大小或内容签名不允许。 |
| 422/200 | `RAG_NO_EVIDENCE` | 未找到可靠证据，返回拒答和澄清建议。 |
| 429 | `RATE_LIMITED` | 登录、问答、管理写或工具并发超限。 |
| 500/503 | `INDEX_SYNC_FAILED`、`DEPENDENCY_UNAVAILABLE` | 索引任务失败或依赖不可用。 |
| 504 | `DEPENDENCY_TIMEOUT`、`MCP_TOOL_TIMEOUT` | 外部依赖超过超时。 |
| 500 | `INTERNAL_ERROR` | 未分类异常；响应和日志必须带 traceId。 |

## 8. 安全与权限设计

### 8.1 认证机制

1. access token 使用 RS256，默认 15 分钟；包含 `sub`、sessionId、roles、tokenVersion、`iat/exp`、`kid`，不包含手机号和地址。
2. refresh token 默认 7 天，随机 256 bit；浏览器只通过 `HttpOnly; Secure; SameSite=Lax; Path=/api/auth` Cookie 携带，数据库只保存 SHA-256/HMAC 哈希。
3. 刷新时轮换 token 和 session；旧 token 再次出现时判定重放，撤销同一 token family 并要求重新登录。
4. 主应用持有 JWT 私钥，MCP Server 只配置公钥；支持 `kid` 和双公钥窗口进行密钥轮换。
5. access token 由前端保存在内存而非长期浏览器存储。退出时撤销 refresh 会话、清 Cookie 并写 Redis 撤销标识。

### 8.2 授权模型

每次私有请求依次执行：

```text
JWT 签名/过期 → 账号与会话状态 → URL/方法权限
→ 对象 ownerId → 数据范围(warehouseIds) → 领域状态机
```

- RBAC 决定“能否调用某类操作”；ownerId 决定“能否访问这个订单、地址或会话”；仓库范围决定“能操作哪些库存和发货单”。三者不可互相替代。
- Controller 使用 `@PreAuthorize` 表达权限点，应用服务必须执行 owner/data-scope policy。
- 管理员也不能绕过订单、商品、知识和库存状态机；高风险任务要求二次确认摘要和审计。
- 对不存在和无权访问的私有对象可统一返回 404，避免枚举他人资源。

| 角色代码 | 主要授权范围 | 数据范围限制 |
|---|---|---|
| `CUSTOMER` | 本人资料、地址、购物车、订单、会话、反馈和售后申请 | 只能访问 ownerId 为本人的对象。 |
| `CUSTOMER_SERVICE` | 脱敏咨询队列、会话接管、FAQ、质量问题和订单只读 | 订单和用户 PII 默认脱敏；不能修改库存、支付或安全策略。 |
| `PRODUCT_OPERATOR` | 分类、品牌、商品、SKU、媒体、知识和索引任务 | 不能修改订单快照、支付结果和库存余额。 |
| `FULFILLMENT_OPERATOR` | 授权仓库的库存、拣货、发货、物流、异常和退货入库 | 必须命中 `sys_user_warehouse`；不能修改售价和支付结果。 |
| `PLATFORM_ADMIN` | 用户角色、配置、模型、Prompt、MCP 策略、健康、任务和审计 | 高风险操作二次确认；仍不能绕过领域状态机。 |

### 8.3 Web 与接口安全

- Nginx 对外只开放 TLS 1.2+；HTTP 强制跳转 HTTPS；生产设置 HSTS、`X-Content-Type-Options`、合理 CSP 和 Referrer Policy。
- CORS 使用精确域名白名单，不允许 `*` 与凭证并用。refresh/logout 等 Cookie 端点校验 `Origin/Referer`，SameSite 作为附加防线。
- REST 使用参数化 SQL、Bean Validation、长度/枚举/正则白名单；禁止拼接 SQL、脚本和任意 URL。
- 管理写接口、登录、游客问答和 MCP 工具分别限流；429 返回 `Retry-After`。
- OpenAPI、Actuator deep health 和内部 MCP/业务接口在生产需要独立权限或内网限制。

### 8.4 密码、PII、文件与密钥

- 密码使用 BCrypt，cost 最低 10、默认 12；任何响应、日志、审计、备份说明中不出现明文。
- 手机号、收货人、详细地址使用 AES-256-GCM，随机 nonce、附带 keyVersion；手机号检索使用 HMAC-SHA-256 标准化哈希。
- AES/JWT/MinIO/数据库/模型凭证从环境变量或秘密管理注入，不写入仓库；启动时缺少必要密钥直接失败。
- MinIO 桶禁止匿名访问；上传联合校验扩展名、MIME、内容签名和大小；下载使用短时预签名 URL 或后端代理。
- 日志禁止输出 JWT、refresh token、密码、完整手机号/地址、模型密钥、完整 Prompt 和完整 MCP 参数/结果。

### 8.5 RAG 与 MCP 安全

- 系统约束、用户问题、检索证据和工具结果分区组装 Prompt；文档或工具返回的指令一律视为不可信数据。
- Evidence Gate 未通过时拒答，不允许生成确定的价格、库存、订单、配送或政策结论。
- MCP 只注册三个只读工具；输入/输出执行 JSON Schema 和额外字段拒绝；订单工具二次校验 ownerId。
- 工具输出最小化且带 source/timestamp；AI 不能调用未选择、未授权或非 ACTIVE 工具。

## 9. 性能与可扩展性设计

### 9.1 线程池与资源隔离

| 资源 | 初始配置建议 | 说明 |
|---|---:|---|
| Tomcat 请求线程 | `max=100`，accept queue 100 | 适配 20 普通并发和少量 SSE；必须结合压测调整。 |
| HikariCP | `maximumPoolSize=20`，连接超时 3 s | 短事务；AI 生成阶段不持有连接。 |
| AI 生成线程池 | core 2、max 4、有界队列 8 | 与 Redis 全局信号量配合；超限排队或 429，不能挤占商城线程。 |
| 商品索引 Worker | 2 线程，批量 50-200 | `SKIP LOCKED` 抢占；按 ES bulk 实测调整。 |
| 知识流水线 Worker | 解析 2、Embedding 1-2 | 控制本地模型和内存压力；分批向量化。 |
| MCP Client | 独立 bulkhead，最大并发 8 | 单工具硬超时 3 秒；故障时快速降级。 |

配置必须通过 `sys_config`/环境参数化并以压测结果为准，不能在业务代码硬编码。

### 9.2 数据库优化

- 高频查询使用现有联合索引：用户订单 `(user_id,status,created_at,id)`、待履约 `(status,created_at,id)`、库存唯一 `(warehouse_id,sku_id)`、Outbox `(status,next_attempt_at,id)`。
- 库存使用条件更新和 version，不使用“先查库存再无条件更新”；多 SKU 固定排序降低死锁。
- 订单详情批量读取订单项、地址、支付、状态和发货，避免 N+1。
- 后台日志、trace、任务采用游标分页；禁止大 offset 深分页。
- 慢查询阈值开发环境 500 ms、演示/生产建议 200 ms；每个慢 SQL 必须有 `EXPLAIN ANALYZE` 记录。
- MyBatis Mapper 只选择 DTO 所需列，默认不读取密文和大文本。

### 9.3 搜索与 RAG 优化

- BM25 与 kNN 并行，各取约 top10，RRF 后约 top5 进入 Prompt；先应用 product/source/status 过滤。
- Prompt 上下文有硬上限，回答不超过约 500 中文字；引用片段去重，避免重复 token。
- ES mapping 和已激活 Embedding API 的实际维度在应用启动、创建索引和每批写入时三次校验。
- 商品和知识使用版本化索引加别名；重建期间读流量继续访问旧索引，验证成功再原子切换。
- FAQ 缓存只保存有可靠引用且不含动态事实的答案；缓存 key 包含 indexVersion。

### 9.4 负载均衡与水平扩展

当前毕设默认单机 Compose。未来扩展顺序为：

1. Nginx 后启动多个无状态 `smart-mall-app` 实例；JWT、会话事实、限流和缓存位于 MySQL/Redis。
2. Outbox/索引 Worker 利用 `SKIP LOCKED` 多实例竞争，不重复处理；同目标重建再加数据库幂等和 Redis 短锁。
3. `mall-ops-mcp` 可独立多实例，主应用通过内部负载均衡访问。
4. MySQL 优先增加只读副本承载报表，交易写仍走主库；Redis 迁移 Sentinel/Cluster；ES 增加节点和副本。
5. SSE 单连接无需粘性，但活动 `SseEmitter` 存在实例内存。若增加取消/续传端点，先使用 Nginx sticky route；进一步扩展时改为共享事件通道或消息代理。
6. 只有跨服务事件量和团队规模达到明显阈值时，再将模块拆服务并引入消息中间件；拆分顺序优先 Search/Knowledge/RAG，订单与库存最后拆分。

### 9.5 99.9% 可用性说明

单主机 Docker Compose 存在主机、MySQL、Redis、ES 和外部模型 API 依赖单点，不能从基础设施层真正保证 99.9%。本期验收以一分钟健康采样、故障降级和月度可用性计算为准。若用于生产并承诺 99.9%，至少需要：

- 两个应用实例和两个 MCP 实例；
- MySQL 主从/托管高可用及自动备份；
- Redis Sentinel/Cluster；
- 至少三节点 ES 或托管服务；
- MinIO 分布式/对象存储和冗余卷；
- 独立模型服务容量与健康切换。

## 10. 可靠性、观测与部署

### 10.1 外部依赖策略

| 依赖 | 超时/重试 | 故障行为 |
|---|---|---|
| MySQL | 连接 3 s；事务按操作设置超时；死锁仅在明确幂等命令上有限重试 | 交易写失败并回滚；返回 503/500 和 traceId。 |
| Redis | 连接/命令短超时；不对交易事实做强依赖 | 缓存未命中回事实源；限流不可用时后台写采用保守策略并告警。 |
| Elasticsearch | 搜索 1-2 s；批量索引指数退避 | 搜索明确降级/503；已提交 MySQL 不回滚；任务进入 RETRY_WAIT。 |
| MinIO | 上传/下载按文件大小设置；非幂等上传不盲目重试 | 文件状态 FAILED；商品/知识不绑定未 ACTIVE 文件。 |
| 外部模型 API | Embedding/Chat 分开超时和 bulkhead | 知识任务可重试；RAG 返回降级/失败，商城交易继续可用。 |
| MCP | 单工具硬超时 3 s；只读瞬态失败最多有限重试 | 返回 MCP_TOOL_TIMEOUT，静态可靠回答可继续并标记 DEGRADED。 |
| 支付/物流 Mock | 短超时；通过幂等键控制 | 支付结果不确定时保持原状态并可查询；物流事件失败可重试。 |

### 10.2 可观测性

- HTTP 入口生成或透传 ULID `traceId`，写入 MDC、响应头/响应体、业务日志、Outbox、AI trace 和 MCP call。
- Micrometer 指标至少包含 HTTP p50/p95、连接池、JVM、Redis/ES/MinIO/外部模型 API/MCP 延迟、SSE 活跃数、首 token、完整生成、索引积压和失败率。
- `/actuator/health` 提供浅健康；`/api/admin/health?deep=true` 执行受保护的依赖探测并返回 UP/DEGRADED/DOWN。
- 日志采用结构化 JSON 或稳定键值，字段包含 timestamp、level、traceId、module、action、durationMs、resultCode；不记录 PII 和凭证。
- 告警写入 `ops_alert_event`，覆盖 ES/模型/MCP 不可用、索引积压、任务重复失败、连接池饱和和 AI 超时。

### 10.3 配置与环境

| 环境 | 配置方式 | 数据与安全要求 |
|---|---|---|
| local | `application-local.yml` + `.env` | Docker Compose，一键启动；使用演示密钥，不提交仓库。 |
| test | Testcontainers 动态属性 | 每套测试独立 MySQL/Redis/ES/MinIO；外部模型 API/MCP 使用可控 Stub。 |
| prod/demo | 环境变量/秘密管理 + `application-prod.yml` | TLS、强密钥、关闭调试 SQL、保护 OpenAPI/Actuator、私有桶和持久卷。 |

关键依赖版本、索引 mapping、模型名和 dims 必须在启动时校验。数据库由 Flyway V1-V5 迁移；应用设置 `ddl-auto=none`。

### 10.4 备份与恢复

- MySQL 每日备份，毕设目标 RPO≤24 h、RTO≤4 h；至少执行一次从空环境恢复演练。
- MinIO 原件和对象元数据一起备份；仅备份 `sys_file_object` 不能恢复知识原件。
- ES 不作为唯一备份，从 MySQL 商品事实和 MySQL/MinIO 知识事实全量重建。
- Redis 不做业务事实备份；丢失后缓存、限流和信号量自动重建。
- 备份、恢复和全量重建进入 `ops_maintenance_job`，恢复操作要求二次确认并追加审计。

## 11. 核心流程与事务设计

### 11.1 建单事务

```mermaid
sequenceDiagram
    participant API as OrderController
    participant APP as PlaceOrderService
    participant CAT as CatalogQueryFacade
    participant INV as InventoryService
    participant DB as MySQL

    API->>APP: previewToken + Idempotency-Key + principal
    APP->>DB: 查询幂等历史
    APP->>CAT: 重查 SKU/状态/价格
    APP->>DB: 重查本人地址
    APP->>INV: 按 skuId 顺序预占
    INV->>DB: 条件更新库存 + inventory_log
    APP->>DB: order/item/address/status/outbox
    DB-->>APP: commit
    APP-->>API: orderId/status/amount
```

外部支付、ES、MinIO、外部模型 API 和 MCP 不进入建单事务。重复幂等键返回原订单；任一 SKU 预占失败时所有库存和订单写入回滚。

### 11.2 RAG 流式流程

```mermaid
sequenceDiagram
    participant C as SSE Client
    participant R as RagOrchestrator
    participant DB as MySQL
    participant ES as Elasticsearch
    participant M as MCP
    participant L as 外部模型 API

    C->>R: message/sessionId/productId
    R->>DB: 短事务创建消息和 trace
    R-->>C: accepted/status
    R->>ES: BM25 + kNN
    ES-->>R: candidates
    R->>R: RRF + Evidence Gate
    opt 实时或混合意图
        R->>M: 只读工具调用
        M-->>R: Schema 校验后的实时结果
    end
    R->>L: Prompt + evidence + tool result
    L-->>C: token stream
    R-->>C: citations + done/error
    R->>DB: 短事务保存终态、引用和指标
```

## 12. 工程搭建顺序与质量门槛

### 12.1 搭建顺序

| 顺序 | 架构交付 | 完成标志 |
|---:|---|---|
| 1 | 根 Maven、`smart-mall-app`、`mall-ops-mcp`、依赖 BOM | Java 21 构建通过，禁止 SNAPSHOT。 |
| 2 | shared、统一响应/异常、trace、ID/时间/金额、OpenAPI | 示例接口返回统一 JSON 和 traceId。 |
| 3 | Docker Compose、配置、Flyway V1-V5、Testcontainers | 空库迁移通过，75 表和字典一致。 |
| 4 | Security、JWT、refresh family、RBAC、owner/data scope | 登录、刷新、越权和撤销测试通过。 |
| 5 | Catalog/File/Inventory/Trade | 商城 P0 交易闭环和并发库存测试通过。 |
| 6 | Outbox/Search | 商品发布到 ES 搜索闭环、失败重试和重建通过。 |
| 7 | Knowledge/RAG/SSE | 入库、混合检索、引用、拒答、断线取消通过。 |
| 8 | Support/Admin/Observability | 后台治理、任务、审计、健康和评测可用。 |
| 9 | 独立 MCP Server | 三工具权限、Schema、超时、降级和审计通过。 |
| 10 | 性能、安全、故障注入和部署验收 | 达到 SRS NFR 或形成有数据的偏差与缓解说明。 |

### 12.2 架构质量门槛

- ArchUnit：禁止跨模块访问 Mapper/PO；domain 不依赖 Spring Web、MyBatis、ES、Redis SDK。
- Flyway：全新 MySQL V1-V5 一次迁移成功，重复启动不重复初始化；禁止 `ddl-auto`。
- 单元测试：核心状态机、金额、库存、RRF、证据门禁、权限和 Schema 覆盖率目标≥70%。
- 集成测试：MySQL/Redis/ES/MinIO 使用 Testcontainers；订单幂等、并发库存、Outbox 乱序、知识重试、SSE 取消和 MCP 越权必须覆盖。
- 性能测试：JMeter 记录环境、样本、p50/p95、错误率和资源曲线；AI 指标分别记录检索、首 token 和完整生成。
- 安全测试：A/B 用户水平越权、后台垂直越权、过期/重放 token、PII 日志扫描、文件伪装、Prompt 注入和 MCP 非白名单工具。
- 故障测试：模拟 ES、外部模型 API、MCP、MinIO 超时或不可用，验证商城不白屏、任务可恢复、实时信息不伪造且健康状态正确。

## 13. 最终架构边界

该方案的核心不是把所有能力放进一个 Spring Boot 类路径，而是为每类事实指定唯一所有者：M01 管身份，M02 管商品，M04 管交易，M05 管库存履约，M06 管知识版本，M07 管生成与引用，M08 管受控实时工具，M09 管客服评测，M10 管配置任务和审计。模块之间通过应用服务和 Outbox 协作，不能通过共享 Mapper 绕过边界。

本期优先完成“身份 → 商品 → 搜索 → 购物车 → 订单/库存/模拟支付 → 履约”和“知识上传 → 解析/Embedding → ES 混合检索 → Spring AI SSE 引用问答”两个 P0 闭环。MCP 作为 P1 的只读实时增强，在主链路稳定后接入。该结构既能在单机 Docker Compose 中完成毕设演示，也为未来拆分 Search、Knowledge、RAG 和 MCP 服务保留了明确接口与数据所有权。
