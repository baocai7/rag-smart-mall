# 智能购物商城最新 UI 驱动的后端、数据库与每日实施计划

> 文档版本：v1.2（独立评审闭环版）  
> 编制日期：2026-09-15  
> 文档角色：后端负责人、数据库负责人、项目执行负责人  
> UI 唯一基线：`/Users/ahs/Documents/毕设/mall-ui-prototype/`  
> 技术与范围最高基线：`/Users/ahs/Documents/毕设/docs/01-任务与开题/毕业设计任务说明书.md`
> 本版变更依据：`/Users/ahs/Documents/毕设/docs/05-评审与报告/后端实施计划独立评审报告.md`

## 1. 文档目的与执行规则

### 2026-10-19 BE-RAG-014 验证补记

- **BE-RAG-014 / 部分 token 后的失败终态与取消复核：已完成。** 编排统一使用同一事件序号，防止 provider 在输出 token 后失败时 error 序号回退；provider 返回后再次检查取消，避免将已取消的部分回答保存为 COMPLETED。
- 定向 `RagChatOrchestrationServiceTests` 通过（6/6）；主模块单元测试通过（351/351，0 失败、0 错误、0 跳过）。
- 已完成切片级安全复核：错误事件使用固定脱敏消息，未返回上游异常正文；本切片未修改认证/权限、SQL/Flyway、Docker 或模型凭证。前端及其他后端工作区改动未纳入切片。
- 完整记录见 `今日完成报告-2026-10-18-后端-BE-RAG-014-失败终态待验证.md`。下一项保持为 ACTIVE Prompt 版本读取、引用/trace/hit 主编排接线、重放/心跳与真实 provider/ES 验收中的首个边界清晰切片。

### 2026-10-19 BE-RAG-015 完成补记

- **ACTIVE Prompt 版本读取：已完成。** 新增 `RagPromptVersionRepository` 的参数化 JDBC 读取，只选择 `SHOPPING_RAG`、`ENABLED` 模板下的 `ACTIVE` 版本；缺失时 fail-closed，不回退到数据库外的生产模板。
- `RagPromptAssembler` 仅允许 `question/context/toolResults/constraints` 四个已定义变量，用户输入、证据和工具结果继续位于独立数据分区；未知变量直接拒绝。
- 定向 Prompt/编排测试 14/14 通过，主模块单元测试 356/356 通过；未发现敏感信息，未修改迁移、Docker、认证或前端文件。
- 完整记录见 `今日完成报告-2026-10-19-后端-BE-RAG-015-ACTIVE-Prompt版本读取.md`。下一项为 trace/hit/citation 与主编排接线。

### 2026-10-19 BE-RAG-016 完成补记

- **trace/hit 主编排接线：已完成。** 成功 RAG 回答在 assistant 消息转为 COMPLETED 前写入现有事务化 `RagTracePersistenceService`，记录 ACTIVE Prompt 版本、RRF 命中、耗时和脱敏 query hash；持久化失败进入既有依赖失败终态。
- 检索端口补充完整候选正文与商品 ID，命中校验使用原文 `content_hash`，不把截断 quote 当作正文保存；citation 仍未伪造，等待来源标题和引用映射端口单独接线。
- 定向 trace/orchestration/SSE 测试 12/12 通过，主模块单元测试 356/356 通过；未修改迁移、Docker、认证或前端文件。
- 完整记录见 `今日完成报告-2026-10-19-后端-BE-RAG-016-trace-hit主编排接线.md`。下一项为 citation 生成与 `ai_message_citation` 接线。

### 2026-10-19 BE-RAG-017 完成补记

- **引用生成与 `ai_message_citation` 主编排接线：已完成。** 检索适配器通过参数化批量读取仍为 ENABLED/ACTIVE 的知识来源标题和版本号；缺失或来源不匹配时 fail-closed，不使用 sourceId 拼接标题。
- 成功回答为每个已选证据生成连续 `CitationSnapshot`，先与 trace/hit 在同一事务边界持久化，再发送带统一序号的 `CITATION` SSE；引用持久化失败不发送 `DONE`，消息不会标记为 `COMPLETED`。
- 定向 citation/adapter/orchestration/SSE 测试 15/15 通过，主模块单元测试 359/359 通过；未修改 Flyway、Docker、认证或前端文件，未发现敏感信息。
- 完整记录见 `今日完成报告-2026-10-19-后端-BE-RAG-017-citation主编排接线.md`。下一项为 Redis-backed SSE 重放/心跳，随后进行真实 HTTP/SSE、provider、Embedding、ES 与 C 端联调。

### 2026-10-19 BE-RAG-018 完成补记

- **Redis-backed SSE 重放窗口与服务端心跳：已完成。** live `RagSseEmitterBridge` 先通过现有事件状态门禁，再将事件写入按 ULID traceId 分区的 Redis list；窗口固定最多 200 条、TTL 最多 5 分钟，并提供按 `Last-Event-ID` 的应用端重放读取。
- bridge 增加 SSE comment heartbeat，生产 stream service 使用共享 scheduler 按默认 10 秒发送，并在完成、超时、断开和错误时取消任务；Redis replay 写入失败 fail-closed，不发送未进入重放窗口的 live 事件。
- 定向 replay/heartbeat/stream 测试 9/9 通过，主模块单元测试 361/361 通过；未修改 Flyway、Docker、认证或前端文件，未发现敏感信息。
- 完整记录见 `今日完成报告-2026-10-19-后端-BE-RAG-018-Redis重放与心跳.md`。下一项为真实 HTTP `Last-Event-ID` 重连入口与 Chat/SSE 故障注入验收。

### 2026-10-19 BE-RAG-019 完成补记

- **真实 HTTP `Last-Event-ID` 重连入口与 owner 鉴权：已完成。** 新增 `GET /api/v1/assistant/chat/stream/{traceId}/replay`；重连先通过数据库按 traceId、assistant 消息、会话状态和当前用户/JWT 或游客 cookie 做 owner-scoped 查询，再读取 Redis 短期窗口。无授权事实时统一返回资源不存在，不凭 traceId 直接读取 replay。
- 重连事件走不写回 Redis 的 `sendReplay` 传输路径，校验 traceId 以及 accepted/done 的 session/message 绑定，避免重复 append、重复创建消息或将 replay 事件再次写入窗口；GET 路径保留游客 owner cookie 的 `permitAll`，owner 解析仍拒绝缺失或无效 cookie。
- 定向 RAG/SSE 测试 25/25、Spring MVC 应用上下文测试 11/11、MySQL owner-scoped repository 集成测试 9/9、主模块全量 Maven 测试 365/365 均通过；未修改 Flyway、Docker 数据或前端文件，未发现敏感信息。
- 完整记录见 `今日完成报告-2026-10-19-后端-BE-RAG-019-HTTP重连入口与owner鉴权.md`。下一项为真实 Chat/SSE 取消、超时、Redis/provider/Embedding/ES 故障注入和 C 端联调。

### 2026-10-13 实施状态补记

本段记录当前代码/实测事实，不改变下文每日计划的退出条件：

| 工作项 | 当前状态 | 下一退出条件 |
|---|---|---|
| OQ-02 / 百炼 Embedding | 已选择 `text-embedding-v4`，Key 已本机配置；真实单条/批量 smoke 均收到 `400 AllocationQuota.FreeTierOnly`，未取得向量 | 用户处理百炼额度/调用策略后重试、实测维度并冻结模型档案；1024 仍为候选，OQ-02 未关闭 |
| ES 8.15.3 + IK | 匹配镜像安装与中文分词实测通过 | 保持 Compose IK override，不删除现有卷 |
| Day31 商品 mapping/alias | 实现与隔离 ES 测试通过，未发布正式业务索引 | 实测 provider、启动校验及完整重建验收 |
| Day32 商品文档 | 应用层稳定 DTO、属性/分类祖先/有效 SKU 装配及批次/维度门禁通过 | 接入真实 Embedding，不能把合成测试向量作为商品数据 |
| Day33 商品同步 | 版本化 upsert、重放、下架隔离、商品 Outbox 领取/租约 token/回收/有界重试、任务登记、成功确认和单调 `search_version` 回写、真实 worker 隔离测试通过 | 百炼真实额度和正式向量维度仍未关闭；商品全量重建与公开搜索 API 后续完成 |
| Day34–35 搜索 | BM25/kNN 端口、并行编排/RRF 接线、共同过滤、前 100 候选浅分页、最低价排序、Embedding 故障降级与有界执行、公开 GET 搜索 API、Redis 按地址原子限流、脱敏 `mall_search_log` 遥测持久化已通过隔离测试；BM25 默认且语义调用默认关闭；商品默认索引分词为 `ik_max_word`、查询为 `ik_smart` | B05 后台搜索分析、每日模型调用数/费用预算、正式索引数据及 alias 发布、数据保留清理、C 端真实联调仍未完成；公开 API 不发布索引，混合价格排序仅针对融合候选，不计 Day34–35 整体完成 |
| Day40–45 知识/RAG | Embedding 适配器、knowledge bulk/read-back、chunk 登记、VERIFY/alias 工具、RRF、证据门禁、ACTIVE Prompt 版本读取、provider-neutral Prompt 分区、有界流执行取消边界、BE-RAG-008 trace/hit 事务化持久化边界、BE-RAG-012 本地检索→证据→Prompt→Chat 流式主编排、BE-RAG-017 引用主编排接线、BE-RAG-018 Redis 重放窗口/心跳和 BE-RAG-019 HTTP 重连入口/owner 鉴权已完成并通过隔离/MySQL/全量测试；BE-RAG-009 登录会话历史、登录用户反馈、消息/引用回看、游客会话创建/历史 owner 和游客→登录归属迁移已补齐并通过测试 | 百炼额度仍阻断真实 query embedding 和 provider 验收；完整知识发布/停用一致性、正式 ES alias/mapping 验收、真实 Chat/SSE 故障注入与 C 端联调仍待完成；游客反馈、删除后匿名指标仍待后续 |
| BE-RAG-010 并发门禁 | Redis Lua 原子地同时占用 owner 与模型配额；用户/游客限额、全局模型限额、可幂等释放租约、过期回收、Redis 故障 fail-closed 已有实现与 Redis 容器测试；全局 429 已带 `Retry-After`/`no-store`；新增有界生成 worker 接线，`finally` 释放 permit，队列拒绝同步释放；BE-RAG-013 补齐 handle 发布前断开取消竞态；BE-RAG-018/019 已完成 Redis replay window、heartbeat 和 HTTP owner-scoped replay | 仍需真实 Chat/SSE HTTP 验证取消/超时、Redis/provider/Embedding/ES 故障终态；FAQ 安全缓存、每日模型调用/费用预算另待实现 |

证据见 `今日完成报告-2026-10-12-后端-Day44A-商品索引mapping与alias.md` 和
`今日完成报告-2026-10-12-后端-Day33C-商品版本写入与下架隔离.md`、
`今日完成报告-2026-10-12-后端-Day40D-百炼额度错误与独立探针.md`、
`今日完成报告-2026-10-12-后端-Day33D-商品Outbox租约与重试.md`、
`今日完成报告-2026-10-12-后端-Day33F-商品Outbox真实worker.md` 和
`今日完成报告-2026-10-13-后端-Day34A-商品双路检索端口.md` 和
`今日完成报告-2026-10-13-后端-Day34B-并行混合检索编排.md` 和
`今日完成报告-2026-10-13-后端-Day34C-商品价格排序.md` 和
`今日完成报告-2026-10-13-后端-Day34D-公开商品搜索接口.md` 和
`今日完成报告-2026-10-13-后端-Day34E-公开搜索限流.md`。

BE-RAG-003 服务层检索实现与隔离测试证据见
`今日完成报告-2026-10-15-后端-BE-RAG-003知识混合检索.md`。

本轮搜索遥测持久化证据见
`今日完成报告-2026-10-13-后端-Day34F-搜索遥测持久化.md`。

本文把最新 UI 中可见的页面、按钮、状态和角色操作转换为可实现、可测试的后端任务，并验证当前 `rag_smart_mall_schema.sql` 是否能够承载这些功能。本文同时给出 16 周、每周 5 个工作日、共 80 个工作日的后端、Vue 联调、实验、论文和答辩综合安排。

执行时遵守以下优先级：

1. 课题技术路线和范围冲突时，以 `毕业设计任务说明书.md` 为准。
2. 页面、布局、交互入口和用户可见状态，以 `mall-ui-prototype/` 为准。
3. 数据事实、状态机和权限不能由 UI 推断，必须由后端 API 和 MySQL 约束保证。
4. 历史 PRD、旧技术方案和旧审计中出现 ItemCF、UserCF、Ollama、行为训练、支付三表强制要求时，不作为本轮执行依据。
5. HTML 原型是 UI 设计稿，不代表功能已经实现；只有 API、迁移、权限和测试同时完成后，功能才能标记为完成。

### 1.1 已审阅需求文档与版本裁决

本次不是只阅读标题或目录，已经核对以下正文、UI 和工程文件：

| 资料 | 已核对内容 | 本轮效力 |
|---|---|---|
| `毕业设计任务说明书.md`（2026-09-15） | 课题范围、技术路线、角色、P0/P1/P2、16 周安排、验收和最终执行口径 | **最高技术与范围基线** |
| `mall-ui-prototype/`（44 个 HTML 页面） | C 端、账户端、管理端的字段、入口、状态和角色任务 | **最新 UI 基线** |
| `智能购物商城产品需求说明书-完整版.docx`（v1.1，2026-09-02） | 完整 PRD、用例、接口、数据和验收；其中仍含 ItemCF、用户行为推荐及支付三表口径 | 需求来源材料；冲突处已被任务说明书覆盖 |
| `prd-handoff-智能购物商城-v1/` | 多角色评审、数据模型、合同、权限、追踪和历史 design gate | 可复用分析材料；不得覆盖最新裁决 |
| `智能推荐模块技术方案.md` | 向量检索、RAG、导购和旧推荐实验方案 | 仅保留与最新任务书一致的向量/RAG内容 |
| `rag_smart_mall_schema.sql` | 75 张表、字段、索引、外键、CHECK、生成列和 seed | 当前目标 DDL，尚非已执行的迁移 |
| `backend/` | Maven 依赖、配置、安全骨架、模块目录、测试和 Compose | 当前实现事实 |
| `后端实施计划独立评审报告.md` | 排期、前端归属、开放问题、降级、并发、实验与数据治理缺口 | v1.2 修订输入；问题关闭状态见第 13 章 |

裁决结果：旧 PRD 中 ItemCF、`mall_user_behavior`、Redis 相似商品表和支付三表“必须实现”的要求不再有效；保留其角色、用例、RAG、检索、权限、质量和异常场景。最新任务说明书明确采用外部 Chat/Embedding API、Elasticsearch 向量检索与 RAG 多轮导购、单表模拟支付，并明确排除 Ollama 与协同过滤。

## 2. 最终范围决策

| 决策项 | 当前执行结论 |
|---|---|
| 模型接入 | Spring AI 对接可配置的外部 Chat API 和 Embedding API，不使用 Ollama。 |
| 商品搜索 | Elasticsearch BM25、结构化过滤、向量 kNN 和 RRF 混合排序。 |
| AI 导购 | 自然语言需求理解、槽位提取、有限轮次追问、向量候选、商品比较和 RAG 证据解释。 |
| 推荐算法 | 不实现 ItemCF、UserCF，不建设协同过滤训练和用户共现相似表。 |
| 首页推荐 | 使用热门、新品、规则场景或当前会话显式需求，不宣称基于历史行为的个性化推荐。 |
| 支付 | P0 只实现模拟支付；支付宝沙箱是 P1 可选，真实资金支付不进入验收。 |
| MCP | P1 增强，首期只允许三个经过授权的只读工具。P0 RAG 不依赖 MCP 才能运行。 |
| 售后 | P1 简化售后；保留最新 UI 的换货选项时，数据库必须增加 `EXCHANGE`。 |
| 个人中心资产 | 优惠券、积分、收藏、浏览记录为 P2；未建表前不得显示成真实账户数据。 |
| 隐私页 | P2；不得出现“行为用于协同过滤推荐”的表述，可保留 AI 显式偏好记忆。 |

### 2.1 评审后确认的执行决策、假设与开放问题

| 编号 | 类型 | v1.2 处理结论 | 负责人 / 截止 | 未关闭时的门禁 |
|---|---|---|---|---|
| DEC-01 | 决策 | 前端复用现有 `mall-web` 做增量改造，不把 44 个 HTML 页面重新开发一遍；HTML 只作为视觉和状态基线。 | 学生 / 已确认 | 禁止另起一套前端。 |
| DEC-02 | 决策 | 正式计划遵循任务说明书“14 周实施与验收 + 2 周论文定稿与答辩”；论文从第 1 周积累素材，第 9 周起每周固定任务成稿。 | 学生 / 已确认 | Gate 必须同时检查系统与论文证据。 |
| OQ-01（对应 TBD-01） | 开放问题 | 选择一个支持 Spring AI/OpenAI-compatible 的外部 Chat API；记录模型名、上下文、流式协议、限额和数据条款，不做多供应商并行。 | 学生提出，导师确认 / Day 05 | 未关闭只允许 Stub 联调，禁止进入正式 RAG Gate。 |
| OQ-02（对应 TBD-02） | 开放问题 | 选择 Embedding API 并实测响应维度；把维度写入 `ai_model_profile` 和索引模板，变更时创建新索引版本并重跑实验。 | 学生提出，导师确认 / Day 05 | 未关闭禁止建立正式向量 mapping。 |
| ASM-01 | 成本假设 | 开发期外部模型费用暂按 **100 元/月硬上限**控制；供应商控制台设置额度告警，应用设置单请求 token、超时和每日调用上限。该金额由导师或学生在 Day 05 调整确认。 | 学生 / Day 05 | 未确认时使用 100 元默认上限，不自动切换未知供应商。 |
| ASM-02 | 数据假设 | 黄金集由学生标注，导师或同学对分层样本的 20% 做独立复核；若无法取得第二标注人，论文必须声明单标注者限制。 | 学生 / 第 9 周 | 不得把未经复核的人工指标描述为客观真值。 |

Day 01-Day 05 必须执行 100 次依赖探针：Chat 非流式 20 次、流式 30 次、Embedding 单条 20 次、批量 20 次、超时/限流/非法请求 10 次。记录成功率、p50/p95、首 token、实际维度、限流头和估算费用。配额耗尽时不自动付费扩容：AI 页面返回可理解的 `MODEL_QUOTA_EXHAUSTED`，提供普通搜索入口；商城交易链路继续工作。

### 2.2 当前实现起点

开始执行每日计划时，项目状态按以下事实认定：

- `backend/smart-mall-app` 和 `backend/mall-ops-mcp` 已经建立 Maven 工程、启动类、统一错误/响应、traceId 和基础 SecurityFilterChain。
- `smart-mall-app` 的业务模块当前主要是 `package-info.java`，尚无认证、商品、订单、搜索、知识或 RAG 的完整 Controller/Service/Repository，不得计为业务完成。
- 主应用尚未完整引入 MySQL、Flyway、Redis、Elasticsearch、MinIO 和 Spring AI RAG 所需依赖。
- 主应用目前对非健康端点默认 `denyAll`，这是安全骨架，不是 JWT/RBAC 已完成；MCP 服务当前公开 `/sse` 和 `/mcp/**`，必须在 P1 接入前改为服务认证和授权。
- `rag_smart_mall_schema.sql` 仍是可评审的完整目标 DDL；已从它拆出 staged 的 `V1`/`V2` 并补充 `V3`/`V4`，但主应用尚未接入 Flyway 运行依赖，因此还不能算已执行的迁移。
- `mall-web` 现有登录、商品、订单、知识和 AI 数据多为浏览器 Mock，只能用于 UI 行为联调，不能作为后端验收证据。

因此，现有代码相当于完成了部分 Day 06-Day 10 的“目录与通用骨架”，但没有达到任何业务 Gate。正式推进仍从 Day 01 的基线冻结和数据库迁移开始，完成项可在当日验收后快速关闭，不能直接跳过测试。

## 3. 当前数据库是否满足

### 3.1 总体结论

当前 SQL 共 75 张表，已经覆盖身份/RBAC、商品、SKU、媒体、购物车、订单、模拟支付、库存、履约、知识版本、RAG 会话、引用、Trace、评测、MCP、客服、任务和审计。

按 44 个 HTML 页逐页核对后，**37 个页面的数据域可由现有表直接承载，7 个页面在首次审查时含有局部缺口或错误口径**。截至 v1.2，静态 UI 文案已修复 5 项，仍有 2 项需要按 P1/P2 范围处理；这不表示 Vue 功能已经实现。第 4 章另把商品页 AI 抽屉 C12 作为逻辑组件单独列出，因此映射项会比 HTML 文件数多 1。

| 页面 | 首次审查问题 | v1.2 状态与处理结论 |
|---|---|---|
| `index.html` | “依据浏览与偏好推荐”暗示行为推荐 | **静态 UI 已修复**为热门、新品与场景规则；Vue 同步列入 FE-01。 |
| `after-sale.html` | UI 有“换货”，数据库类型只有 `RETURN_REFUND`、`REFUND_ONLY` | **待 P1**：执行 DB-02 后开放；未执行前正式 Vue 隐藏换货。 |
| `account.html` | 优惠券、积分、收藏、浏览记录显示真实数值 | **静态 UI 已修复**为规划中；P2 建表前不进入正式联调。 |
| `privacy.html` | 行为推荐、导出、注销和长期偏好缺少事实表/任务表 | 推荐文案**已修复**；导出、注销、长期偏好仍为 **P2 设计占位**，不得接真实按钮。 |
| `admin/settings.html` | 个性化推荐开关与不做协同过滤冲突 | **静态 UI 已修复**为首页规则推荐与 AI 导购配置。 |
| `admin/models.html` | 写死供应商、1024 维和已配置状态 | **静态 UI 已修复**为读取档案；运行值必须由 API 返回，OQ-01/OQ-02 关闭前不得显示已锁定。 |
| `admin/mcp.html` | 工具列表与 SQL seed 不一致 | **静态 UI 已对齐**三个只读工具；Vue/API 仍须按 ACTIVE 注册表动态渲染。 |

结论如下：

- **P0 主链路可以满足**：不需要推倒重建，也不需要为了旧 ItemCF 或旧支付三表方案新增表。
- **P1 售后需要一项迁移**：若 UI 保留“换货”，修改 `mall_after_sale.type` 约束并补齐换货业务规则。
- **P1 MCP 不需要新表**：现有 MCP 表足够，但 UI 工具列表、SQL seed 和接口契约必须统一成同一组工具。
- **P2 账户资产与隐私任务不满足**：需要新增表，或者在正式实现中移除真实数值和操作入口。
- **现有 SQL 没有完整商城演示业务数据**：角色、权限、配置、Prompt 和 MCP 有 seed，但 UI 中商品、订单、库存、知识、会话和评测数字主要是静态样例。
- **当前最大问题不是表数量不足，而是历史文档口径、枚举、演示数据和接口事件不一致。**

### 3.2 可直接使用的表

| 领域 | 可直接使用的表 | 支撑功能 |
|---|---|---|
| 认证与账户 | `sys_user`、`sys_auth_session`、`sys_user_address` | 注册、登录、刷新令牌、账号状态、地址管理、本人数据隔离。 |
| 角色权限 | `sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission`、`sys_user_warehouse` | 消费者、客服、商品运营、履约人员、平台管理员及仓库数据范围。 |
| 文件与配置 | `sys_file_object`、`sys_config`、`sys_audit_log` | 商品图、知识文件、售后附件、版本配置和审计。 |
| 商品目录 | `mall_category`、`mall_brand`、`mall_attribute`、`mall_product`、`mall_sku` 及媒体/规格关联表 | C01-C04、B02-B04。 |
| 搜索 | `mall_search_term`、`mall_search_log`、`ops_outbox_event`、`ops_index_job` | 搜索词、检索日志、MySQL 到 ES 同步和重建任务。 |
| 交易 | `mall_cart`、`mall_cart_item`、`mall_order`、`mall_order_item`、`mall_order_address`、`mall_order_status_log` | C05-C09 购物闭环。 |
| 模拟支付 | `mall_payment` | INIT/PROCESSING/SUCCESS/FAILED/CANCELLED、幂等键、成功唯一和重复支付保护。 |
| 库存履约 | `mall_warehouse`、`mall_inventory`、`mall_inventory_log`、`mall_shipment` 及事件表 | B09-B11、C09。 |
| 售后 | `mall_after_sale` 及 item/attachment/event 表 | C10、B12-B13 的简化售后；换货需迁移。 |
| 知识库 | `ai_knowledge_source`、`ai_knowledge_version`、`ai_knowledge_chunk`、`ai_faq`、`ai_faq_version` | B06-B08、B16、RAG 知识来源。 |
| RAG 会话 | `ai_chat_session`、`ai_chat_message`、`ai_message_citation`、`ai_trace`、`ai_retrieval_hit` | C11、C12、C15、引用和实验指标。 |
| 反馈评测 | `ai_message_feedback`、`ai_quality_issue`、`ai_eval_*` | B17-B19。 |
| MCP | `ai_mcp_tool`、`ai_mcp_tool_version`、`ai_mcp_tool_role`、`ai_mcp_call` | 三个只读工具的版本、授权、Schema 和审计。 |
| 客服运营 | `cs_ticket`、`cs_ticket_event` | B14-B15 会话接管。 |
| 运维 | `ops_maintenance_job`、`ops_alert_event` | B24 健康、任务、告警和高风险操作。 |

### 3.3 必须或条件性修改的数据库项

| 编号 | 优先级 | 修改内容 | 决策与验收 |
|---|---|---|---|
| DB-01 | P0 | 将当前单文件 DDL 和基线 seed 拆为 Flyway `V1` 至 `V5`，保留 75 表最终结构并分离结构与数据迁移。 | 空库一次迁移成功；重复启动不重复 seed；非法状态约束测试通过。 |
| DB-02 | P1 | `mall_after_sale.type` 增加 `EXCHANGE`；统一 API 值为 `RETURN_REFUND`、`REFUND_ONLY`、`EXCHANGE`。 | UI 三个选项都可提交；非法类型返回 422；状态事件可追溯。 |
| DB-03 | P1 | MCP seed 与 UI 列表统一。建议保留 `getProductRealtimeInfo`、`getOrderStatus`、`estimateDelivery` 三个只读工具。 | B23 只展示数据库实际 ACTIVE 工具，不写死四条 Mock；每次调用可按 traceId 查询。 |
| DB-04 | P2 | 若真正实现优惠券，新增 `mall_coupon`、`mall_user_coupon`。 | 领取、使用、过期状态清楚；订单优惠快照可追踪。 |
| DB-05 | P2 | 若真正实现积分，新增 `mall_points_account`、`mall_points_ledger`。 | 余额由流水汇总校验，不允许前端直接修改。 |
| DB-06 | P2 | 若真正实现收藏/浏览记录，新增 `mall_user_favorite`、`mall_browse_history`。 | 仅用于用户查看，不用于 ItemCF/UserCF 训练；支持本人清除。 |
| DB-07 | P2 | 若实现长期 AI 偏好和隐私请求，新增 `ai_user_preference`、`sys_user_consent`、`sys_privacy_request`。 | 同意可撤回；导出/注销有任务状态和审计；偏好来自用户显式输入。 |
| DB-08 | P0 | 建立与最新 UI 场景一致的独立演示数据集，不与 DDL 混写。至少覆盖用户/角色、分类/品牌、12 个 SPU、多个 SKU、库存、购物车、6 种订单状态、模拟支付、物流、知识版本、AI 会话、引用和黄金问题。 | 固定 ID/业务编号和预期结果；重复初始化幂等；前端不再依赖硬编码数字；测试可从空库复现。 |
| DB-09 | P0 | `mall_order` 增加 `request_hash BINARY(32) NOT NULL`，保存规范化建单请求的 SHA-256；订单幂等记录随订单长期保留。 | 同用户、同幂等键、同 hash 返回原订单；同键不同 hash 返回 409 `IDEMPOTENCY_KEY_REUSED`；宕机回滚后无半条订单。 |

数据库迁移顺序固定为“先扩展数据库，再发布兼容代码，再开放 UI”：

1. `V1` 建字典、用户、RBAC、会话、地址、文件、配置和审计。
2. `V2` 建商品、SKU、购物车、订单、单表模拟支付、库存、履约和售后。
3. `V3` 建模型、Prompt、知识、会话、引用、Trace 和 MCP。
4. `V4` 建客服、反馈、评测、Outbox、索引任务、维护任务和告警。
5. `V5` 写字典、五类角色、权限、模型/Prompt 和三个 MCP 工具 seed。
6. `V6` 仅在 P1 Gate 通过后扩展售后 `EXCHANGE`。迁移前检查现有类型，迁移后再发布接受 `EXCHANGE` 的应用；回滚前必须确认没有 `EXCHANGE` 数据，禁止直接缩窄约束导致历史数据失效。
7. P2 账户资产和隐私表各自使用独立迁移，禁止塞回已经发布的 V1-V6 文件。
8. DB-08 的演示数据使用独立 DML 脚本或 `local/test` 初始化器，禁止和建表 DDL 混在同一迁移；生产配置默认不加载演示数据。
9. DB-09 进入尚未发布的订单结构迁移；若 V2 已在任何共享环境执行，则禁止编辑 V2，必须新增前向迁移增加 nullable 字段、回填 hash、校验后收紧为 NOT NULL。

### 3.4 明确不做的数据库改动

- 不新增 `mall_user_behavior` 作为协同过滤数据源。
- 不新增 ItemCF 相似商品表或 Redis 相似表持久化结构。
- P0 不强制把 `mall_payment` 拆成 PaymentIntent/Attempt/Callback 三表。
- MySQL 不保存 embedding 向量正文；只保存模型、版本、hash、ES 文档 ID 和可追踪元数据。
- 不让 MCP Server 直接连接业务表执行任意 SQL。

## 4. 最新 UI 功能、API 与表映射

### 4.1 C 端与账户端

| 页面 | 最新 UI 中需要实现的功能 | 后端能力/API 组 | 主要表 | 结论 |
|---|---|---|---|---|
| A01 登录 | 登录、限流提示、回跳、后台入口区分 | Auth login/refresh/logout | `sys_user`、`sys_auth_session`、审计 | 满足 |
| A02 注册 | 用户名/手机号校验、密码强度、自动登录 | Auth register | `sys_user`、角色关联 | 满足 |
| C01 首页 | 分类、搜索入口、新品/热门、AI 入口、商品卡 | Catalog、Search suggestion | 商品表、ES product、搜索词 | 满足；“依据浏览偏好”文案需改 |
| C02 分类 | 分类树、品牌/价格/可售筛选、排序、分页 | Catalog/Search query | 分类/品牌/商品、ES product | 满足 |
| C03 搜索 | BM25+kNN+过滤+排序、无结果、依赖错误 | Search API | ES product、`mall_search_log` | 满足 |
| C04 商品详情 | SPU/SKU、媒体、价格、库存提示、加购、商品上下文 AI | Catalog detail、Cart、Assistant | 商品/SKU/媒体/库存、知识表 | 满足 |
| C05 购物车 | 加改删选、失效项、金额摘要、登录拦截 | Current cart APIs | `mall_cart`、`mall_cart_item` | 登录用户 P0 满足；游客合并 P1 |
| C06 结算 | 地址、商品快照、备注、金额重算、库存检查、幂等提交 | Checkout preview、Order create | 地址、订单、库存、Redis preview | 满足 |
| C07 支付结果 | 成功、失败、重复支付、重试 | Mock payment API | `mall_payment`、订单状态日志 | 满足；单表即可 |
| C08 订单列表 | 状态筛选、分页、允许操作 | Own order query/actions | 订单及状态日志 | 满足 |
| C09 订单详情 | 支付/地址/商品快照、物流时间线、取消、确认、AI 查询 | Order detail、Shipment | 订单、支付、物流、售后 | 满足 |
| C10 售后 | 订单项、原因、说明、附件、退货退款/仅退款/换货 | After-sale/File | 售后表、文件表 | P1；换货需 DB-02 |
| C11 AI 全页 | 会话、流式状态、引用、拒答、停止、重试、商品比较 | Assistant SSE、Session | 会话、消息、引用、trace、检索命中 | 满足数据需求；接口未实现 |
| C12 AI 抽屉 | 商品上下文、带 productId 提问、结果回到商品 | 同 C11 | 同 C11 + 商品表 | 作为组件实现，不单独建路由 |
| C13 个人中心 | 订单待办、地址、AI 会话、功能导航 | Account aggregate | 用户、地址、订单、会话 | P0 核心满足；资产数字为 P2 |
| C14 地址 | 增删改、默认地址、删除确认、脱敏回包 | Address CRUD | `sys_user_address` | 满足 |
| C15 会话历史 | 会话分页、查看、继续、删除 | Session APIs | 会话、消息、引用 | P1 满足 |
| C16 账号隐私 | 修改凭证、AI 偏好、导出、注销 | Profile/Consent/Privacy job | 用户、会话、审计；P2 新表 | P2 不满足，执行 DB-07 后开放 |

### 4.2 管理端

| 页面 | 角色 | 最新 UI 中需要实现的功能 | 主要表 | 结论 |
|---|---|---|---|---|
| B00 后台登录 | R3-R6 | 独立登录、按角色进入工作台 | 用户、角色、会话 | 满足 |
| B01 工作台 | R3-R6 | 角色化待办、健康摘要、局部降级 | 订单/任务/工单/告警聚合 | 满足，需聚合 API |
| B02 分类品牌 | 商品运营/管理员 | 分类树、品牌、属性、启停用 | 商品目录表 | 满足 |
| B03 商品列表 | 商品运营/管理员 | 筛选、分页、上下架、同步状态 | 商品、SKU、索引任务 | 满足 |
| B04 商品编辑 | 商品运营/管理员 | 草稿、SKU、媒体、规格、发布门禁 | 商品/SKU/文件/Outbox | 满足 |
| B05 索引同步 | 商品运营/管理员 | 对账、重试、单品/全量重建 | Outbox、索引/维护任务 | **部分满足**：已提供商品索引任务列表、详情和 FAILED+DEAD 重试受理；搜索分析、单品/全量重建执行、alias 发布、成本预算、数据保留清理及正式 C 端联调仍待后续切片 |
| B06 知识列表 | 运营/客服/管理员 | 来源、版本、状态、绑定商品、预览 | 知识源/版本/分块 | 满足 |
| B07 上传任务 | 运营/客服/管理员 | 上传、解析进度、失败原因、重试 | 文件、知识版本、索引任务 | 满足 |
| B08 版本回滚 | 商品运营/管理员 | 版本对比、发布、停用、回滚 | 知识版本、任务、审计 | P1 满足 |
| B09 待履约 | 仓储/管理员 | 仓库范围、待拣货、最小 PII | 订单、库存、仓库授权 | 满足 |
| B10 发货物流 | 仓储 | 承运商、单号、商品项、确认发货 | 发货单/事件/库存日志 | 满足 |
| B11 库存盘点 | 仓储/管理员 | 现存/预占/可售、调整原因、流水 | 库存/库存日志 | 满足 |
| B12 异常订单 | 仓储/客服 | 暂停、转客服、恢复、解决 | 订单异常、工单、审计 | P1 满足 |
| B13 退货入库 | 仓储 | 售后校验、入库、库存流水 | 售后、库存日志 | P1 满足 |
| B14 咨询队列 | 客服 | 按意图/命中/错误筛选、脱敏摘要 | 会话、trace、工单 | 满足 |
| B15 接管台 | 客服 | 原子接管、人工回复、结束接管 | 工单事件、聊天消息 | P1 满足 |
| B16 FAQ | 客服/运营 | 草稿、审核、发布、触发索引 | FAQ 版本、知识任务 | 满足 |
| B17 反馈标注 | 客服 | 点赞点踩、问题分类、修复状态 | 反馈、质量问题 | P1 满足 |
| B18 质量报表 | 客服/管理员 | 引用、拒答、检索、延迟指标 | trace、retrieval、eval | P1 满足 |
| B19 黄金集 | 客服/管理员 | 数据集、问题、来源、运行评测 | `ai_eval_*` | P1 满足 |
| B20 用户角色 | 管理员 | 禁用、角色分配、最后管理员保护 | RBAC 表、审计 | 满足 |
| B21 系统参数 | 管理员 | 阈值、topK、超时、功能开关、版本发布 | `sys_config` | 满足 |
| B22 模型 Prompt | 管理员 | 外部模型档案、Prompt 版本、激活/回滚 | model/prompt 表 | P1 满足 |
| B23 MCP 策略 | 管理员 | 工具、Schema、角色、超时、调用日志 | MCP 表 | 表满足，UI/seed 需 DB-03 对齐 |
| B24 健康任务 | 管理员 | MySQL/Redis/ES/MinIO/Model API/MCP、任务重试 | 任务/告警 + Actuator | 满足；不得再显示 Ollama |
| B25 审计 | 管理员 | actor/action/target/trace 查询、脱敏 | `sys_audit_log` | 满足 |
| B26 搜索分析 | 管理员 | 热词、无结果词、搜索趋势 | `mall_search_log` | P2 可选，现有表可聚合 |

## 5. 后端接口基线

所有接口统一使用 `/api/v1` 前缀。列表默认 `page=1&pageSize=20`，后台普通列表使用页码分页，会话、审计和事件流使用游标分页。创建返回 201，删除返回 204，校验失败返回 422，唯一或状态冲突返回 409，未登录返回 401，后台越权返回 403，本人资源可使用 404 隐藏存在性，依赖故障返回 503 并附 `Retry-After`。

| API 组 | 关键接口范围 | 必须保证的规则 |
|---|---|---|
| Auth | register、login、refresh、logout、me、addresses | BCrypt、refresh 轮换、限流、ownerId、地址加密。 |
| Catalog | categories、brands、products、skus、media、publish/off-sale | 公开端只读 ON_SALE；版本冲突 409；发布同事务写 Outbox。 |
| Search | search、suggestions、admin index jobs/rebuild | ES 不可用返回 503；不能静默全表扫；交易前回 MySQL。 |
| Cart | current cart、items、selection、merge | 数量和 SKU 状态重校验；冲突逐行返回。 |
| Checkout/Order | checkout-previews、orders、cancel、confirm | 金额服务端重算；固定 SKU 锁序；Idempotency-Key。 |
| Payment | mock-pay、payment result | 相同幂等键返回原结果；成功支付不能重复推进订单。 |
| Fulfillment | queues、inventory、adjustments、shipments、events | 仓库数据范围；库存不可为负；所有调整有原因和流水。 |
| After-sale | after-sales、attachments、review、receive | 本人订单项、时间窗、类型枚举、事件只追加。 |
| Knowledge | sources、versions、uploads、jobs、chunks、publish/rollback | 2 秒内受理；解析异步；只有 VERIFY 通过的 ACTIVE 版本可检索。 |
| Assistant | chat/stream、sessions、messages、feedback | POST SSE；事件 id/seq/traceId；引用来自当次候选；无证据拒答。 |
| Guide | guide/chat、reset | 槽位来自显式对话；最多有限轮追问；候选来自 ES 向量和过滤。 |
| MCP | internal realtime APIs、tools、tool policies、call logs | 服务认证、角色、ownerId、Schema、3 秒超时、只读、审计。 |
| Admin | dashboard、users/roles、config、health、jobs、audit | `@PreAuthorize`；高风险操作二次确认；敏感值不回显。 |

### 5.1 API 与 SSE 唯一契约

1. OpenAPI、Java DTO、TypeScript 类型和 SQL CHECK 的枚举以 `contracts-v1` 目录生成的版本化清单为唯一来源；旧 `/api` 文档只能作为历史材料。
2. REST 统一 `/api/v1`。页码分页参数为 `page`、`pageSize`，默认 1/20、最大 100；会话、消息、审计、任务和事件使用不可解释游标 `cursor`、`limit`。
3. POST SSE 使用 `fetch` 读取响应流，不使用只能 GET 的原生 `EventSource`。事件顺序固定为 `accepted -> status* -> token* -> citations? -> toolCalls? -> done|error`。
4. SSE 每个事件都包含 `id/type/seq/traceId/data`；客户端用 `Last-Event-ID` 请求重放并按 `id` 去重，服务端只允许一个终态，Redis 最多保留 5 分钟或 200 条。
5. CI 增加契约漂移检测：发现 `/api/` 非版本路径、未知 enum、缺少 `traceId` 或 SSE 事件字段时失败。

### 5.2 幂等与并发规则

| 场景 | 实现与数据规则 | HTTP/结果 | 必须通过的断言 |
|---|---|---|---|
| 同一用户、同幂等键、同请求体重复建单 | 对规范化 JSON 做 SHA-256，`mall_order.request_hash` 与订单一起提交；Redis 60 秒短锁仅用于削峰，不作为事实源。 | 返回原订单，200，并带 `Idempotent-Replayed: true`。 | 只有一个订单、一组订单项和一次库存预占。 |
| 同一用户、同幂等键、不同请求体 | 比较持久化 request hash，不创建或修改订单。 | 409 `IDEMPOTENCY_KEY_REUSED`。 | 原订单和库存保持不变。 |
| 建单事务提交前宕机 | 订单、订单项、地址快照和预占同事务回滚；短锁到期后允许重试。 | 重试按新请求正常执行。 | 不存在半订单、孤立订单项或库存泄漏。 |
| 模拟支付重复请求 | `mall_payment.request_hash` + 唯一键判定；相同请求返回原支付结果。 | 同 hash 重放 200；不同 hash 返回 409。 | 成功支付至多一条，订单只推进一次。 |
| 支付与 30 分钟取消并发 | 锁定订单聚合行并按 version/状态 CAS；先提交的合法状态转换获胜。 | 取消先提交则支付 409；支付先提交则取消任务跳过。 | 不出现 `CANCELLED` 且支付成功，不重复释放库存。 |
| 多 SKU 并发预占 | 按 `warehouse_id, sku_id` 升序锁库存行，校验 `available_qty` 后统一更新。 | 任一 SKU 不足则整个建单 409。 | 无负库存、无部分预占、无死锁重试失控。 |
| ES 收到乱序 Outbox | ES 文档 ID 固定为聚合 ID，使用 `version_type=external_gte` 和 `aggregate_version`；下架写不可搜索 tombstone 文档而非依赖物理删除。 | 旧版本事件记为已忽略，不覆盖新文档。 | 乱序回放后 ES 版本和 MySQL `search_version` 一致。 |
| 并发移除最后管理员 | 先 `SELECT` 锁定 `PLATFORM_ADMIN` 角色行，再统计有效管理员并修改关联。 | 最后一名返回 409 `LAST_ADMIN_REQUIRED`。 | 两个管理员并发降权后至少保留一名。 |

### 5.3 游客身份升级与数据范围

- P0 购物车只支持登录用户；游客购物车合并是 P1。P1 实现时，客户端匿名购物车在登录后逐 SKU 重校验并合并到用户活动购物车，相同 SKU 数量相加但最大 99，失效/下架项返回冲突明细；服务端价格和库存覆盖客户端值。
- 游客 AI 会话以 `guest_key_hash` 归属。登录时只允许绑定当前浏览器持有有效证明、未过期且尚无 userId 的会话；不扫描或合并其他匿名会话，不改变消息顺序，也不产生浏览行为表。绑定操作写审计。
- owner 资源（地址、订单、会话、售后）必须在 SQL 条件中包含当前 userId；未授权访问统一按 404 隐藏存在性。
- 仓储人员只能读取 `sys_user_warehouse` 当前授权仓库的待处理资源；订单转仓后，旧仓库人员只保留已执行事件的脱敏审计可见性，不能继续操作订单；跨仓订单按 shipment/库存行拆分授权，不因能看一个仓库而暴露另一仓地址或库存。

### 5.4 依赖故障与降级矩阵

| 故障依赖 | 受影响功能 | 用户可见行为 | 技术兜底与验收 |
|---|---|---|---|
| MySQL | 登录、商品事实、购物车、订单、后台写操作 | 对相关操作返回 503 和重试提示；静态页面可打开但不能伪造成功。 | 快速失败，禁止写 Redis/ES 形成新业务事实；恢复后无半事务。 |
| Elasticsearch | 搜索、向量导购、RAG 检索 | 搜索显示“搜索暂不可用”并提供分类入口；商品详情和交易仍可用。 | 禁止回退 MySQL 模糊全表扫；记录 `SEARCH_UNAVAILABLE`。 |
| Embedding API | 新商品/知识向量化、向量召回 | 普通 BM25 搜索继续；导购提示语义能力暂不可用。 | 索引任务进入 `RETRY_WAIT`；已存在的 BM25 证据满足阈值时可做受限 RAG。 |
| Chat API / 配额 | AI 生成、槽位抽取 | AI 返回明确错误和普通搜索入口；商品、购物车、订单完全可用。 | 503 `MODEL_UNAVAILABLE` 或 `MODEL_QUOTA_EXHAUSTED`，不自动切换未批准供应商。 |
| Redis | 登录/公开搜索限流、preview、SSE 重放、短期槽位 | 已签发 access token 的普通目录等不依赖 Redis 的只读请求可继续；登录、公开搜索、结算预览、AI 新请求快速失败；断线提示无法恢复。 | 交易事实不丢；refresh 仍以 MySQL session 校验；不得无上限放开登录/公开搜索/AI。 |
| MinIO | 图片/知识/售后附件上传与下载 | 商品使用占位图；上传返回 503；无附件交易仍可继续。 | 任务保持待重试，不把失败文件标为 ACTIVE。 |
| MCP | 实时价格/库存/订单/配送问答 | 静态知识可继续；动态问题明确“暂时无法查询”，提供订单页或商品页入口。 | SSE `toolCalls` 标失败并以 `done(DEGRADED)` 结束；不得用索引旧值冒充实时值。 |

### 5.5 MCP 失败契约

| 内部失败 | 内部 HTTP/错误码 | Assistant SSE 行为 |
|---|---|---|
| 工具超时 | 504 `MCP_TIMEOUT` | `toolCalls` 标记 timeout；有可靠静态证据则继续，否则 `done(DEGRADED)`。 |
| 工具不存在或已禁用 | 404 `MCP_TOOL_NOT_FOUND` | 不尝试猜测工具名，记录安全审计并降级。 |
| 角色无权调用 | 403 `MCP_TOOL_FORBIDDEN` | 对用户只显示“当前操作不可用”，不暴露策略细节。 |
| 查询他人 owner 资源 | 404 `RESOURCE_NOT_FOUND` | 不暴露订单是否存在，记录 DENIED 审计。 |
| 输入/输出 Schema 不符 | 422 `MCP_SCHEMA_INVALID` | 丢弃不可信结果，不注入 Prompt。 |
| MCP 服务不可用 | 503 `MCP_UNAVAILABLE` | 进入依赖降级矩阵，不编造动态事实。 |

### 5.6 数据治理与保留期

| 数据 | P0 保留规则 | 删除/脱敏与日志规则 |
|---|---|---|
| AI 会话与消息 | 默认 30 天；用户主动删除后立即从普通查询隐藏。 | 到期删除或匿名化 userId；质量样本必须单独脱敏，不导出完整原文。 |
| AI trace / 检索命中 | 默认 90 天，论文实验版本冻结到答辩结束。 | query 只存 hash/脱敏摘要；禁止记录完整 Prompt、模型密钥、地址和手机号。 |
| 应用运行日志 | local 7 天，演示/部署环境 30 天。 | 结构化记录 traceId、actorId、action、result、duration、errorCode；自动扫描 token、手机号、地址和 `sk-`。 |
| 审计日志 | 至少覆盖完整项目周期，建议 1 年。 | 追加写；普通业务 API 不允许更新/删除；before/after 仅存脱敏摘要。 |
| 订单/支付/库存流水 | 按交易演示事实长期保留。 | 不随用户清除会话删除；个人标识按 P2 注销规则匿名化。 |
| 上传文件 | 与业务/知识版本生命周期一致。 | 私有桶；删除元数据前先校验引用关系，操作写审计。 |

## 6. 角色任务与验收

| 角色 | 必须能完成的任务 | 必须被拒绝的任务 | 主要页面 |
|---|---|---|---|
| 游客 | 浏览、搜索、公开 AI 商品知识问答 | 结算、订单、地址、本人数据查询 | C01-C04、C11-C12 |
| 消费者 | 加购、结算、模拟支付、本人订单/地址/会话、AI 导购 | 他人订单、他人地址、后台 API | A01-A02、C05-C15 |
| 客服/AI 运营 | 咨询队列、FAQ、脱敏会话、质量标注 | 修改库存、支付、系统安全策略 | B06-B07、B14-B19 |
| 商品/内容运营 | 分类品牌、商品 SKU、媒体、知识资料、索引任务 | 查看完整用户 PII、修改平台 RBAC | B02-B08、B16 |
| 仓储/履约人员 | 授权仓库订单、库存、拣货、发货、退货入库 | 越权仓库、模型配置、角色管理 | B09-B13 |
| 平台管理员 | 用户角色、参数、模型、MCP、健康、任务、审计 | 绕过订单/库存状态机直接改业务事实 | B01、B20-B25 |

每个角色至少编写一条正常流程、一条水平越权、一条垂直越权和一条依赖失败测试。前端菜单隐藏只是体验，后端必须通过 Spring Security、`@PreAuthorize`、ownerId 和 warehouseIds 再次校验。

## 7. 后端工程实施约束

1. 采用模块化单体 `smart-mall-app`，MCP 保持独立 `mall-ops-mcp`；不拆业务微服务。
2. 按 `api/application/domain/infrastructure` 分层，Controller 不直接访问 Mapper。
3. 交易事实只写 MySQL；ES 是可重建读模型；Redis 只放 token、限流、短期 preview、SSE 重放和导购槽位。
4. 商品/知识同步使用事务 Outbox；订单状态由订单状态机服务独占修改。
5. 金额统一 `BigDecimal` 并固定两位小数；客户端金额永不可信。
6. 配置密钥只从环境变量读取；数据库保存配置键或密文，不保存明文 API Key。
7. SSE 每个事件包含 `id`、`type`、`seq`、`traceId`、`data`；Redis 保存最近 5 分钟或 200 条事件。
8. 上传执行 MIME sniff、扩展名/大小白名单、SHA-256 和私有桶；下载使用短时签名 URL 或受控代理。
9. 每个 P0 模块必须同时具备单元测试、集成测试、权限测试和至少一个失败/降级场景。

### 7.1 技术栈能否使用现有 75 张表

**架构上可以，当前工程状态下还不能直接使用。** 表结构与所选技术没有根本冲突，但主应用缺少运行依赖、数据源配置、迁移和 Repository 实现。适配关系如下：

| 技术 | 对现有表/数据的用法 | 兼容判断 | 实现要求 |
|---|---|---|---|
| Java 21 + Spring Boot 3.4.5 | 承载 REST、事务、任务、SSE 和模块化单体 | 兼容 | 保持 Controller → Application → Domain → Infrastructure；外部调用不得占用长事务。 |
| MySQL 8.0.36 | 直接执行包含 JSON、CHECK、生成列、`DATETIME(3)`、`utf8mb4_0900_ai_ci` 的 DDL | 兼容且版本不可降到 MySQL 5.7 | 连接会话固定 UTC；启用严格 SQL 模式；验证 CHECK 真正生效。 |
| MyBatis-Plus 3.5.x + 显式 SQL | 映射 75 张表的普通 CRUD、条件更新、锁和游标查询 | 兼容，但主应用尚未引入运行时依赖 | JSON 使用 Jackson/TypeHandler；BINARY/VARBINARY 使用 `byte[]`；生成列只读；复杂状态机与聚合查询写显式 SQL。 |
| Flyway | 将当前单文件 SQL 变成可重复部署的 V1-V5 和后续迁移 | SQL 包已 staged，运行时当前尚未接入 | DDL 与 DML 分离；迁移发布后不可编辑；空库和升级路径均用 Testcontainers 验证。 |
| Elasticsearch 8.15.3 | 保存 `product_v*` 与 `knowledge_chunk_v*` 搜索/向量读模型 | 兼容，但数据不在 MySQL 向量列中 | MySQL 只存版本、hash、`es_doc_id`；通过 Outbox 重建；RRF/kNN 用 ES 客户端验证，不把 ES 当结算事实源。 |
| Spring AI 1.0.0 | 调外部 Chat/Embedding API，编排 Prompt、Embedding、RAG 和 MCP Client | 兼容，但主应用尚未引入模型 starter | 先锁定模型协议和 embedding 维度；OpenAI-compatible 不代表所有供应商的 embedding 接口完全一致，必要时写 adapter。 |
| Redis 7.2 | refresh 撤销、限流、previewToken、SSE 重放、短期导购槽位 | 兼容，不需要对应持久表 | Redis 丢失不得损坏订单、库存、知识版本和聊天终态；长期偏好不得只存在 Redis。 |
| MinIO | 保存商品媒体、知识原件、售后附件和导出文件 | 兼容 | 对象内容放 MinIO，`sys_file_object` 只存元数据和归属；私有桶、MIME sniff、hash 和短时 URL。 |
| Spring Security 6 | 使用 `sys_user`、会话和 RBAC 表完成认证授权 | 表结构兼容，代码未完成 | 主应用当前除健康接口外 `denyAll`；需实现 JWT/refresh/RBAC/ownerId。MCP 当前公开路径必须改为服务认证。 |
| Vue 3 UI | 通过 `/api/v1` 和 SSE 使用聚合 DTO | 数据域兼容，尚未联调 | 不让 Vue 直接对应单表；价格/库存/权限/状态由后端聚合和校验；删除浏览器 Mock。 |

### 7.2 后端读取真实表数据前的启动门禁

满足以下条件后，才能说“技术栈已经正常使用现有表数据”：

1. `smart-mall-app/pom.xml` 已加入 MySQL Driver、Flyway MySQL、MyBatis-Plus、Redis、Elasticsearch、MinIO、Spring AI、Tika/PDFBox、Resilience4j 和对应 Testcontainers 依赖。
2. Docker Compose 已包含 MySQL、Redis、Elasticsearch、MinIO；当前 Compose 只有两个应用服务，不是完整运行环境。
3. Flyway 能从空库建立 75 张表，并验证第二次启动无漂移；应用禁止 `ddl-auto` 自动改表。
4. 持久化映射完成 `BIGINT UNSIGNED` 63 位 ID 边界、JSON、加密二进制字段、生成列、UTC 时间和 `DECIMAL(12,2)`/`BigDecimal`。
5. DB-08 演示数据可从空库复现，UI 展示的商品、订单、库存、引用和报表均能追溯到数据库/ES，而不是 HTML 常量。
6. MySQL、ES、Redis、MinIO 和模型 API 任一故障都有明确 503/降级路径；交易事实仍以 MySQL 为准。
7. 通过至少一条完整证据链：`页面操作 -> /api/v1 -> 应用服务 -> MySQL/ES -> API DTO -> UI`，并保留接口测试与 SQL/Trace 证据。

### 7.3 前端实施归属与页面策略

现有 `mall-web` 已有 31 个唯一页面编号对应的 Vue 路由以及 AI 抽屉组件，因此选择**增量改造**，不重新开发 44 个 HTML 页面。每个后端领域完成时，同周完成对应 Vue 数据层、错误态、权限态和响应式联调。

| 编号 | 范围 | v1.2 处理方式 |
|---|---|---|
| FE-01 | 首页推荐 | 已移除 `CF | VECTOR`、ItemCF 和浏览行为文案；正式接口为 `/api/v1/recommendations/home`，只返回 `POPULAR/NEW/SCENE/SESSION` 来源。 |
| FE-02 | 公共 API | `.env.example`、HTTP 客户端和 Assistant fallback 统一 `/api/v1`；CI 禁止新增无版本业务路径。 |
| FE-03 | 已有 P0 页面 | A01-A02、C01-C11、C13-C14、B00-B07、B09、B11、B14、B16、B20-B21、B24-B25 复用现有组件，按领域逐步移除 Mock。 |
| FE-04 | P0 缺页/占位 | 增加 B10 发货页面；C12 继续作为商品详情 AI 抽屉；B12/B18 占位不计入 P0 完成。 |
| FE-05 | P1 页面 | C10 换货、C15 会话历史、B08、B12-B13、B15、B17-B19、B22-B23 仅在 P0 Gate 通过后实现。 |
| FE-06 | P2 页面 | C16 隐私任务、B26 搜索分析以及优惠券/积分/收藏/浏览历史不阻塞毕业设计验收。 |

前端页面完成定义：视觉与 `mall-ui-prototype` 对齐；不直接 import `mocks/*`；正常/加载/空/错误/无权限状态可触发；API/SSE 契约测试通过；桌面 1440px 与移动 390px 无溢出；关键流程保留截图和 traceId。

### 7.4 实验协议与指标采集

1. 黄金集最终固定 **80 条**：商品事实 20、商城/售后政策 15、无证据与注入拒答 15、MCP 实时查询 10、单轮/多轮导购 20。第 9 周完成初版，第 10 周复核，第 14 周冻结。
2. 学生完成全部标注；导师或同学分层复核 20%。记录标注人、日期、分歧和最终结论。没有第二标注人时在论文中声明限制。
3. 固定 MySQL 演示数据版本、ES alias/index version、Chat/Embedding model profile、Prompt version、topK、RRF 参数、温度、随机种子或供应商可用的等价确定性配置。
4. 每种实验至少预热后运行 3 次，报告中位数和离散范围；检索质量与生成质量分别统计，不用主观生成分数替代 Recall/MRR。
5. 第 14 周用 3 天分别完成检索、RAG、导购实验，另设 1 天清洗、复核和制图；原始 JSON/CSV、运行参数和 traceId 归档。

| 指标 | 数据来源与计算口径 |
|---|---|
| Recall@5、MRR、NDCG@K | `ai_eval_case`/`ai_eval_case_source` 的期望集合 + `ai_retrieval_hit` 排名，结果写 `ai_eval_result`。 |
| 无结果率、搜索延迟 | `mall_search_log` 的 normalized query、结果数和耗时；区分合法无结果与依赖失败。 |
| 引用正确率、拒答正确率 | `ai_message_citation`、`ai_eval_result` 与人工复核结果。 |
| 首 token、总延迟、错误率 | `ai_trace.first_token_ms/total_ms/status/error_code`。 |
| 槽位完整率、平均追问轮数 | `ai_chat_message.metadata_json.guideSlots/guideRound` 与会话消息序号；正式消息落库时保存槽位快照。 |
| 候选命中率、任务完成率 | `ai_retrieval_hit` 的商品候选与 `ai_eval_case.product_id` 对照；会话终态和人工复核写入运行 `metrics_json`。 |
| 交易不变量 | 订单、支付、库存集成测试；金额、库存、幂等通过率必须 100%。 |

## 8. 16 周、80 个工作日综合实施计划

### 第 1 周：基线、前置决策与设计

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 01 | 冻结任务说明书、v1.2 计划和最新 UI；建立需求/页面/API/表/测试追踪编号；整理开题或中期材料清单。 | 基线清单完成；旧 ItemCF、Ollama、支付三表口径标为历史；学校材料有负责人和日期。 |
| Day 02 | 对 OQ-01/OQ-02 做供应商、协议、数据条款、费用和维度比较；申请测试 Key。 | 候选结论表和 100 次探针脚本准备完成；密钥不入库/代码。 |
| Day 03 | 执行 100 次 Chat/Embedding 探针，记录成功率、p50/p95、首 token、维度、限流与成本。 | 实测报告可复查；不能通过者淘汰。 |
| Day 04 | 由学生提出、导师确认模型与维度；设计 Flyway V1-V5、DB-08 demo 与独立 perf 数据集。 | OQ-01/OQ-02 关闭或 G1 明确阻断；DDL/DML/perf 数据分离。 |
| Day 05 | 冻结状态、金额、分页、错误、幂等、SSE 和降级契约；盘点 `mall-web` 路由；建立论文目录与文献矩阵。 | OpenAPI 公共 Schema、枚举差异、FE-01~06 和论文提纲完成。 |

### 第 2 周：工程底座与通用能力

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 06 | 补齐主应用依赖并做 Java 21 / Boot / Spring AI / MyBatis-Plus / ES 最小兼容启动。 | Maven 依赖收敛；无 SNAPSHOT；兼容性结论表、依赖漏洞扫描和最小启动通过。 |
| Day 07 | 建立 Docker Compose 开发依赖和 `.env.example`。 | MySQL、Redis、ES、MinIO 可启动；无密钥提交。 |
| Day 08 | 实现统一响应、输入白名单、错误码、traceId、结构化日志脱敏和安全响应头。 | 400/401/403/404/409/422/429/503 通过；日志扫描无 token、手机号、地址和 Key。 |
| Day 09 | 接入 Flyway V1-V5，并实测 CHECK、生成列、DATETIME(3)、BIGINT UNSIGNED、collation。 | 空库/重复启动通过；75 表与约束一致；产出逐项验证 SQL。 |
| Day 10 | 建立 OpenAPI、Testcontainers、架构测试和前端契约客户端；完成 G1。 | `/api/v1`、SSE、DTO 和枚举冻结；模型/维度已锁定；CI 全绿。 |

### 第 3 周：认证、账户和 RBAC

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 11 | 实现注册、用户名/手机号规范化、BCrypt 和默认 CUSTOMER 角色。 | A02 成功/重复/非法输入测试通过。 |
| Day 12 | 实现登录、失败计数、账号枚举防护、锁定和 Redis 原子限流。 | A01 正常、错误密码、锁定、429、伪造转发 IP 测试通过。 |
| Day 13 | 实现 RS256 access JWT、HttpOnly refresh Cookie、轮换、退出、精确 CORS 与 Cookie 端点 CSRF。 | refresh 重放撤销 token family；恶意 Origin/缺 CSRF 返回 403。 |
| Day 14 | 实现角色权限、缓存失效、方法授权和锁定角色行的最后管理员保护。 | 五类角色映射、水平/垂直越权和并发降权测试通过。 |
| Day 15 | 实现资料/地址 ownerId；把 A01/A02/C13/C14 Vue 改为真实 `/api/v1` 数据。 | 他人地址返回 404；页面正常/错误/无权限态和移动端联调通过。 |

### 第 4 周：商品目录、SKU、媒体和发布

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 16 | 实现分类、品牌、属性管理和字典缓存。 | B02 树无环；被引用分类不能直接删除。 |
| Day 17 | 实现商品聚合、草稿、乐观锁和后台分页查询。 | B03/B04 保存和冲突测试通过。 |
| Day 18 | 实现 SKU、规格组合、价格校验和可售状态。 | 重复规格组合 409；已交易 SKU 只能停用。 |
| Day 19 | 实现 MinIO 私有上传、MIME/大小/hash 校验和商品媒体关联。 | 非法文件 422；主图唯一；短时访问地址有效。 |
| Day 20 | 实现发布/下架与 Outbox，加入商品演示数据；联调 C01-C04、B02-B04 Vue。 | 发布门禁、乱序基础测试通过；相关页面不再 import 商品 Mock。 |

### 第 5 周：购物车、结算与订单

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 21 | 实现当前用户购物车查询和加购。 | C05 可加购；下架/缺货返回可定位冲突。 |
| Day 22 | 实现数量修改、选择、删除和失效项检查。 | 数量 1-99；服务端结果覆盖客户端金额。 |
| Day 23 | 实现结算预览、地址/SKU/价格/库存重校验和短期 previewToken。 | C06 可显示差异；过期 preview 返回 409。 |
| Day 24 | 按第 5.2 节实现 request hash 幂等建单、快照和固定 SKU 锁序预占。 | 同键同 hash 重放、同键异 hash 409；无负库存和部分订单。 |
| Day 25 | 实现本人订单与状态机；联调 C05-C06、C08-C09 Vue。 | 他人订单 404；购物车、结算、订单页面移除交易 Mock。 |

### 第 6 周：模拟支付、库存与履约

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 26 | 实现 `mall_payment` 模拟支付成功、失败、取消和幂等。 | C07 三种 UI 状态可复现；重复请求返回原结果。 |
| Day 27 | 实现待支付取消、库存释放、确认收货和支付/超时取消竞态。 | 先提交状态获胜；无成功支付且已取消、无重复释放。 |
| Day 28 | 实现仓库、库存查询、调整和库存流水。 | B11 按仓库授权；负库存被阻断。 |
| Day 29 | 实现待履约队列、原子领取和拣货状态。 | B09 只返回授权仓库及最小 PII。 |
| Day 30 | 实现发货/物流与固定交易数据；新增 B10 Vue 并联调 C07、B09-B11。 | 发货事务正确；支付、库存、履约页面无 Mock；G2 商城闭环通过。 |

### 第 7 周：Elasticsearch 商品搜索

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 31 | 使用已关闭的 OQ-02 值建立 mapping、IK、版本化 alias；未关闭则阻断本周。 | `product_v1`/`product_read` 可创建；启动时实测维度一致。 |
| Day 32 | 实现商品 ES 文档装配和 Embedding 适配器。 | 只索引 ON_SALE；文档记录商品版本。 |
| Day 33 | 实现 Outbox Worker、`external_gte`、不可搜索 tombstone、幂等重试。 | 商品更新 60 秒内可检索；任意乱序回放不覆盖新版。 |
| Day 34 | 实现 BM25、kNN、结构化过滤和 RRF 混合搜索。 | C02/C03 分类、品牌、价格、排序和分页通过。 |
| Day 35 | 实现无结果/降级与 B05；联调 C02-C03、B05 Vue。 | ES 停机不扫 MySQL；前端区分无结果与故障并提供分类入口。 |

### 第 8 周：知识文件与索引流水线

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 36 | 实现知识源、版本、列表和绑定商品 API。 | B06 可按状态/商品筛选；版本 hash 去重。 |
| Day 37 | 实现知识文件受理和异步 `ops_index_job`。 | B07 上传 2 秒内返回 sourceId/jobId。 |
| Day 38 | 接入 Tika/PDFBox，保留页码、标题和解析错误。 | PDF/DOCX/HTML/TXT 样本通过；损坏文件进入 FAILED。 |
| Day 39 | 实现清洗、约 800 token 分块、120 overlap 和稳定 hash。 | 相同文件重复处理得到相同 chunk 编号/hash。 |
| Day 40 | 批量 Embedding 写 knowledge 索引；联调 B06-B07 上传/任务 Vue。 | 批次重试、超时、维度错误可观察；知识页面不再使用 Mock。 |

### 第 9 周：知识发布与 RAG 检索

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 41 | 实现 WRITE_ES、VERIFY、SWITCH_ALIAS、DONE 阶段。 | 数量/hash/页码验证失败时不得 ACTIVE。 |
| Day 42 | 实现知识发布、停用、失败重试和分块预览。 | B06/B07/B08 后端能力就绪。 |
| Day 43 | 实现 RAG BM25+kNN 并行召回、过滤和 RRF。 | 固定问题能记录三路排名与耗时。 |
| Day 44 | 实现证据门禁、topK、阈值、冲突检测和拒答。 | 无证据不会生成商品参数、政策或实时事实。 |
| Day 45 | 实现 citation/retrieval hit，扩充黄金集初版至 80 条并完成分层；同步完成论文需求与总体设计章初稿。 | 引用可定位；数据集类别/来源明确；论文前三章或学校等价章节达到可评审状态。 |

### 第 10 周：Spring AI、Prompt 与 SSE

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 46 | **已完成 provider-neutral Chat provider 适配边界**：OpenAI-compatible completion/SSE 增量端口、模型配置、HTTPS/回环地址门禁、有限重试、配额/上游错误归一化和敏感响应不落日志；尚未接入 Spring `SseEmitter`/HTTP。 | 未配置模型明确依赖不可用；17 项本地契约测试和 `smart-mall-app` 全量测试通过；真实 Chat provider smoke、SSE HTTP 接线和 C 端联调仍待后续切片。 |
| Day 47 | 实现 Prompt 版本、证据分区、XSS/Prompt 注入与不可信工具结果防护。 | ACTIVE Prompt 门禁；恶意文档/用户输入/HTML 输出安全测试通过。 |
| Day 48 | **已完成会话持久化、创建入口、游客历史 owner 和游客→登录归属迁移边界**：消息序号、消息状态和 owner/guest 隔离；默认 30 天过期；登录 JWT 和随机 HttpOnly 游客 owner cookie 均可创建会话；持有有效 cookie 的游客可读取自己的会话/消息并软删除；登录后可用当前 cookie + JWT 原子绑定未过期游客会话并写审计。消息 HTTP/SSE 仍待实现。 | MySQL owner 隔离、`FOR UPDATE` 并发序号、游客 cookie 轮换/优先级、缺失 cookie 401、归属切换/审计测试通过；C11 新建/历史/绑定入口已开放，继续会话与 SSE 尚未开放。 |
| Day 49 | **已完成 provider-independent SSE 契约与 Spring MVC `SseEmitter` 发送桥边界**：事件校验、顺序发送、终态关闭、断开/超时状态和发送失败归一化；真实 fetch POST SSE Controller、重连重放和 Chat/检索编排仍待实现。 | 4 项发送桥测试和 `smart-mall-app` 全量测试通过；不宣称 C 端真实 SSE 已联调。 |
| Day 50 | 实现取消、心跳、重放与降级；联调 C04 抽屉/C11 Vue；同步完成论文 RAG 实现章节素材。 | 重连不重复 token；AI 页面不再默认 Mock；流程图、接口与 trace 样例归档。 |

### 第 11 周：向量多轮 AI 导购

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 51 | 定义 category、budget、scenario、specs、excludeBrands 槽位 Schema。 | 槽位只来自当前对话或用户显式偏好。 |
| Day 52 | **已完成 provider-independent 意图/风险规则路由边界**；模型意图识别、槽位提取和普通搜索回退仍待实现。 | 路由枚举、商品 ID 提取、认证门禁和高风险写操作拒绝测试通过；模型解析失败回退尚未接入 HTTP。 |
| Day 53 | 实现商品向量召回、结构化过滤和候选数量判断。 | 推荐候选均为 ON_SALE 且满足硬条件。 |
| Day 54 | 实现有限轮次追问、reset、Redis 短期槽位，并把 guideSlots/guideRound 快照写消息 metadata。 | 达到轮次上限输出候选或无结果；Redis 丢失不伪造长期偏好。 |
| Day 55 | 实现 Top-3 与引用；联调 C04/C11/C12 导购 Vue；同步完成论文导购实现章节。 | 每条理由可追溯；Vue/Java/文档均不存在 CF 通道。 |

### 第 12 周：P0 管理端与角色闭环

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 56 | 实现 B01 角色化聚合 API 和仓库数据范围判定表。 | 不同角色只收到自己的待办；跨仓/转仓权限测试通过。 |
| Day 57 | 完成 B03-B07 管理查询、任务、重试和高风险确认。 | 商品/知识运营主链可从 UI 完成。 |
| Day 58 | 完成 B09-B11 履约、发货和库存管理接口联调。 | 仓储越权、重复发货和负库存测试通过。 |
| Day 59 | 完成 B14/B16 咨询只读队列、FAQ 发布和知识索引联动。 | 客服仅见脱敏摘要；FAQ 发布可改变后续检索。 |
| Day 60 | 完成并联调 B20/B21/B24/B25；产出首版答辩演示脚本与论文实现章初稿。 | P0 管理端无 Mock；401/403/409/503 完整；G5 与论文实现章检查点通过。 |

### 第 13 周：P0 收敛与条件 P1

> Day 60 的 P0 功能 Gate 未通过时，本周全部用于 P0 修复；通过后只选择答辩价值最高且能在本周闭环的 P1，不强行塞满所有 P1。

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 61 | 复查所有 P0 页面/API/表追踪；若选择换货则执行 DB-02，否则正式 Vue 隐藏换货。 | 每项 P0 有实现和测试证据；售后枚举不存在半开放状态。 |
| Day 62 | 执行认证、CSRF、注入、水平/垂直越权、最后管理员、文件与日志脱敏模块级补漏。 | 高危安全用例全部通过；Day 71 只需系统回归。 |
| Day 63 | 按第 5.4 节执行 MySQL/ES/Redis/MinIO/Chat/Embedding/MCP 故障注入。 | 每个故障有稳定错误码、用户动作和 trace；交易不被 AI 故障拖垮。 |
| Day 64 | 执行 SQL/N+1、连接池、缓存失效、限流和核心链路性能基线。 | 发现的问题在模块周关闭；记录 p50/p95/错误率与 EXPLAIN。 |
| Day 65 | 完成 P0 正式 Gate；有余量时实现 C15 会话历史或售后最小闭环。 | P0 全绿才进入实验；未完成 P1 明确延期，不压缩验证。 |

### 第 14 周：实验、部署候选与实施验收

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 66 | 清洗并冻结 80 条黄金集、搜索查询集、模型/Prompt/索引/数据版本；完成 20% 复核。 | 数据集版本不可变；分歧和限制记录完整。 |
| Day 67 | 运行 BM25、纯向量、混合检索实验各 3 次。 | Recall@5、MRR/NDCG、无结果率、延迟原始数据与图表完成。 |
| Day 68 | 运行 RAG 引用、拒答、Prompt 注入、首 token 实验各 3 次。 | 引用正确率、拒答正确率、首 token 和失败样例可追溯。 |
| Day 69 | 运行单轮/多轮导购实验各 3 次。 | 槽位完整率、候选命中率、平均追问轮数、解释正确率和完成率完成。 |
| Day 70 | 复核统计、生成图表、完成新环境部署候选，并撰写论文实验章初稿。 | G3-G5 实验与系统证据齐全；论文实验章数据可复算。 |

### 第 15 周：系统验收与论文初稿

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 71 | 执行全角色、商城、RAG、安全、并发和降级系统级回归。 | 无 P0 缺陷；模块周测试与系统回归证据关联。 |
| Day 72 | 执行 Vue 关键路径 E2E、1440/390 响应式、可访问性和大响应检查。 | 消费者端与必要管理端可运行；无 Mock 事实和关键溢出。 |
| Day 73 | 在空环境执行 Docker、Flyway、demo seed、ES alias、MinIO 初始化和恢复演练。 | 一条命令启动；不依赖开发机历史数据。 |
| Day 74 | 整合需求、设计、实现、测试、实验和图表，完成论文完整初稿。 | 章节、图表、引用、接口和代码事实一致。 |
| Day 75 | 执行格式、引用、查重前自检并提交导师反馈；冻结答辩演示脚本 v1。 | 问题清单有优先级、负责人和截止日。 |

### 第 16 周：缺陷修复、论文定稿与答辩

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 76 | 只修复系统和论文阻断项，重跑受影响测试与实验。 | 修复可追踪，无无关扩范围。 |
| Day 77 | 冻结 OpenAPI、数据库字典、架构图、部署和操作说明。 | 文档、接口、枚举、实现一致。 |
| Day 78 | 根据反馈修改论文、复核引用和实验数字并形成定稿候选。 | 所有结论能回到原始数据、traceId 或文献。 |
| Day 79 | 完整演练前台、后台、AI、拒答、降级和恢复；准备录屏/截图离线材料。 | 连续演示成功，外部 API 不可用时仍能解释和展示证据。 |
| Day 80 | 冻结代码与论文，归档 tag、压缩包、校验值、PPT、演示脚本和复现说明。 | G7 通过；不再临时增加功能。 |

## 9. 每日执行方式

每个工作日按以下顺序执行：

1. 上午先运行上一日测试和依赖健康检查，确认基线没有回退。
2. 当天只完成表中一个主要目标，不并行扩展 P2 页面。
3. 先冻结 DTO、错误码、权限和状态，再写 Controller/Service/Repository。
4. 当天代码必须附带测试；没有测试和接口示例不得标记完成。
5. 下班前记录完成项、失败项、traceId、下一日阻塞和范围变更。

每日完成定义：编译通过、对应测试通过、OpenAPI 更新、数据库迁移可重放、角色权限通过、错误态可从 UI 触发、没有明文密钥和敏感日志。

从第 9 周起，每周至少形成一项可直接进入论文的版本化证据（章节、架构图、流程图、表设计说明、实验数据或测试图表）；论文任务不是“有空再写”，与代码任务具有同等 Gate 效力。

## 10. 阶段 Gate

| Gate | 截止 | 必须满足，否则不得进入下一阶段 |
|---|---:|---|
| G1 数据、依赖与契约 | Day 10 | OQ-01/OQ-02 关闭；100 次探针、兼容启动、Flyway 空库、`/api/v1`/枚举/SSE 冻结；无 ItemCF/Ollama。 |
| G2 商城闭环 | Day 30 | 注册到模拟支付、订单、履约和对应 Vue 可重复演示；金额/库存/幂等正确。 |
| G3 搜索知识 | Day 45 | 商品/知识索引可重建；BM25+kNN+RRF 有固定数据；论文需求与设计章可评审。 |
| G4 RAG 导购 | Day 55 | SSE、引用、拒答、多轮向量导购和 Vue 入口完整；无协同过滤；实现素材已归档。 |
| G5 P0 管理端 | Day 60 | 主要角色 API/UI、健康、任务、审计可联调；首版演示脚本与论文实现章初稿完成。 |
| G6 P0 正式验收/P1 决策 | Day 65 | 安全、并发、性能基线与降级矩阵全绿；只有剩余工期明确时才接收 P1。 |
| G7 实验与部署候选 | Day 70 | 80 条黄金集、三类实验、图表和空环境候选版本可复查；论文实验章初稿完成。 |
| G8 论文与系统初稿 | Day 75 | 系统回归、E2E、恢复演练、论文完整初稿和导师问题单完成。 |
| G9 最终交付 | Day 80 | 新环境可部署；测试/实验可复查；论文、PPT、演示脚本与代码一致。 |

## 11. 立即需要修订的现有口径

1. **已完成（静态 UI）**：首页改为热门、新品与场景推荐；账户资产改为规划中；设置页移除行为推荐；模型页不写死供应商/维度；健康页不显示 Ollama；MCP 页展示三个只读工具。
2. **已完成（Vue 口径）**：`mall-web` 已移除 `CF | VECTOR`、ItemCF、Redis 相似表和“猜你喜欢/协同过滤”文案；API base 已统一为 `/api/v1`。当前仍是规则 Mock，正式联调时按 FE-01 替换为 API。
3. **待 P1 决策**：售后 UI/Java/TypeScript/SQL 统一 `RETURN_REFUND`、`REFUND_ONLY`、`EXCHANGE`；不执行 DB-02 就隐藏换货。
4. **待 P2**：隐私导出/注销、长期偏好和优惠券/积分/收藏/浏览历史只保留设计占位，不接真实操作。
5. **待实施**：MCP 和模型管理 Vue 必须从后端 ACTIVE 注册表/档案读取，不显示静态调用量、测试分数或“已配置”状态。
6. **待实施**：后端补齐 Spring AI、MySQL、Flyway、Redis、Elasticsearch 和 MinIO；当前目录骨架不能按完成统计。数据库迁移 SQL 已 staged，但未通过运行时验证。
7. **待实施**：建立 DB-08 demo 与独立 perf 数据，商品、订单、库存、知识、会话、引用和评测页面逐域移除浏览器 Mock。
8. **已修订目标 DDL**：`mall_order.request_hash` 支持同幂等键不同请求体的可靠判定；迁移方式按 DB-09 执行。

## 12. 最终结论

以最新任务说明书和 `mall-ui-prototype` 为准后，现有数据库无需推倒重建即可启动后端 P0：商城交易、Elasticsearch 混合检索、知识入库、Spring AI RAG 和向量多轮导购都有对应的数据基础。但“表结构可承载”不等于“技术栈已接通”或“表内已有 UI 数据”：当前 44 个 HTML 页面中有 37 个页面的数据域可直接承载，7 个页面需要改文案、改为数据驱动或补 P1/P2 迁移；后端主应用仍缺关键运行依赖和业务实现，UI 样例也尚未形成可重复初始化的数据集。

开发前必须先关闭 OQ-01/OQ-02，并完成模型探针、基线冻结、Flyway 拆分、DB-08/DB-09、依赖与 Compose、接口/枚举/SSE 统一；前端复用 `mall-web` 随领域增量联调。P1 只在 P0 Gate 全绿后处理换货、会话历史、客服接管和 MCP；优惠券、积分、收藏、浏览历史、长期偏好和隐私任务留在 P2。

项目管理时不再以“完成了多少 HTML 页面或建了多少表”判断进度，而以九个 Gate 和可重复的端到端验收判断是否完成。

## 13. 独立评审问题关闭记录

| 评审项 | v1.2 处理 | 状态 | 验证位置 |
|---|---|---|---|
| P0-1 排期与论文冲突 | 按 14 周实施验收 + 2 周论文答辩重排；第 9 周起论文进入 Gate。 | 已解决（计划） | 第 8、9、10 章 |
| P0-2 前端无归属 | 决定复用 `mall-web`，按领域安排联调并列 FE-01~06。 | 已解决（计划）；实现进行中 | 第 7.3、8 章 |
| P0-3 OQ 与成本 | OQ-01/OQ-02 设负责人/Day 05；增加 100 次探针、100 元/月暂定上限和配额降级。 | 已解决（管理机制）；数值待 Day 05 确认 | 第 2.1、8、10 章 |
| P0-4 降级不可验收 | 增加七类依赖降级矩阵。 | 已解决（契约） | 第 5.4 节 |
| P0-5 幂等与并发不明确 | 决定 request hash、409、持久介质、支付/取消竞态、ES external_gte、库存锁序。 | 已解决；目标 DDL 已补字段 | DB-09、第 5.2 节 |
| P0-6 实验偏薄 | 黄金集固定 80 条、20% 复核、三类实验各一天、指标绑定数据源。 | 已解决（协议） | 第 7.4、8 章 |
| P1-1/P1-2 兼容与 MySQL 特性 | Day 06/09 增加最小启动和逐特性 SQL 实测。 | 已解决（计划） | 第 8 章 |
| P1-3 身份升级 | 定义游客会话绑定与 P1 购物车合并边界。 | 已解决（规则） | 第 5.3 节 |
| P1-4/P1-5 管理员与仓库并发边界 | 锁定稳定角色行；定义转仓和跨仓可见性。 | 已解决（规则） | 第 5.2、5.3 节 |
| P1-6 数据治理 | 增加脱敏字段、日志/会话/trace/审计保留期。 | 已解决（规范） | 第 5.6、8 章 |
| P1-7 MCP 错误契约 | 定义 404/403/422/503/504 与 SSE 降级。 | 已解决（契约） | 第 5.5 节 |
| P1-8 测试过晚 | 安全、并发、降级、性能测试移到对应模块和第 13 周，最后只做系统回归。 | 已解决（计划） | 第 8 章 |

评审结论从“B+，排期不可执行”调整为“**关键规划缺陷已闭环，可在 OQ-01/OQ-02 和 G1 通过后执行**”。文档层关闭不等于代码已实现；所有“待实施”项必须以测试、迁移、API、Vue 和 trace 证据转为 Verified。
