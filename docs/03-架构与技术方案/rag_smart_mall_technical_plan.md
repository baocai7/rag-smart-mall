# 基于 Spring AI 与 Elasticsearch 的 RAG 智能购物商城的设计与实现

> **毕业设计技术方案（已按 v1.1 交接包修订）**  
> 技术栈选型、可行性分析与 MCP 集成方案

| 项 | 说明 |
| --- | --- |
| **文档用途** | 开题报告、系统设计说明或论文方案章节初稿 |
| **方案基线** | Java 21 + Spring Boot 3.4.5 + Spring AI 1.0.0 + Elasticsearch 8.15.3 |
| **交付周期** | 3–4 个月，按 14 周主计划并预留 2 周缓冲 |
| **系统形态** | 模块化单体；MySQL 为事务事实源，Elasticsearch 为检索读模型 |
| **智能边界** | RAG 负责稳定知识，MCP 负责实时业务数据与受控工具调用；模型统一走外部 Chat/Embedding API |

> **基线说明**：本文件早期版本曾采用本地 Ollama。当前实施基线以 `prd-handoff-智能购物商城-v1/HANDOFF.md` 和 `contracts/model-provider.md` 为准，不使用 Ollama；供应商、模型名、上下文窗口、限流和 Embedding 维度在 OQ-01/OQ-02 关闭前保持配置化。

> **核心结论**  
> 采用“模块化单体 + 异步索引 + Elasticsearch 混合检索 + Spring AI RAG + 只读 MCP 工具层”的单一路线。该方案在本科毕设周期内能够形成完整的商城业务、知识问答、实时数据查询和可评测闭环。

### 方案边界

首期验收包含商品浏览、分类、搜索、购物车、订单、知识文档导入、RAG 问答和三个只读 MCP 工具。真实支付、复杂推荐训练、多智能体、OCR 全流程和自动下单不纳入首期承诺，以保证核心链路能够在 3–4 个月内完成并稳定演示。

---

## 1. 总体技术决策

本项目建议采用模块化单体，而不是微服务。后端以 Spring Boot 为唯一应用入口，按用户、商品、订单、检索、知识库、RAG 和 MCP 划分内部模块。这样可以减少部署、联调和故障排查成本，同时为后续拆分保留清晰边界。

```
Vue 3 前端
    ↓ REST：商城业务接口；fetch + SSE：AI 流式问答
Spring Boot API（鉴权、商城模块、RAG/MCP 编排）
    ├─ MySQL：用户、商品、库存、购物车、订单的事务事实源
    ├─ Redis：会话、热点缓存、限流和短 TTL 动态缓存
    ├─ MinIO：商品图片、说明书、FAQ 原文件
    ├─ Elasticsearch：商品搜索与 knowledge_chunk 向量检索
    ├─ 外部 Chat API：通过 Spring AI ChatClient 接入
    ├─ 外部 Embedding API：通过 Spring AI EmbeddingModel 接入
    └─ MCP Client → mall-ops-mcp：价格、库存、订单、物流只读工具
```

### 数据职责划分

| 数据或能力 | 权威组件 | 协作规则 |
| --- | --- | --- |
| 用户、商品、SKU、库存、订单 | MySQL 8.0 | 所有写操作在事务库完成，使用 Outbox 或异步任务同步查询副本。 |
| 商品关键词与语义搜索 | Elasticsearch product | 保存反规范化商品数据；BM25、结构化过滤和向量检索服务于读场景。 |
| 说明书、FAQ、售后政策 | Elasticsearch knowledge_chunk | 文档切分、向量化后写入；保存来源、页码、版本和 contentHash。 |
| 会话、热点问答、短期动态结果 | Redis 7.2 | 只做缓存和限流，不作为交易或知识的最终来源。 |
| 实时价格、库存、订单状态、物流 | MCP 工具连接的业务服务 | 回答时按需查询，必须返回来源和时间戳，不能依赖旧索引值。 |

---

## 2. 技术栈选型

以下版本作为可复现实验的基线。正式开发时使用 Spring AI BOM 固定依赖，锁定 Elasticsearch Docker 镜像、Embedding 模型名称和向量维度；不使用 SNAPSHOT 版本。

| 层次 | 明确选型 | 协作方式与理由 |
| --- | --- | --- |
| 语言与运行时 | Java 21 LTS | 长期支持版本，与 Spring Boot 3.x 兼容，降低运行环境不确定性。 |
| 后端框架 | Spring Boot 3.4.5 + Maven 3.9 | 生态成熟，便于整合安全、事务、缓存、监控和 AI 组件。 |
| AI 框架 | Spring AI 1.0.0 BOM | 通过 ChatClient、EmbeddingModel、Document、Advisor 和 MCP Client 解耦模型与业务代码。 |
| Web 与流式接口 | Spring MVC + REST + SSE | 普通商城接口使用 REST；AI 接口使用 SseEmitter 流式返回，避免全面响应式改造。 |
| 认证授权 | Spring Security 6 + JWT + BCrypt + RBAC | 隔离用户与管理员权限，保护订单查询和 MCP 工具调用。 |
| 业务持久层 | MyBatis-Plus 3.5.x + Flyway | SQL 可控，适合商品、SKU、订单的分页和条件查询；Flyway 固化数据库版本。 |
| 事务数据库 | MySQL 8.0.36 | 用户、商品、库存、购物车和订单的强一致事实源。 |
| 缓存 | Redis 7.2 + Spring Data Redis | 会话、热点商品、FAQ、限流和短期动态数据缓存。 |
| 文件存储 | MinIO | 保存商品图片、PDF、DOCX、HTML 等原文件，Docker Compose 可一键部署。 |
| 检索引擎 | Elasticsearch 8.15.3 + IK Analyzer | 同一平台支持 BM25、dense_vector、kNN、品牌/类别/价格等结构化过滤。 |
| 向量字段 | dense_vector：维度从模型契约读取、HNSW、cosine | 首次建索引前锁定维度；模型或维度变更必须新建版本化索引并切换别名。 |
| 聊天模型 | 外部 Chat API（OpenAI-compatible 优先） | 通过配置切换供应商；超时、重试、预算和数据区域由模型契约管理。 |
| Embedding 模型 | 外部 Embedding API（OpenAI-compatible 优先） | 通过配置切换供应商；写入 ES 前强校验实际维度，不把未确认的 1024 写成固定事实。 |
| 文档解析 | Apache Tika 2.9.x + PDFBox 3.x | 通过 Spring AI TikaDocumentReader 统一解析 PDF、DOCX、HTML、TXT。 |
| 前端 | Vue 3.5 + TypeScript 5 + Vite 6 | 开发效率高，中文资料和组件生态成熟，适合商城和后台管理页面。 |
| UI 与状态 | Element Plus + Pinia + Axios | 快速实现商品列表、购物车、订单、后台 CRUD 和 REST 调用。 |
| 部署与测试 | Docker Compose + JUnit 5 + Testcontainers + JMeter | 一键启动依赖服务，完成接口、ES 集成、性能和 RAG 评测。 |

---

## 3. RAG 组件与协作流程

### 3.1 知识入库流程

1. 管理员上传说明书、FAQ、售后政策等资料，原文件保存到 MinIO，并记录 sourceId、商品编号、文档类型和版本。
2. Apache Tika 解析文本，保留标题、页码和来源；扫描型 PDF 若抽取文本过短，标记为待人工处理。
3. 清洗文本后使用 TokenTextSplitter 切分，每块约 800 tokens，重叠约 120 tokens。
4. 调用外部 Embedding API 生成向量，将文本、向量和元数据批量写入 knowledge_chunk 索引；实际维度必须与模型档案和 ES mapping 一致。
5. 以 contentHash 实现幂等导入；文档更新时按 sourceId 删除旧分片后重建，失败任务进入重试队列。

### 3.2 查询与生成流程

1. 用户问题进入 `/api/assistant/chat/stream`，先完成鉴权、商品编号提取和知识/实时意图识别。
2. HybridRetriever 并行执行 BM25 关键词检索与 kNN 向量检索，并使用 productId、类别、文档类型等元数据过滤。
3. 使用 RRF 合并两路结果，初始各取 10 条，最终向提示词注入约 5 条证据；相似度阈值以 0.72 作为初始值，通过黄金问答集校准。
4. PromptTemplate 注入 question、context、source、page 和约束条件，ChatClient 调用已激活的外部 Chat API 生成回答。
5. 后端以 SSE 流式返回回答、引用和查询状态；无证据时明确拒答，不生成看似确定的答案。

### 3.3 索引与提示词设计

| 对象 | 关键字段或参数 | 设计意图 |
| --- | --- | --- |
| product 索引 | title、brand、category、description、price、embedding | 面向商品搜索，支持 BM25、语义召回和结构化过滤。 |
| knowledge_chunk 索引 | content、embedding、productId、source、page、version、updatedAt、contentHash | 面向 RAG，保证证据可追溯、可去重和可按商品过滤。 |
| 提示词模板 | question、context、toolResults、constraints | 模板存放在 `resources/prompts/*.st`，按版本管理并支持回归测试。 |
| 系统规则 | 仅依据证据、无证据拒答、输出来源、实时数据标注时间 | 降低幻觉，并使静态知识与动态业务事实边界清晰。 |

> **明确取舍**  
> 首期不引入独立重排序模型、知识图谱、复杂查询改写或多智能体。先以 BM25 + kNN + 元数据过滤完成可评测的基础 RAG，再根据黄金集结果决定是否增加轻量增强。

---

## 4. 可行性分析

### 4.1 技术可行性

Spring Boot、Spring Security、MyBatis-Plus、MySQL、Redis 和 Vue 均具有成熟生态；Spring AI 已提供 ChatClient、Embedding、Document、VectorStore、Advisor 和 MCP 适配能力。Elasticsearch 8.x 同时支持 BM25、dense_vector、近似 kNN 和条件过滤，因此商品检索与知识检索不需要额外引入 Milvus 等第二向量平台。

文档处理链路可以通过 MinIO、Apache Tika、TokenTextSplitter、外部 Embedding API 和 Elasticsearch 串联完成。开发环境由 Docker Compose 启动商城依赖，模型服务通过外部 API 配置接入；这样既保持单机可演示，也避免把实现绑定到本地推理运行时。

### 4.2 架构合理性

采用模块化单体可以减少微服务注册、链路追踪、部署和联调开销。MySQL 负责强事务，Elasticsearch 负责查询读模型，Redis 负责缓存，MCP 负责实时业务数据，四类组件职责互不替代。商品更新使用 Outbox 表或事务提交后的异步任务同步 ES，避免将 Elasticsearch 误用为交易数据库。

RAG 与 MCP 的边界也符合数据时效性原则：商品说明、规格和售后规则适合索引；价格、库存、订单和物流需要请求时查询。混合问题则将 ES 证据和 MCP 结构化结果分区注入提示词，由实时工具结果覆盖同名的旧索引字段。

### 4.3 性能预期与评测

| 指标 | 毕设目标 | 测量方式 |
| --- | --- | --- |
| 数据规模 | 1–10 万商品或知识分片 | 使用固定样本集导入并记录索引耗时。 |
| ES 检索 p95 | 约 300–500 ms 以内 | JMeter 或 Gatling 压测 BM25、kNN 和混合查询。 |
| MCP 工具 p95 | 本地工具约 500 ms 以内 | 分别测量正常、缓存命中和超时场景。 |
| 端到端问答 | 高性能机器约 2–8 秒；纯 CPU 可能更慢 | 区分检索、工具、首 token 和完整生成耗时。 |
| 检索质量 | Recall@5、MRR 或 nDCG | 建立 100–300 条中文黄金问题集。 |
| 生成质量 | 引用正确率、基于证据回答率、拒答率 | 人工标注与规则检查结合。 |

> 上述数值是论文验收目标，不是生产环境容量承诺；大模型生成通常是端到端延迟的主要来源。

### 4.4 开发周期

| 周期 | 主要交付物 | 阶段门槛 |
| --- | --- | --- |
| 第 1–2 周 | 需求冻结、数据库设计、Docker 环境、Spring AI/ES POC | 100 条中文资料完成索引和一次问答闭环。 |
| 第 3–5 周 | 用户、商品、SKU、购物车、订单和 RBAC | 商城基本流程可独立演示。 |
| 第 6–7 周 | 商品索引、知识索引、中文分词、混合检索 | 关键词和语义查询均可返回可追溯结果。 |
| 第 8–10 周 | Tika、分块、Embedding、Prompt、SSE、引用 | RAG-only 链路稳定并可评测。 |
| 第 11–12 周 | MCP Server、三项只读工具、权限、审计 | RAG + MCP 混合问题可降级。 |
| 第 13–14 周 | 黄金集、压测、安全测试、论文实验 | 指标、日志和部署脚本齐全。 |
| 第 15–16 周 | 缓冲、修复、答辩材料和演示数据 | 冻结功能，避免扩展影响主链路。 |

### 4.5 主要风险与应对

| 风险类别 | 可能表现 | 应对策略 |
| --- | --- | --- |
| 版本兼容 | Spring AI、MCP 或 ES API 变化 | 固定 BOM、Docker 镜像和模型版本；用集成测试和契约测试验证启动与检索。 |
| 向量配置 | Embedding 维度与 Mapping 不一致 | 从 `contracts/model-provider.md` 读取并在启动、建索引、批量写入三处校验；更换模型或维度时新建索引并重建。 |
| 检索质量 | 中文型号、品牌或同义表达召回不足 | IK + BM25 + kNN + Metadata 过滤；用黄金集校准阈值和 topK。 |
| 数据一致性 | MySQL 更新而 ES 仍为旧数据 | Outbox、幂等 upsert、失败重试、版本号和定时全量校验。 |
| 外部模型 API | 限流、超时、区域或预算约束影响问答 | 配置化超时/重试/熔断、并发隔离、预算计数、降级到可靠检索摘要；接口层隔离供应商实现。 |
| 幻觉与注入 | 无证据生成、文档指令污染提示词 | 相似度阈值、无证据拒答、来源引用、内容分区和提示词隔离。 |
| MCP 可用性 | 工具超时、返回脏数据或模型不主动调用 | Schema 校验、2–3 秒超时、熔断、短 TTL 缓存、规则路由和手工调用回退。 |
| 范围失控 | 同时实现支付、推荐、多代理和微服务 | 冻结 MVP；核心 RAG 先交付，MCP 只做只读工具，预留两周缓冲。 |

---

## 5. MCP 集成方案

### 5.1 角色定位

MCP 定位为动态业务数据与外部工具接入层，不替代 Elasticsearch RAG，也不作为第二个向量数据库。RAG 负责商品描述、使用方法、规格和售后政策；MCP 负责需要实时读取或授权校验的库存、价格、促销、订单和物流数据。

| 问题或数据类型 | 处理组件 | 理由 |
| --- | --- | --- |
| 商品介绍、规格、说明书 | Elasticsearch RAG | 相对稳定，适合预先解析、向量化和引用。 |
| 使用方法、FAQ、售后政策 | Elasticsearch RAG | 需要结合来源和页码，适合知识检索。 |
| 当前价格、库存、促销 | MCP 工具 | 易变数据不能依赖旧向量或旧商品索引。 |
| 订单状态、物流预计时间 | MCP 工具 | 需要用户权限和查询时的最新状态。 |
| 下单、支付、退款 | 首期不开放 | 属于高风险写操作，应在后续具备确认、幂等和审计后再扩展。 |

### 5.2 部署与工具范围

Spring Boot 后端增加 MCP Client 和 RagMcpOrchestrator，使用 Spring AI MCP Client 的工具回调机制接入一个独立的 mall-ops-mcp Server。毕设阶段采用 HTTP + SSE 单一传输方式，MCP Server 通过受控服务接口访问 MySQL、Redis 和物流 Mock REST 服务。

| 工具 | 数据来源 | 返回内容 |
| --- | --- | --- |
| getProductRealtimeInfo(productId) | 商品、库存和促销服务 | 当前价格、库存、促销、source、timestamp、available。 |
| getOrderStatus(orderId) | 订单服务或订单 Mock | 订单状态、更新时间和可展示的物流阶段。 |
| estimateDelivery(address, sku) | 物流 Mock REST | 预计配送时间、服务可用性和查询时间。 |

> **安全边界**  
> MCP 不直接暴露 Elasticsearch、数据库 SQL、Shell 或任意 URL。工具采用白名单和 JSON Schema；MCP Server 根据 JWT 上下文重新校验用户与订单归属，工具输出只返回必要字段。

### 5.3 MCP 与 RAG 协作流程

1. 请求进入会话编排器，完成鉴权、意图识别和风险判断，区分纯知识、实时查询和混合问题。
2. 纯知识问题执行 Elasticsearch 混合检索，再由 PromptTemplate 和 ChatClient 生成带来源回答。
3. 混合问题先获取 ES 静态证据，再向模型暴露允许调用的 MCP 工具 Schema。
4. 模型或规则路由器通过 MCP Client 发起 JSON-RPC tools/call；MCP Server 返回结构化 JSON。
5. 编排器校验字段、权限和时间戳，将 MCP 数据与 ES 片段分区放入最终提示词。实时价格和库存覆盖同名旧索引字段。
6. 工具超时或不可用时，仅返回可靠的静态知识，并明确提示实时信息暂时不可用；禁止模型猜测动态数据。

```
用户问题 → Intent / Risk Router
    ├─ 纯知识：ES BM25 + kNN → PromptTemplate → 外部 Chat API → SSE
    └─ 混合问题：ES 证据 + MCP tools/call → 结构化结果校验
                     → 实时字段优先 → 外部 Chat API → 来源与时间戳 → SSE
```

### 5.4 安全、性能与治理

- MCP Client 传递 JWT 身份上下文，MCP Server 对 orderId、productId 和用户权限二次校验；模型不能自行决定越权身份。
- 参数执行 JSON Schema、枚举值、长度和数量上限校验；工具采用白名单，默认只读。
- 设置 2–3 秒超时、限流、熔断和最多并行 2 个工具；库存缓存约 5–15 秒，促销缓存约 30–60 秒，并标注时间。
- 工具结果视为不可信外部数据，防止其覆盖系统提示词；对订单和个人信息脱敏，记录 traceId、工具名、耗时和结果码。
- 测试中对比 RAG-only 与 RAG+MCP 的准确率、引用正确率、工具成功率、p95 延迟和故障降级行为。

---

## 6. 最终落地建议

> **主线**  
> 先完成“商城业务 → Elasticsearch 混合检索 → Spring AI RAG → SSE 流式回答 → 引用与评测”的闭环；MCP 在主线稳定后接入，作为实时业务数据层。

最终验收应证明三件事：

1. MySQL、Elasticsearch、Redis 和 MinIO 的职责边界清晰；
2. RAG 能够基于商品知识提供有来源的回答，并在无证据时拒答；
3. MCP 能够在权限、超时和降级控制下补充实时价格、库存、订单和物流信息。

在此范围内，系统技术风险属于可控的中等风险，能够在 3–4 个月内完成原型、实验、部署和论文验证。生产级高并发、真实支付、强实时库存和复杂推荐不应写入本毕设的性能承诺。
