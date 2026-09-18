# 《智能购物商城设计与实现》产品需求说明书

## 文档定位

| 项目 | 内容 |
|---|---|
| 项目名称 | 智能购物商城设计与实现 |
| 文档类型 | 产品需求说明书（PRD） |
| 面向对象 | 毕业设计作者、指导教师、开发与测试人员、答辩评审者 |
| 产品形态 | 消费者商城前台 + 运营管理后台 + RAG/MCP 智能服务层 |
| 当前版本 | v1.1-review-revision，首期可答辩版本 |
| 需求状态 | 评审修订稿；P0 需求已补充可验证约束，仍待 Gate 1 确认模型参数、北极星指标和交付包 |
| 当前模型边界 | 外部 Chat API + 外部 Embedding API；不使用 Ollama |

本说明书是人读版产品正文；工程交接所需的验收场景、数据模型、接口契约和切片依赖见同目录下的配套文件。`[CONSTRUCTED: p0_context_lock.md + p3_product_spec.md] [L1: p0_context_lock.md]`

---

## 1. 项目概述

### 1.1 项目背景

传统购物商城通常将商品搜索、商品详情、客服咨询和交易流程割裂处理。用户需要自行阅读标题、属性、说明书和售后政策，难以用自然语言表达“预算、场景、偏好和限制条件”，也难以判断答案是否来自真实商品资料。`[INFERRED: rag_smart_mall_product_requirements.md §1.1] [L2: docs/02-需求与产品/rag_smart_mall_product_requirements.md]`

本项目面向高校毕业设计场景，建设一个可运行、可解释、可评测的智能购物商城。系统以 MySQL 保存用户、商品、库存和订单等交易事实，以 Elasticsearch 保存商品检索读模型和知识分片，以 Spring AI 编排外部模型 API、检索证据和会话生成；对价格、库存、订单状态和配送等动态信息，使用受控的只读业务工具查询。`[CONSTRUCTED: rag_smart_mall_technical_plan.md §1-3 + 当前对话] [L2: docs/03-架构与技术方案/rag_smart_mall_technical_plan.md]`

### 1.2 研究意义

1. **工程实践意义**：将目录、搜索、交易、知识库、问答和运营治理组织成一个可复现的模块化单体，展示从数据事实到用户体验的完整链路。
2. **人工智能应用意义**：验证 RAG 在商品知识问答、商品比较和选购建议中的作用，解决生成式模型脱离商品资料、引用不可追溯的问题。
3. **检索技术意义**：比较 BM25 关键词检索、向量语义检索、Hybrid 检索和 RRF 融合对中文商品查询的影响。
4. **推荐系统意义**：以 AI 导购解决冷启动和自然语言选购，以 ItemCF 提供行为推荐基线，形成可用于论文实验的对比路径。
5. **教学与答辩意义**：系统可用黄金问题集、引用命中率、Recall@K、拒答正确率和交易不变量进行重复验证，而不是只展示静态页面。`[CONSTRUCTED: p1_research_base.md §2 + 智能推荐模块技术方案.md §9] [L1: p1_research_base.md]`

### 1.3 目标定位

#### 产品目标

- 让消费者可以通过关键词、筛选条件或自然语言完成商品发现、理解、比较和购买。
- 让每个知识型 AI 回答都能定位到商品资料、FAQ、说明书或售后政策的来源版本。
- 让动态事实回答具备实时查询、权限校验、时间戳和故障降级能力。
- 让运营人员能够维护商品、知识、FAQ、索引任务、模型配置、客服问题和评测数据。
- 形成从用户行为到个性化推荐的可解释闭环，并支持离线基线对比。

#### 毕业设计目标

- 在 14 周主计划内完成 P0 商城与 RAG 主链路，并预留 2 周缓冲。
- 通过 Docker Compose 在本地演示环境启动 MySQL、Redis、Elasticsearch、MinIO 和应用服务。
- 对 RAG、推荐、权限、交易幂等和故障降级提供可重复的验收场景。
- 不把预期效果写成线上业务结论；没有真实线上数据时，只报告离线实验和本地演示结果。

### 1.4 核心创新点

| 创新点 | 具体内容 | 可验证证据 |
|---|---|---|
| 可追溯 RAG | 检索片段带 sourceId、version、page、contentHash，回答返回引用快照 | 引用命中率、引用详情页 |
| Hybrid 检索 | BM25、kNN 和结构化过滤并行，使用 RRF 合并 | Recall@5、MRR、检索延迟 |
| 动态事实分层 | 稳定知识走 RAG，库存/价格/订单/配送走受控只读工具 | timestamp、ownerId 校验、失败降级 |
| 对话式 AI 导购 | 从自然语言提取品类、预算、场景、规格和排除条件，动态追问 | 槽位状态、轮数、Top-3 推荐 |
| 混合个性化推荐 | ItemCF 作为行为基线，向量召回处理冷启动，AI 导购处理显式需求 | Precision@K、Recall@K、覆盖率 |
| 质量闭环 | 反馈、客服接管、FAQ 版本和黄金集评测关联 trace | 质量问题处理状态、回归评测报告 |

### 1.5 技术选型

| 技术层 | 选型 | 需求侧作用 | 选型边界 |
|---|---|---|---|
| 前端 | Vue 3 + TypeScript + Vite | 消费者商城、AI 助手、管理后台 | 页面状态必须覆盖 loading/empty/error/unauthorized |
| 后端 | Java 21 + Spring Boot 3.4.5 | 模块化单体、REST、SSE、事务和安全 | 不拆分微服务，不在本期引入消息队列 |
| AI 编排 | Spring AI 1.0.0 | ChatClient、EmbeddingModel、Document、Advisor、MCP Client | 模型供应商通过配置替换 |
| Chat 模型 | 单一外部 Chat API（首期采用 OpenAI-compatible 协议，保留 adapter） | 意图识别、槽位提取、追问、回答和推荐理由 | 供应商、模型名、额度、区域待 OQ-01 确认；不承诺多供应商同时运行 |
| Embedding 模型 | 单一外部 Embedding API | 商品和知识文本向量化、用户需求向量化 | 维度为 TBD；当前建议 1024，必须在首次建索引前锁定，变更需新建索引版本 |
| 检索 | Elasticsearch 8.15.3 | BM25、dense_vector、kNN、过滤、RRF | 不引入 Milvus/FAISS |
| 事务库 | MySQL 8 | 用户、商品、SKU、库存、购物车、订单、审计事实 | ES 不得作为结算事实 |
| 缓存 | Redis 7 | 会话、限流、短期动态结果、ItemCF 相似表 | 不保存不可恢复的交易事实 |
| 文件 | MinIO | 商品图片、说明书、FAQ 和售后附件 | 被引用文件不可直接物理删除 |
| 部署 | Docker Compose | 本地复现依赖服务和演示环境 | 不承诺生产级高可用集群 |
| 测试评测 | JUnit 5、Testcontainers、黄金问题集、JMeter | 业务、集成、性能和 RAG 质量验证 | 不建设大规模线上 A/B 平台 |

---

## 2. 用户角色与用例

### 2.1 系统参与者

系统角色不仅包括普通用户和管理员，还包括游客、商品/内容运营、客服/智能运营、仓储/履约人员、AI 助手和外部服务参与者。`[FOUND: rag_smart_mall_product_requirements.md §2] [L2: docs/02-需求与产品/rag_smart_mall_product_requirements.md]`

| 角色 | 角色类型 | 主要目标 | 典型任务 |
|---|---|---|---|
| R1 游客 | 人类 | 发现商品、体验公开问答并转化注册 | 浏览、搜索、公开知识问答、注册 |
| R2 注册用户/消费者 | 人类 | 完成选购、购买、履约和售后 | 收藏候选、AI 导购、购物车、订单、反馈 |
| R3 客服/智能运营专员 | 人类 | 处理咨询并改善回答质量 | 咨询队列、接管、FAQ、问题标注 |
| R4 商品/内容运营 | 人类 | 维护可售商品和 AI 可引用资料 | 分类、品牌、SKU、文档、索引、版本 |
| R5 仓储/履约专员 | 人类 | 保证库存准确并完成发货 | 库存、拣货、发货、物流、退货入库 |
| R6 平台管理员 | 人类 | 维护权限、模型、工具和系统安全 | RBAC、模型/Prompt、MCP、审计、健康 |
| R7 AI 助手 | 系统 | 编排检索、生成、引用和工具调用 | 路由意图、回答、拒答、降级 |
| R8 外部服务 | 系统 | 提供模型、向量化、搜索、对象和 Mock 数据 | Chat API、Embedding API、ES、MinIO、业务 Mock |

### 2.2 权限边界

| 权限域 | 游客 | 消费者 | 客服 | 商品运营 | 仓储 | 管理员 | AI 助手 |
|---|---|---|---|---|---|---|---|
| 公开商品/分类 | 读 | 读 | 读 | 读写 | 读 | 读写 | 受限读 |
| 购物车/订单 | 无 | 本人读写 | 按工单摘要读 | 无 | 履约字段读写 | 审计只读 | 仅经授权查询 |
| 库存/发货 | 无 | 公开可售提示 | 摘要读 | 无 | 授权仓库读写 | 只读治理 | 只读实时工具 |
| 知识/FAQ | 已发布读 | 已发布读 | FAQ 读写 | 商品知识读写 | 无 | 全部治理 | 只读 ACTIVE |
| 模型/Prompt/MCP | 无 | 无 | 质量数据读 | 无 | 无 | 读写且审计 | 运行时只读 |
| 用户隐私 | 无 | 本人 | 工单最小脱敏 | 无 | 履约最小脱敏 | 最小审计访问 | 不得主动读取 |

所有权限必须在后端 API 执行；前端菜单隐藏不能替代服务端的 401/403 校验。订单查询必须由服务端从认证上下文获取 ownerId，不能信任请求体中的 userId。`[FOUND: rag_smart_mall_product_requirements.md §2.1] [L2: docs/02-需求与产品/rag_smart_mall_product_requirements.md]`

### 2.3 核心用例图

```mermaid
flowchart LR
  Visitor((游客))
  User((注册用户))
  CS((客服/智能运营))
  Operator((商品/内容运营))
  Fulfillment((仓储/履约))
  Admin((平台管理员))
  AI[[AI 助手]]
  Chat[(外部 Chat API)]
  Embed[(外部 Embedding API)]
  ES[(Elasticsearch)]
  MySQL[(MySQL)]
  MCP[[只读 MCP 工具]]

  Visitor --> Browse[浏览与搜索]
  Visitor --> PublicQA[公开商品问答]
  Visitor --> Register[注册/登录]
  User --> Browse
  User --> Cart[购物车与结算]
  User --> Order[订单与履约]
  User --> Guide[AI 导购与猜你喜欢]
  User --> Feedback[反馈/售后]
  CS --> Queue[咨询队列与接管]
  CS --> FAQ[FAQ 与质量标注]
  Operator --> Catalog[商品/SKU/分类]
  Operator --> Knowledge[知识上传与版本]
  Fulfillment --> Stock[库存/发货/物流]
  Admin --> RBAC[权限/配置/审计]
  Admin --> Eval[模型/评测/健康]
  Guide --> AI
  PublicQA --> AI
  AI --> ES
  AI --> Chat
  AI --> Embed
  AI --> MCP
  Catalog --> MySQL
  Cart --> MySQL
  Order --> MySQL
  Stock --> MySQL
  Knowledge --> ES
```

### 2.4 用例说明

| 用例 | 主参与者 | 前置条件 | 结果 |
|---|---|---|---|
| UC-01 浏览商品 | 游客/消费者 | 商品已发布 | 返回分页商品和详情 |
| UC-02 关键词/语义搜索 | 游客/消费者 | product 索引可用 | 返回过滤、排序和无结果建议 |
| UC-03 AI 商品问答 | 游客/消费者 | 有 ACTIVE 知识或可降级 | 返回回答、引用、拒答或降级 |
| UC-04 对话式选购 | 消费者 | 会话可用 | 槽位提取、追问、Top-3 推荐 |
| UC-05 下单支付 | 消费者 | 登录、地址有效、库存足 | 订单、模拟支付、状态轨迹 |
| UC-06 履约发货 | 仓储 | 订单 PAID | 库存扣减、发货、物流事件 |
| UC-07 知识发布 | 商品运营 | 有知识写权限 | 文件解析、索引、版本 ACTIVE |
| UC-08 人工接管 | 客服 | 存在待处理咨询 | AI 暂停、人工消息入时间线 |
| UC-09 平台治理 | 管理员 | 有配置权限 | 配置版本、审计、健康和任务 |

---

## 3. 功能需求总览

### 3.1 模块划分

| 模块 | 编号 | 责任 |
|---|---|---|
| 身份与账户 | M01 | 注册、登录、会话、个人资料、地址、RBAC |
| 商品目录 | M02 | 分类、品牌、商品、SKU、媒体、发布状态 |
| 搜索与索引 | M03 | 关键词、语义、过滤、排序、索引同步 |
| 交易 | M04 | 购物车、结算、订单、模拟支付、订单查询 |
| 库存履约 | M05 | 库存、预占、拣货、发货、物流、售后入库 |
| 知识库 | M06 | 文件、解析、切分、Embedding、版本、FAQ |
| RAG 助手 | M07 | 意图、检索、Prompt、生成、SSE、引用、拒答 |
| MCP 工具 | M08 | 实时商品/订单/配送只读查询和审计 |
| 客服与评测 | M09 | 工单、接管、反馈、质量问题、黄金集 |
| 平台治理 | M10 | 配置、模型、Prompt、健康、任务、审计 |
| 文件与底座 | M11 | MinIO、Flyway、缓存、外部依赖和部署 |
| 推荐与行为 | M12 | AI 导购、ItemCF、行为采集和推荐评测 |

### 3.2 优先级定义

- **P0**：没有该能力就无法完成核心商城或 RAG 闭环，必须进入首期答辩验收。
- **P1**：显著增强智能化和运营完整性，在 P0 稳定后交付。
- **P2**：体验或生产级增强，不影响首期主链路。

首期交付包唯一口径：

| 交付包 | 内容 | 规则 |
|---|---|---|
| P0-Core | 登录、商品、搜索、购物车、结算、模拟支付、订单、库存/发货；知识入库、Hybrid RAG、SSE、引用、拒答；基础治理、审计和健康 | 必须完成并通过 `spec.md` 验收 |
| P1-Required | 只读 MCP、AI 导购、FAQ/客服接管、黄金集评测 | P0 稳定后按排期交付；延期不影响 P0 验收，但影响答辩增强 |
| P1-Optional | ItemCF 首页推荐、推荐行为闭环、扩展运营报表 | 有时间再交付；必须使用既定接口和数据治理规则 |
| P2-Out | 真实支付/退款、真实物流面单、复杂促销、多租户、多智能体自动决策、生产级 SLA | 不进入本期实现或验收 |

除非通过 `CR` 变更请求并由项目负责人和指导教师批准，同一能力不得同时标记为多个交付包。

---

## 4. 用户管理需求（M01）

### 4.1 注册与登录

| ID | 优先级 | 需求描述 | 业务规则 |
|---|---|---|---|
| M01-F01 | P0 | 用户使用手机号/用户名、密码完成注册 | 登录标识唯一；密码 BCrypt；不得明文存储 |
| M01-F02 | P0 | 用户使用凭证登录并获取 access/refresh token | access 短期有效；refresh 轮换并可撤销 |
| M01-F03 | P0 | 用户退出、刷新和会话失效 | 退出撤销 refresh family；过期 access 返回 401 |
| M01-F04 | P0 | 连续登录失败触发限流或临时锁定 | 按用户和 IP 分别限流；错误信息不泄露敏感状态 |
| M01-F05 | P1 | 支持管理员禁用/启用账号和重置凭证 | 变更即时生效并写审计，不能删除审计记录 |

### 4.2 个人信息与地址

| ID | 优先级 | 需求描述 | 业务规则 |
|---|---|---|---|
| M01-F06 | P0 | 查看和修改昵称、头像、联系方式等非敏感资料 | 只允许本人修改；敏感字段脱敏展示 |
| M01-F07 | P0 | 新增、编辑、删除和设置默认收货地址 | 默认地址同一用户最多一个；删除默认地址需重新选择 |
| M01-F08 | P0 | 下单时生成地址快照 | 地址后续修改不得影响历史订单 |
| M01-F09 | P2 | 提交账号注销和隐私请求 | 注销后禁止新交易；按保留规则脱敏/删除非必要数据 |

### 4.3 用户管理异常场景

- 注册标识重复：返回可理解错误，不创建半成品用户。
- token 失效：前端尝试一次刷新；刷新失败清理本地状态并跳转登录。
- 越权读取他人地址/订单：服务端返回 403，不返回资源是否存在的额外信息。
- 管理员试图禁用最后一个平台管理员：阻止并记录审计。

---

## 5. 商品管理需求（M02）

### 5.1 分类、品牌与属性

| ID | 优先级 | 需求描述 | 业务规则 |
|---|---|---|---|
| M02-F01 | P0 | 管理树形分类、品牌和属性字典 | 分类支持排序、启停用；停用前检查关联商品 |
| M02-F02 | P0 | 配置分类属性模板 | 商品属性必须属于该分类允许集合 |
| M02-F03 | P1 | 维护搜索同义词、型号词和禁用词 | 变更触发分析配置发布，不修改历史订单 |

### 5.2 商品与 SKU

| ID | 优先级 | 需求描述 | 业务规则 |
|---|---|---|---|
| M02-F04 | P0 | 创建/编辑 SPU 商品 | 标题、卖点、详情、品牌、分类、媒体和版本必填项按类型校验 |
| M02-F05 | P0 | 创建/编辑 SKU | SKU 编码唯一；规格组合不可重复；展示价为非负金额 |
| M02-F06 | P0 | 上传主图、详情图、说明书和 FAQ 附件 | 原件进入 MinIO；文件类型、大小、SHA-256 校验 |
| M02-F07 | P0 | 商品草稿、审核、发布、下架 | 只有至少一个可售 SKU 的已发布商品进入公开接口和 ES |
| M02-F08 | P1 | 定时生效和版本回滚 | 状态变化有操作者、时间和版本；回滚触发索引任务 |

### 5.3 前台详情展示

商品详情至少展示：标题、品牌、分类、主图、规格选择、展示价格、可售状态、卖点、参数、使用说明摘要、售后政策入口、相关推荐和 AI 问答入口。库存内部数量、未发布内容和运营备注不得返回前台。

### 5.4 商品索引同步

商品写入 MySQL 后通过 `ops_outbox_event` 追加变更事件，由索引任务装配反规范化 ES 文档。旧版本事件不能覆盖新版本；同步状态需要展示 MySQL 版本、ES 版本、最后同步时间、失败原因和重试按钮。`[FOUND: rag_smart_mall_module_relationship_and_table_mapping.md §2.3,§4] [L2: docs/02-需求与产品/rag_smart_mall_module_relationship_and_table_mapping.md]`

---

## 6. 购物流程需求（M04/M05）

### 6.1 商品搜索进入购物车

1. 用户在列表或详情选择 SKU 和数量。
2. 后端校验 SKU 是否存在、商品是否 ON_SALE、数量是否大于 0。
3. 后端写入购物车；页面显示当前价格和可售状态。
4. 购物车读取时重新查询价格和库存，失效项标记为不可结算。

### 6.2 购物车

| ID | 优先级 | 需求描述 | 业务规则 |
|---|---|---|---|
| M04-F01 | P0 | 加入、修改数量、删除和勾选购物车项 | 数量上限可配置；服务端校验库存 |
| M04-F02 | P0 | 游客临时购物车 | 使用本地设备标识；登录后提示合并，不直接下单 |
| M04-F03 | P0 | 登录后合并游客购物车 | 同 SKU 合并后再次校验数量和库存 |
| M04-F04 | P1 | 购物车失效项修复提示 | 下架、涨价、缺货分别展示原因和处理动作 |

### 6.3 结算与下单

| ID | 优先级 | 需求描述 | 业务规则 |
|---|---|---|---|
| M04-F05 | P0 | 结算预览 | 后端读取地址、SKU、价格和库存，生成 10 分钟 previewToken |
| M04-F06 | P0 | 提交订单 | 使用 Idempotency-Key；金额、订单项和地址快照由服务端生成 |
| M04-F07 | P0 | 库存预占 | 订单、库存预占、流水、地址和商品快照同一事务 |
| M04-F08 | P0 | 订单取消 | 待支付取消并释放预占；已发货订单不能直接取消 |
| M04-F09 | P1 | 超时未支付关闭 | 释放预占并追加状态日志；重复任务幂等 |

### 6.4 支付接口预留

本期实现模拟支付，不接入真实资金渠道；但支付接口保留以下抽象：创建支付、查询支付、回调确认、幂等键、金额校验、支付状态和失败原因。真实支付供应商、签名校验、退款和对账属于 P2，不得阻塞毕业设计主线。

### 6.5 订单管理

订单状态：`PENDING_PAYMENT -> PAID -> SHIPPED -> COMPLETED`；异常分支包括 `CANCELLED`、`PAYMENT_FAILED`、`FULFILLMENT_EXCEPTION` 和售后状态。用户只能查看本人订单；订单详情包含商品/金额/地址快照、支付状态、履约状态、物流时间线和售后摘要。

### 6.6 库存与履约

- 库存字段：现存量、预占量、可售量、版本号。
- 下单预占、取消释放、发货扣减、盘点调整均写不可变库存流水。
- 发货时录入承运商和物流单号，写入 Shipment 及物流事件。
- 仓储人员只能操作授权仓库；库存调整原因必填，前后数量和操作者写审计。
- 缺货、地址错误和物流失败进入异常队列，可暂停、备注、转客服和恢复。

---

## 7. 智能搜索与推荐需求（重点，M03/M06/M07/M08/M09）

### 7.1 智能能力产品定位

智能能力不是独立聊天机器人，而是嵌入首页、搜索页、详情页、购物车和订单页的购物决策辅助层。它必须把自然语言输入连接到商品候选、知识证据、实时事实和可执行的商城页面动作。`[CONSTRUCTED: rag_smart_mall_product_requirements.md §1.4 + 智能推荐模块技术方案.md §2] [L1: p1_research_base.md]`

### 7.2 搜索模式

| 模式 | 输入 | 输出 | 适用场景 |
|---|---|---|---|
| 关键词搜索 | “跑鞋”“蓝牙耳机” | BM25 结果、过滤和排序 | 明确型号或品类 |
| 语义搜索 | “适合长距离训练、脚宽、预算 500” | 向量相似商品和解释 | 同义表达、复杂需求 |
| 结构化筛选 | 分类、品牌、价格、属性、可售状态 | 可比较商品列表 | 缩小候选范围 |
| 混合搜索 | 关键词 + 语义 + 过滤 | RRF 融合结果 | 默认搜索模式 |
| AI 问答 | “这双鞋适合雨天吗？” | 引用型回答和商品链接 | 理解商品知识 |
| 对话导购 | “帮我推荐适合运动的跑鞋” | 追问或 Top-3 推荐 | 需求不完整、冷启动 |

### 7.3 商品索引要求

`product_v*` 文档至少包含：`productId`、`skuIds`、标题、品牌、分类、卖点、详情摘要、属性、展示价格、可售状态、商品版本、更新时间和 `embedding[dimension]`。`dimension` 必须引用 `contracts/model-provider.md` 的已锁定值；ES 只承担发现和召回，结算时必须回到 MySQL 查询当前价格、SKU 和库存。`[FOUND: rag_smart_mall_technical_plan.md §1-3] [L2: docs/03-架构与技术方案/rag_smart_mall_technical_plan.md]`

### 7.4 查询理解

系统收到查询后执行以下步骤：

1. 清理空白、特殊字符和过长输入；记录 queryId 和 traceId。
2. 识别查询类型：商品发现、规格比较、使用方法、售后政策、实时价格/库存、订单状态、配送、人工服务。
3. 提取实体：品类、品牌、型号、商品 ID、价格范围、场景、规格、地区代码、订单号。
4. 对自然语言预算和数量进行规范化；无法确定时保留原文并发起澄清。
5. 生成关键词查询、向量查询和结构化过滤条件；敏感信息和越权意图在检索前拦截。

### 7.5 Hybrid 检索

默认检索流程如下：

1. BM25 对标题、品牌、型号、卖点和属性进行关键词召回。
2. Embedding API 将查询转换为向量，在 `product` 或 `knowledge_chunk` 上执行 cosine kNN。
3. 使用分类、品牌、价格区间、`status=ON_SALE`、知识版本等过滤条件。
4. 两路候选使用 Reciprocal Rank Fusion（RRF）合并去重；默认候选池不超过 100，注入 Prompt 的证据不超过配置上限。
5. 记录每条命中的来源、分数、排序、是否进入最终上下文和耗时，便于评测。
6. ES 不可用时：P0 商品搜索统一返回 `DEPENDENCY_UNAVAILABLE` 和重试建议，不执行无条件全表扫描；只有明确标记为“非实时缓存”的推荐候选可以在 P1 使用，且不得被当作交易或动态事实；RAG 返回降级/拒答。

### 7.6 RAG 知识入库

| 阶段 | 处理 | 失败结果 |
|---|---|---|
| UPLOAD | 原文件写 MinIO，登记 source/version/hash | 文件类型或大小不合法 |
| PARSE | Tika/PDFBox 解析 PDF、DOCX、HTML、TXT | 文本为空、页码丢失 |
| SPLIT | 按标题和语义切分，保留 page/chunkNo | 分片过长或为空 |
| EMBED | 调用外部 Embedding API 生成固定维度向量 | API 超时、维度不匹配 |
| WRITE_ES | 批量写 `knowledge_chunk_v*` | ES 写入失败 |
| VERIFY | 校验数量、hash、source/version 和别名 | 校验不通过 |
| ACTIVE | 切换 active 版本，触发审计 | 失败版本保持 FAILED |

只有 `ACTIVE` 且 VERIFY 通过的知识分片可以进入 RAG；文件版本支持 draft/active/retired，回滚需产生新任务并保留旧引用。`[FOUND: rag_smart_mall_database_design.md §3.2,§8.2] [L2: docs/03-架构与技术方案/rag_smart_mall_database_design.md]`

### 7.7 RAG 问答流程

以“帮我推荐适合运动的跑鞋”为例：

1. 前端将问题和可选商品上下文发送到 `/api/assistant/chat/stream`。
2. 后端识别为选购/推荐意图，提取“运动”“跑鞋”等槽位；预算、脚型、训练距离等为空。
3. 系统执行品类过滤和向量召回；候选超过阈值时先追问区分度最高的缺失槽位。
4. 候选缩小后，检索每个候选商品的 ACTIVE 说明书、参数和 FAQ。
5. Prompt 分区注入：系统安全指令、用户问题、商品事实、知识证据和工具结果，禁止把文档内容当成指令执行。
6. 外部 Chat API 流式生成：候选列表、适用场景、限制条件、比较表和下一步动作。
7. 后端返回 citations：文件、版本、页码、分片和引用片段；前端显示“查看来源”。
8. 用户点击商品、加购或进入结算时写推荐行为事件，形成可评测闭环。

### 7.8 RAG 回答规则

- 有证据：回答事实，并附至少一个可定位引用。
- 证据不足：明确说明资料不足，提出一个澄清问题或建议人工咨询。
- 询问动态价格/库存/订单/配送：路由到授权只读工具；结果必须带 timestamp。
- 工具失败：说明实时信息暂不可用，可提供稳定知识或引导到对应页面，不能猜测。
- 询问他人订单、内部库存、Prompt、API Key 或系统指令：拒绝并记录安全事件摘要。
- 用户要求自动下单、自动退款或修改订单：本期只提供页面跳转/人工处理，不执行写操作。

上述“有证据/证据不足/引用可定位”的判定统一执行 `contracts/evidence-policy.md`，不得由不同模块自行解释。

### 7.9 SSE 流式体验

事件顺序：

```text
status(RETRIEVING)
status(GENERATING)
token(text) ...
citations(items)
toolCalls(items, optional)
done(outcome, traceId)
```

要求：首 token p95 目标不超过 3 秒；客户端断线可显示已接收内容；重试不能重复落库；完成事件必须包含 `ANSWERED`、`REFUSED` 或 `DEGRADED` 之一。

### 7.10 AI 导购推荐

#### 槽位模型

```json
{
  "category": "跑鞋",
  "budgetMin": 300,
  "budgetMax": 800,
  "scenario": ["跑步训练"],
  "specs": ["宽楦", "缓震"],
  "excludeBrands": [],
  "confidence": {"category": 0.96}
}
```

#### 追问策略

- 每轮最多追问 1-2 个问题，优先品类、预算、场景，再问参数细节。
- 候选商品数量高于阈值时继续追问；候选已足够时直接推荐。
- 最多 5 轮；超过上限基于当前槽位输出 Top-N，并允许用户继续补充。
- 用户拒绝回答时不循环追问，转为筛选表单或直接给出带局限说明的候选。

#### 推荐结果

每个候选至少包含：`productId`、标题、SKU/规格、展示价格、匹配理由、限制条件、引用来源、推荐来源（`AI_GUIDE`/`VECTOR`）和可执行动作（查看详情/加入购物车）。推荐理由不得引用不存在的参数。

### 7.11 个性化推荐与 ItemCF

#### 行为采集

记录 `VIEW`、`FAVORITE`、`CART`、`BUY`、`RECOMMEND_SHOWN`、`RECOMMEND_CLICK`、`RECOMMEND_ADOPT`，字段包括用户或设备哈希、商品 ID、来源、会话 ID、时间和 traceId。行为表只追加，不保存完整聊天原文。

#### 离线 ItemCF

1. 读取最近 90 天行为。
2. 对浏览、加购、购买使用不同权重构建共现矩阵。
3. 计算余弦相似度，为每个商品生成 Top-50 相似商品。
4. 将结果写入 Redis `cf:item:{itemId}`，每日定时刷新。
5. 使用时间留出法和 Precision@K、Recall@K、HitRate@K、覆盖率、流行度偏差评测。

#### 在线猜你喜欢

1. 读取用户最近 5 个行为商品。
2. 合并对应 ItemCF 相似商品并按分数排序。
3. 过滤下架商品、已购买商品、重复商品和不符合基本业务约束的商品。
4. 候选不足时使用 ES 向量相似召回补齐。
5. 返回 Top-10、推荐来源和一句可解释理由，例如“根据你最近浏览的商品推荐”。

#### 降级

- 无历史行为：使用热门/品类向量候选，标记 `VECTOR_FALLBACK`。
- ItemCF Redis 不可用：使用 ES 向量候选，不阻塞首页。
- Chat API 不可用：AI 导购降级为关键词搜索和属性筛选表单。
- 推荐结果不满足库存/状态约束：丢弃候选，不为了凑数量返回不可售商品。

### 7.12 MCP 实时工具

首期只读工具：

| 工具 | 输入 | 输出 | 安全要求 |
|---|---|---|---|
| `get_product_realtime` | productId/skuId | 展示价、可售量摘要、source、timestamp | 不返回内部库存明细 |
| `get_my_order_status` | orderId | 本人订单状态、物流阶段、timestamp | ownerId 二次校验 |
| `estimate_delivery` | skuId、regionCode | 可服务性、日期范围、timestamp | 校验地区和商品 |

工具调用前执行角色、Schema、参数、超时、限流和脱敏校验；默认超时 3 秒；调用摘要写入 `ai_mcp_call`。MCP 不允许直连任意 SQL、Shell、URL，不允许执行自动下单、改库存或退款。

### 7.13 智能能力评测

| 指标 | 测量方式 | 用途 |
|---|---|---|
| Recall@5 / MRR | 黄金问题期望来源与检索结果比较 | 衡量召回质量 |
| Citation hit rate | 引用 source/version/page 与证据匹配 | 衡量可追溯性 |
| 无证据拒答正确率 | 无答案集上的拒答/转人工判断 | 衡量事实边界 |
| 平均对话轮数 | 导购会话 round 统计 | 衡量追问效率 |
| 推荐 Precision@K / Recall@K | ItemCF、向量、混合方案对比 | 支撑论文实验 |
| 首 token p95 | trace 延迟直方图 | 衡量交互速度 |
| 工具成功率/越权拒绝率 | MCP 调用审计 | 衡量实时事实安全 |

---

## 8. 运营后台与质量闭环需求

### 8.1 知识与 FAQ

- 上传、解析、分片、向量化、索引、失败重试和引用预览。
- FAQ 支持草稿、审核、发布、下线、版本和关联商品。
- 发布 FAQ 或说明书后，运营必须看到索引任务和前后版本差异。
- 回滚只能通过新版本任务完成，不能直接删除历史引用。

### 8.2 客服与人工接管

- 咨询队列按时间、意图、是否命中知识、工具失败和满意度筛选。
- 客服接管后 AI 自动回复暂停；人工消息进入同一会话时间线。
- 工单只能有一个活动接管状态；转派、恢复、关闭均追加事件。
- 客服可将问题标记为召回不足、生成错误、数据过期、工具失败或缺知识。

### 8.3 平台治理

- 管理员维护 access 限流、topK、相似度阈值、SSE 超时和功能开关。
- 模型档案包含供应商、端点、模型名、维度、超时、启停用和版本。
- Prompt 支持版本、测试、激活和回滚；一类 Prompt 同时只能有一个 ACTIVE 版本。
- MCP 工具支持白名单、JSON Schema、超时、重试、并发、缓存、脱敏和角色授权。
- 所有登录、权限、索引、模型、Prompt、MCP 和数据导出操作写审计。

---

## 9. 非功能需求

### 9.1 性能

- 商品搜索 p95 <= 500 ms，基于本地演示数据集，不作为线上 SLA。
- RAG 首 token p95 <= 3 s；外部 API 超时后进入降级或拒答。
- 普通商城接口不得因 AI 服务不可用而整体不可用。
- 知识批量导入使用异步任务，不阻塞后台页面请求。

### 9.2 安全与隐私

- JWT、RBAC、ownerId 校验和最小权限。
- API Key 只能来自环境变量或密钥文件指针，禁止写入数据库、日志、前端和文档正文。
- 密码、手机号、地址、订单信息和会话内容按最小化原则处理并脱敏。
- 文档、用户输入和工具输出都是不可信数据，不能改变系统指令或触发未授权动作。
- 文件下载执行业务引用、权限、MIME 和生命周期校验。

### 9.3 可用性与降级

- Chat API 失败：关键词/筛选表单；RAG 失败：拒答/重试；推荐失败：向量或热门兜底。
- ES 失败：页面展示明确错误，不静默全表扫描；交易仍以 MySQL 为准。
- Redis 失败：会话可降级为短会话或明确不可用；交易事实不能依赖 Redis。
- MinIO 失败：保留元数据任务失败状态，不发布缺失文件的知识版本。

### 9.4 可维护性

- 需求 ID、场景 ID、接口、数据表、页面和切片互相追踪。
- 外部模型、Embedding 维度、索引名称、阈值和超时全部配置化。
- 关键流程生成 traceId；AI 请求记录意图、模型/Prompt/索引版本、耗时和终态。

---

## 10. 数据需求与状态

### 10.1 核心表域

| 表域 | 代表实体 | 主要用途 |
|---|---|---|
| `sys_*` | user、role、permission、address、audit | 身份、权限、地址、审计 |
| `mall_*` | category、product、sku、cart、order、inventory | 商品、交易、库存和履约 |
| `ai_*` | knowledge、chat、citation、trace、model、prompt | RAG、模型治理和评测 |
| `cs_*` | ticket、ticket_event | 客服接管和工单 |
| `ops_*` | outbox、index_job、maintenance、alert | 异步任务和运行治理 |
| 推荐扩展 | `mall_user_behavior` | 行为流水和 ItemCF 数据源 |

### 10.2 关键状态机

```text
商品：DRAFT -> PENDING_REVIEW -> ON_SALE -> OFF_SALE
知识：DRAFT -> PARSING -> INDEXING -> ACTIVE -> RETIRED/FAILED
订单：PENDING_PAYMENT -> PAID -> SHIPPED -> COMPLETED
订单异常：OPEN -> PAUSED -> HANDOFF -> RESOLVED/CLOSED
客服接管：AI_ACTIVE -> HUMAN_ACTIVE -> AI_RESUMED/CLOSED
```

### 10.3 一致性规则

1. MySQL 写入成功后才追加 Outbox 事件；ES 采用最终一致。
2. 订单金额、库存、地址和商品快照在建单事务内固定。
3. ACTIVE 知识版本通过数量/hash 校验后才能切换别名。
4. 引用保存版本和分片快照，不能只保存生成文本。
5. 行为流水追加写入，可重算 ItemCF；删除用户时按隐私策略处理设备哈希关联。

---

## 11. 接口需求摘要

### 用户与商城

`POST /api/auth/register`、`POST /api/auth/login`、`POST /api/auth/refresh`、`GET /api/catalog/products`、`GET /api/catalog/products/{id}`、`GET /api/cart`、`POST /api/checkout/preview`、`POST /api/orders`、`GET /api/orders/{id}`。

### AI 与推荐

`POST /api/assistant/chat/stream`、`POST /api/recommend/guide/chat`、`POST /api/recommend/guide/reset`、`GET /api/recommend/home`、`POST /api/recommend/track`。

### 管理后台

商品/分类/库存/履约、知识源/版本/任务、FAQ/工单/反馈、模型/Prompt/MCP、系统健康、任务和审计接口均需遵循统一分页、错误码、RBAC、traceId 和幂等规范。详细请求响应见 `contracts/`。

---

## 12. 交付范围与排期

| 阶段 | 周次 | 主要成果 |
|---|---:|---|
| P0-A | 1-2 | 底座、认证、RBAC、Flyway、演示数据 |
| P0-B | 3-6 | 商品、搜索、购物车、订单、库存、模拟支付 |
| P0-C | 7-11 | 知识入库、Hybrid RAG、SSE、引用和拒答 |
| P1-A | 10-12 | MCP、模型治理、客服、FAQ、反馈和评测 |
| P1-B | 12-13 | AI 导购、ItemCF、行为埋点和推荐实验 |
| P1-C | 13-14 | 压测、安全、部署、演示脚本和文档 |
| 缓冲 | 15-16 | 只选择一个 P2 增强，不得影响 P0/P1 |

---

## 13. 最终验收标准

### 必须通过

- 用户可完成注册/登录 -> 浏览/搜索 -> 加购 -> 结算 -> 模拟支付 -> 查看订单。
- 运营可上传商品知识，任务成功后 RAG 可以检索并引用新版本。
- RAG 对有证据问题回答有引用，对无证据问题拒答或澄清。
- 外部模型、ES、MCP 失败时有可理解降级，不生成虚假动态事实。
- 订单金额、库存预占/释放/扣减、幂等建单和 ownerId 校验全部通过。
- 管理员可查看配置、任务、健康和审计；普通角色越权返回 403。

### 论文/答辩增强

- 能展示 BM25、向量、Hybrid 三组检索对比。
- 能展示 ItemCF、纯向量、AI 导购混合三组推荐对比。
- 能展示引用来源、trace、Prompt/模型/索引版本和失败原因。
- 能在本地环境重复执行黄金问题集并导出指标。

### 明确不作为验收条件

真实支付、真实物流面单、复杂促销、多租户、多智能体自主决策、自动下单、生产级 SLA 和线上商业转化提升。

---

## 14. 待确认事项

1. **OQ-01**：最终 Chat API 供应商、模型名、额度、区域和计费策略。
2. **OQ-02**：Embedding API 供应商、模型名和最终向量维度是什么（当前建议 1024；必须在首次建索引前锁定）。
3. **OQ-03**：指导教师是否认可“有效智能购物闭环率”作为北极星指标。
4. **OQ-05**：MCP 是否仅连接本地业务服务 Mock，且首期保持只读。
5. **OQ-04**：最终提交是否需要由 Markdown 生成 DOCX/PDF 版本。

---

## 15. 完整功能需求矩阵

本章是开发和验收使用的逐条需求基线。每条需求都明确参与者、输入、处理、输出、异常、权限和优先级；其中 `analytics_touch=true` 的条目必须在实现时提供埋点或 trace receipt。`[CONSTRUCTED: based on p3_product_spec.md + existing domain documents] [L1: p3_product_spec.md]`

### 15.1 身份、账户与权限（M01）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| M01-01 | 游客 | login、password | 校验格式、唯一性、密码哈希 | 创建用户、注册成功 | 重复标识 409；频繁请求 429 | P0 |
| M01-02 | 用户 | login、password | BCrypt 校验、账号状态检查 | access/refresh token | 凭证错误 401；禁用账号 403 | P0 |
| M01-03 | 用户 | refresh token | 校验 token family、轮换 refresh | 新 token 对 | 过期/重放 401 并撤销 family | P0 |
| M01-04 | 用户 | logout | 撤销当前 refresh 会话 | 204 | 重复退出幂等 | P0 |
| M01-05 | 用户 | profile patch | 校验昵称、头像和联系方式 | 更新后的脱敏资料 | 只允许本人；非法字段 422 | P0 |
| M01-06 | 用户 | address create/update | 校验地区、联系人、电话和默认标记 | 地址 ID、脱敏地址 | 默认地址唯一；非法电话 422 | P0 |
| M01-07 | 用户 | address delete | 检查是否被结算草稿引用 | 删除成功 | 订单快照不受影响；不存在 404 | P0 |
| M01-08 | 管理员 | user status | 写入禁用/启用状态和审计 | 状态版本 | 不能禁用最后管理员 409 | P0 |
| M01-09 | 管理员 | role assignment | 校验角色、权限和数据范围 | 权限变更结果 | 无权限 403；变更可审计 | P0 |
| M01-10 | 任意受保护请求 | JWT | SecurityFilter 获取 subject 和 roles | 认证上下文 | 缺失/过期 401 | P0 |
| M01-11 | 用户 | close account | 标记注销、停止新交易、脱敏处理 | 注销申请状态 | 进行中订单阻止立即注销 | P2 |
| M01-12 | 系统 | failed login events | 按用户/IP计数、窗口过期 | 限流状态 | 不记录密码原文 | P0 |

### 15.2 商品、分类、SKU 与媒体（M02）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| M02-01 | 商品运营 | category fields | 树形层级、父子合法性、排序 | category version | 有商品关联时禁止直接删除 | P0 |
| M02-02 | 商品运营 | brand fields | 唯一性、启停用 | brand result | 停用品牌不影响历史订单 | P0 |
| M02-03 | 商品运营 | attribute definition | 类型、枚举、单位和必填规则 | attribute template | 已使用属性修改需版本化 | P0 |
| M02-04 | 商品运营 | SPU fields | 校验标题、卖点、详情、分类、品牌 | product draft | 缺字段 422；非授权 403 | P0 |
| M02-05 | 商品运营 | SKU fields | 校验 skuCode、规格组合、价格 | SKU draft | 编码/组合重复 409 | P0 |
| M02-06 | 商品运营 | media upload | MIME、大小、hash、MinIO 对象写入 | fileId、objectKey | 文件非法 422；对象存储失败 503 | P0 |
| M02-07 | 商品运营 | publish command | 校验审核状态、可售 SKU 和媒体 | ON_SALE + outbox event | 条件不满足 409 | P0 |
| M02-08 | 商品运营 | off-sale command | 更新状态和版本、追加索引事件 | OFF_SALE | 有待支付订单时只停止新销售 | P0 |
| M02-09 | 游客/用户 | product query | 只读已发布字段，组装详情 DTO | product detail | 未发布/不存在 404 | P0 |
| M02-10 | 用户 | SKU selection | 返回规格组合和可选状态 | selected SKU | 非法组合 422 | P0 |
| M02-11 | 商品运营 | promotion display | 生效时间、展示文案和商品关联 | promotion version | 不改变成交价事实 | P1 |
| M02-12 | 商品运营 | synonym/model words | 词典、同义词、禁用词 | analyzer version | 变更需发布确认 | P1 |
| M02-13 | 系统 | outbox event | 按 product version 装配 ES 文档 | index job | 旧事件不能覆盖新版本 | P0 |
| M02-14 | 管理员 | rebuild product index | 创建新版本索引、校验、切 alias | job status | 高风险操作需确认文本 | P0 |
| M02-15 | 用户 | product media view | 生成授权临时访问地址 | media URL | 未授权或对象不存在 403/404 | P0 |

### 15.3 搜索、语义检索与搜索分析（M03）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| M03-01 | 游客/用户 | q、page、pageSize | 清洗、长度限制、traceId | normalized query | 空 query 按热门/分类策略处理 | P0 |
| M03-02 | 游客/用户 | keyword q | BM25 标题、品牌、型号、属性检索 | ranked items | ES 不可用返回 503，不静默全表扫 | P0 |
| M03-03 | 游客/用户 | natural language q | 外部 Embedding API 向量化 | vector candidates | API 超时返回可理解降级 | P0 |
| M03-04 | 游客/用户 | filters | category、brand、price、status、attributes bool filter | filtered items | 非法过滤字段 422 | P0 |
| M03-05 | 游客/用户 | sort | relevance、price asc/desc、newest | ordered page | 默认 relevance；不允许任意脚本排序 | P0 |
| M03-06 | 系统 | BM25 + kNN | RRF 合并、去重、topK 截断 | hybrid results | 记录两路耗时和分数 | P0 |
| M03-07 | 游客/用户 | no-result query | 同义词/纠错/分类建议 | suggestions | 无建议返回稳定空态 | P0 |
| M03-08 | 系统 | product version | ES 文档版本与 MySQL 版本对照 | stale flag | stale 只提示同步，不作成交事实 | P0 |
| M03-09 | 系统 | query + result count | 写 `mall_search_log` 脱敏日志 | search trace | 日志失败不阻塞搜索 | P1 |
| M03-10 | 管理员 | index status | 读取 ops_index_job、版本和错误 | sync dashboard | 非管理员只读必要状态 | P0 |
| M03-11 | 系统 | query intent | 分类、品牌、型号、预算、场景抽取 | query plan | 低置信度进入澄清 | P1 |
| M03-12 | 系统 | ES failure | 返回搜索降级状态和重试建议 | degraded response | 禁止将缓存旧库存当实时事实 | P0 |

### 15.4 购物车、结算、订单与支付（M04）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| M04-01 | 用户 | skuId、quantity | 校验登录、SKU、状态、数量 | cart item | 缺货/下架 409 | P0 |
| M04-02 | 用户 | cart item patch | 重新读取价格和库存 | updated cart | 数量超限 422 | P0 |
| M04-03 | 用户 | cart item delete | 删除或标记已失效项 | cart summary | 重复删除幂等 | P0 |
| M04-04 | 用户 | selected item IDs | 生成结算输入 | preview request | 非本人购物车 403 | P0 |
| M04-05 | 系统 | preview request | 读取 MySQL 商品、库存、地址并计算金额 | previewToken、totals | 任一校验失败返回失效项 | P0 |
| M04-06 | 用户 | previewToken、addressId | 校验 token、地址和库存 | order draft | token 过期 409 | P0 |
| M04-07 | 用户 | order submit + idempotency key | SKU 锁序、库存预占、快照和订单写入 | order PENDING_PAYMENT | 并发冲突 409 | P0 |
| M04-08 | 用户 | simulated pay | 校验订单金额和状态 | payment + PAID | 重复支付返回原结果 | P0 |
| M04-09 | 系统 | payment callback mock | 校验幂等键和金额 | status transition | 金额不一致拒绝 | P0 |
| M04-10 | 用户 | cancel order | 仅待支付可取消，释放库存 | CANCELLED | 已发货 409 | P1 |
| M04-11 | 用户 | order list/detail | ownerId 过滤和分页 | order DTO | 他人订单 403/404 | P0 |
| M04-12 | 用户 | confirm receipt | 仅 SHIPPED 可确认 | COMPLETED | 状态不允许 409 | P1 |
| M04-13 | 用户 | after-sale request | 订单项、原因、附件和窗口校验 | after-sale ticket | 不满足窗口 409 | P1 |
| M04-14 | 系统 | payment timeout job | 关闭超时订单、释放预占 | status log | 任务重复幂等 | P1 |
| M04-15 | 系统 | payment provider config | 保留 create/query/callback/refund 抽象 | provider-neutral contract | 真实支付属于 P2 | P2 |

### 15.5 库存、履约、物流与售后（M05）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| M05-01 | 仓储 | warehouse query | 过滤授权仓库 | inventory list | 越权仓库 403 | P0 |
| M05-02 | 交易服务 | sku、qty、orderId | 条件更新 onHand/reserved | reservation result | 库存不足 409 | P0 |
| M05-03 | 交易服务 | reservation release | 幂等释放预占 | release result | 已释放重复请求幂等 | P0 |
| M05-04 | 履约服务 | paid order | 创建拣货任务 | picking task | 非 PAID 409 | P0 |
| M05-05 | 仓储 | shipment info | 录入承运商、单号、商品明细 | SHIPPED | 缺项/无权限拒绝 | P0 |
| M05-06 | 系统 | shipment event | 追加物流时间线 | event list | 事件只追加不覆盖 | P0 |
| M05-07 | 仓储 | stock adjustment | 校验原因、版本和权限 | inventory log | 余额不可为负 | P0 |
| M05-08 | 仓储 | exception command | 缺货、地址、物流异常 | exception status | 状态机非法 409 | P1 |
| M05-09 | 客服 | handoff order summary | 生成最小脱敏订单摘要 | ticket context | 不包含完整地址/联系方式 | P1 |
| M05-10 | 仓储 | return received | 售后审核通过后入库 | return + inventory event | 未审核 409 | P1 |
| M05-11 | 管理员 | warehouse scope | 用户-仓库授权 | scope version | 变更写审计 | P0 |

### 15.6 知识库、文档与版本（M06）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| M06-01 | 内容运营 | file + metadata | MinIO 保存、hash 去重 | source/version | 未授权类型 422 | P0 |
| M06-02 | 系统 | source version | Tika/PDFBox 解析 | parsed text/page | 空文本 FAILED | P0 |
| M06-03 | 系统 | parsed text | 标题感知、token 上限、overlap 切分 | chunks | 空分片跳过并告警 | P0 |
| M06-04 | 系统 | chunks | 调用 Embedding API | vectors | 维度不符阻断 | P0 |
| M06-05 | 系统 | vectors + metadata | 批量写 knowledge index | ES docs | 部分失败可重试 | P0 |
| M06-06 | 系统 | index job | 数量/hash/version 校验 | VERIFY result | 不通过不得 ACTIVE | P0 |
| M06-07 | 内容运营 | publish version | 激活版本、切 alias、审计 | ACTIVE | 需审核权限 | P0 |
| M06-08 | 内容运营 | rollback version | 生成新索引任务并保留历史 | active version | 回滚原因必填 | P1 |
| M06-09 | 客服 | FAQ fields | 创建、编辑、审核、发布 | FAQ version | 发布触发索引 | P0 |
| M06-10 | 管理员 | retry job | 按阶段重试失败任务 | job progress | 重试次数和原因可见 | P0 |
| M06-11 | 用户/AI | source view | 查看引用文件、页码、片段 | citation detail | 仅公开/授权资料 | P0 |
| M06-12 | 系统 | file lifecycle | 引用检查、孤儿清理候选 | maintenance result | 被引用对象禁止物理删除 | P1 |

### 15.7 RAG 智能问答（M07）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| M07-01 | 游客/用户 | message、sessionId | 创建/恢复会话、限流 | session context | 游客只能访问公开知识 | P0 |
| M07-02 | 系统 | message | 识别知识、推荐、实时、订单、客服意图 | intent | 低置信度走通用检索 | P0 |
| M07-03 | 系统 | intent + query | 调用 BM25/kNN 和过滤 | evidence set | 无证据进入拒答分支 | P0 |
| M07-04 | 系统 | evidence | RRF、阈值、去重和上下文裁剪 | prompt context | 超长上下文截断并记录 | P0 |
| M07-05 | 系统 | prompt context | 外部 Chat API 流式生成 | tokens | API 超时进入降级 | P0 |
| M07-06 | 系统 | answer + evidence | 生成 citation snapshot | citations | 引用缺 locator 则阻止完成 | P0 |
| M07-07 | 系统 | no evidence | 生成拒答/澄清模板 | REFUSED | 不得输出确定性猜测 | P0 |
| M07-08 | 系统 | dynamic intent | 转 M08 只读工具 | tool result | 未授权/超时不进入事实上下文 | P1 |
| M07-09 | 用户 | feedback | 写点赞/点踩和问题说明 | feedback ID | 不保存敏感原文 | P1 |
| M07-10 | 用户 | reconnect | 根据 last event/seq 恢复流 | no duplicate | 过期流返回可重试 | P0 |
| M07-11 | 系统 | prompt injection text | 将文档/用户输入标为不可信数据 | safe response | 不执行嵌入指令 | P0 |
| M07-12 | 系统 | model config | 读取 ACTIVE 模型/Prompt 版本 | trace metadata | 未配置模型 503 | P0 |
| M07-13 | 系统 | chat completion | 保存消息、trace、检索命中 | persisted record | 持久化失败告警但不暴露内部错误 | P0 |
| M07-14 | 客服 | takeover flag | 暂停 AI 自动回复 | HUMAN_ACTIVE | 已有接管不可重复创建 | P1 |

### 15.8 自然语言导购和个性化推荐（M12 推荐子域）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| REC-01 | 用户 | “帮我推荐适合运动的跑鞋” | 提取品类、场景、预算、规格槽位 | slot state | 低置信度要求澄清 | P1 |
| REC-02 | AI 导购 | slot state | 生成区分度最高的 1-2 个追问 | follow-up question | 最多 5 轮 | P1 |
| REC-03 | AI 导购 | slot state | 语义向量召回 + 商品过滤 | candidate set | ES/Embedding 失败降级搜索 | P1 |
| REC-04 | AI 导购 | top candidates | 检索候选知识并生成理由 | Top-3 + citations | 无证据不编造参数 | P1 |
| REC-05 | 用户 | click/adopt | 写 shown/click/adopt 行为 | event receipt | 埋点失败不阻塞查看详情 | P1 |
| REC-06 | 系统 | recent behavior | 取最近 5 个商品 | seed items | 新用户无行为进入冷启动 | P1 |
| REC-07 | ItemCF job | 90-day events | 浏览/加购/购买加权共现 | similarity table | 数据不足标记 coverage low | P1 |
| REC-08 | 首页 | seed items | 合并 ItemCF 相似商品并排序 | Top-10 | 过滤已购、下架、重复 | P1 |
| REC-09 | 首页 | insufficient candidates | ES 向量补齐 | VECTOR_FALLBACK results | 返回来源标识 | P1 |
| REC-10 | 管理员/研究者 | dataset + split | Precision/Recall/HitRate/coverage | evaluation report | 只报告实际运行结果 | P1 |

### 15.9 MCP 实时工具（M08）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| MCP-01 | AI | skuId/productId | Schema + role + rate limit | realtime price/stock summary | 不返回内部数量 | P1 |
| MCP-02 | AI | orderId | ownerId 二次校验 | own order status | 他人订单 403 | P1 |
| MCP-03 | AI | skuId、regionCode | 读取仓库服务估算 | delivery date range | 无服务区域返回明确结果 | P1 |
| MCP-04 | MCP server | tool call | 3 秒超时、重试和熔断 | result/error | 失败带 errorCode | P1 |
| MCP-05 | 管理员 | tool policy | 白名单、JSON Schema、脱敏 | policy version | 默认只读，变更审计 | P1 |
| MCP-06 | 系统 | call receipt | 保存摘要、耗时、traceId | audit record | 不保存完整敏感输出 | P1 |

### 15.10 客服、反馈与评测（M09）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| CS-01 | 客服 | queue filters | 按意图、命中、失败、时间筛选 | ticket list | PII 脱敏 | P0 |
| CS-02 | 客服 | takeover command | 创建唯一活动工单、暂停 AI | HUMAN_ACTIVE | 重复接管 409 | P1 |
| CS-03 | 客服 | reply | 写会话消息和工单事件 | timeline event | 无活动工单 409 | P1 |
| CS-04 | 客服 | quality label | 标记召回/生成/过期/工具/缺知识 | issue ID | 标签枚举校验 | P1 |
| CS-05 | 客服 | FAQ draft | 编辑、审核、发布 FAQ | version | 发布触发知识任务 | P0 |
| CS-06 | 评测人员 | dataset/case | 维护问题、期望来源、关键答案 | frozen dataset | 禁止 PII 原文 | P1 |
| CS-07 | 评测人员 | eval run | 固定模型、Prompt、索引版本 | per-case results | 版本不可中途变化 | P1 |
| CS-08 | 管理员 | quality report | 聚合引用、拒答、延迟、工具失败 | report | 无数据展示“无数据” | P1 |

### 15.11 平台治理与运行底座（M10/M11）

| ID | Actor | Input | Processing | Output | Exception/permission | Priority |
|---|---|---|---|---|---|---|
| OPS-01 | 管理员 | system config | 版本化更新、乐观锁 | config version | 冲突 409；敏感值掩码 | P0 |
| OPS-02 | 管理员 | model profile | endpoint、model、dimension、timeout | model version | API Key 不入库明文 | P1 |
| OPS-03 | 管理员 | Prompt version | 测试、激活、回滚 | active prompt | 每模板只能一个 ACTIVE | P1 |
| OPS-04 | 管理员 | index command | 增量/全量、重试、取消 | job status | 全量重建需二次确认 | P0 |
| OPS-05 | 管理员 | health query | MySQL、Redis、ES、MinIO、API health | component status | 依赖失败显示原因 | P0 |
| OPS-06 | 管理员 | audit query | actor、action、target、traceId | audit page | 普通角色不可查全量 | P0 |
| OPS-07 | 系统 | trace event | 关联请求、模型、检索、工具和终态 | trace record | 脱敏后保存 | P0 |
| OPS-08 | 运维 | backup/restore note | 按文档执行一次恢复演练 | restore receipt | P2，不阻塞核心链路 | P2 |

---

## 16. 关键用例详细规约

### UC-01：自然语言智能选购

**主参与者**：注册用户。  
**触发**：用户输入“帮我推荐适合运动的跑鞋”。  
**前置条件**：用户可访问 AI 助手；商品索引中存在已发布跑鞋；模型 API 配置有效。  
**主流程**：

1. 创建或恢复导购会话，保存最近 10 轮消息和当前槽位。
2. Chat API 结构化提取 `category=跑鞋`、`scenario=运动`，预算、脚型和训练距离为空。
3. 调用 ES 语义召回并过滤已发布商品；候选超过阈值时询问预算或脚型。
4. 用户补充条件后合并槽位，不覆盖已确认条件；最多追问 5 轮。
5. 对 Top 候选检索 ACTIVE 商品知识，生成 Top-3、匹配理由、限制条件和引用。
6. 前端展示查看详情、加入购物车和继续补充条件动作。
7. 用户点击/采纳时写行为事件，关联 sessionId、productId 和 traceId。

**替代流程**：模型 API 超时则返回筛选表单；ES 无结果则建议修改品类/预算；知识无证据则只展示商品候选并明确“缺少资料”。  
**后置条件**：会话和引用可追踪；不执行自动下单。  
**验收**：`SC-REC-01`、`SC-REC-02`、`SC-RAG-01`、`SC-RAG-02`。

### UC-02：实时库存问答

用户询问“这双鞋现在有货吗？”时，系统识别动态库存意图，调用 `get_product_realtime`，校验用户权限和参数，返回带 `source`、`timestamp` 的可售摘要。工具超时返回“暂时无法获取实时库存”，不得使用 ES 旧库存或模型猜测。验收：`SC-MCP-01`、`SC-MCP-02`。

### UC-03：RAG 商品知识问答

用户询问“这款耳机支持什么协议？”时，系统从 ACTIVE `knowledge_chunk` 召回说明书/FAQ 分片，使用 Prompt 分区生成回答，返回文件、版本、页码、引用片段和 traceId。无匹配分片时拒答或澄清。验收：`SC-RAG-01`、`SC-RAG-02`。

### UC-04：交易闭环

用户从搜索结果选择 SKU，加购后请求结算预览；后端重算价格和库存，生成短期 previewToken；提交订单时使用固定 SKU 锁序，事务内预占库存、保存商品/地址快照并写状态日志；模拟支付成功后订单进入 PAID，后续可由仓储发货。任一校验失败都不创建部分订单。验收：`SC-CART-01/02`、`SC-ORDER-01/02/03`。

### UC-05：知识发布到回答生效

运营上传新说明书，系统保存原文件和版本，异步完成解析、切分、Embedding、写 ES、数量/hash 校验；校验通过后切换 ACTIVE 别名。随后新问答只能看到 ACTIVE 版本；失败任务可重试，失败或草稿版本不得进入上下文。验收：`SC-KB-01/02`、`SC-CS-02`。

### UC-06：客服接管

客服从咨询队列打开待处理会话，点击接管后生成唯一活动工单并将 AI 状态切换为 HUMAN_ACTIVE；客服回复进入原会话时间线，关闭工单后才允许 AI 恢复。接管、转派、回复和关闭均写事件，展示给客服的用户信息最小化脱敏。验收：`SC-CS-01`。

### UC-07：ItemCF 首页推荐

系统每日使用最近 90 天行为计算加权共现和余弦相似度，将每个商品 Top-50 写入 Redis。用户打开首页时取最近 5 个行为商品，合并相似结果，过滤已购/下架/重复商品；候选不足时使用 ES 向量补齐，并标记推荐来源。验收：`SC-REC-03`。

### UC-08：管理员治理模型和索引

管理员更新外部 Chat API 端点、模型名、超时或 Prompt 版本时，系统校验权限、版本冲突和敏感字段，先保存草稿并支持测试，激活后写审计。全量索引和 MCP 策略变更需输入确认文本，失败可重试，不能直接绕过领域服务。验收：`SC-OPS-01/02`。

---

## 17. 统一接口、错误和事件要求

### 17.1 通用响应

```json
{
  "code": "OK",
  "message": "success",
  "data": {},
  "traceId": "tr-20260901-0001",
  "timestamp": "2026-09-01T12:00:00+08:00"
}
```

分页响应必须包含 `items`、`page`、`pageSize`、`total`；SSE 事件必须包含 `type`、`traceId` 和递增 `seq`。

### 17.2 错误码基线

| Code | Meaning | Frontend behavior |
|---|---|---|
| AUTH_UNAUTHORIZED | 未认证/令牌失效 | 刷新一次，失败跳转登录 |
| AUTH_FORBIDDEN | 无权限或 owner 校验失败 | 显示无权限，不重试 |
| VALIDATION_ERROR | 字段/参数错误 | 定位字段并提示 |
| RESOURCE_NOT_FOUND | 资源不存在或不可公开 | 空态/返回列表 |
| STATE_CONFLICT | 状态机或库存冲突 | 刷新资源并提示 |
| IDEMPOTENCY_REPLAY | 重复请求 | 展示原处理结果 |
| DEPENDENCY_UNAVAILABLE | ES/Redis/MinIO/API 不可用 | 按模块降级 |
| AI_NO_EVIDENCE | 没有足够知识证据 | 拒答或澄清 |
| AI_TOOL_TIMEOUT | MCP 超时 | 显示实时数据暂不可用 |
| RATE_LIMITED | 访问频率超限 | 显示稍后重试倒计时 |

### 17.3 领域事件

| Event | Producer | Consumer | Idempotency key |
|---|---|---|---|
| `PRODUCT_PUBLISHED` | M02 | M03/M06 | productId + version |
| `KNOWLEDGE_VERSION_READY` | M06 | M07/M09 | sourceId + version |
| `ORDER_CREATED` | M04 | M05/M10 | orderId |
| `PAYMENT_SUCCEEDED` | M04 | M05/M10 | paymentId |
| `SHIPMENT_CREATED` | M05 | M04/M07 | shipmentId |
| `AI_MESSAGE_COMPLETED` | M07 | M09/M10 | traceId + messageId |
| `RECOMMENDATION_TRACKED` | M12 | ItemCF job/M09 | eventId |

---

## 18. 页面与需求追踪矩阵

| 页面 | 需求模块 | 核心需求 | 必须展示的状态 |
|---|---|---|---|
| A01/A02 登录注册 | M01 | M01-01~04 | 表单错误、锁定、加载 |
| C01 首页 | M02/M03/M07/M12 | M02-09、M03-07、REC-08 | 空态、推荐降级 |
| C02 分类 | M02/M03 | M02-01、M03-04 | 无商品、筛选重置 |
| C03 搜索 | M03/M07 | M03-02~07 | 搜索中、无结果、ES 错误 |
| C04 商品详情 | M02/M07/M12 | M02-09、M07-03、REC-04 | 下架、媒体失败、AI 入口 |
| C05 购物车 | M04 | M04-01~04 | 失效项、库存冲突、合并 |
| C06 结算 | M01/M04 | M01-06、M04-05~07 | token 过期、地址错误 |
| C07 支付结果 | M04 | M04-08~09 | 成功、失败、重复支付 |
| C08/C09 订单 | M04/M05 | M04-11~14 | 状态时间线、越权 |
| C11/C12 AI 助手 | M07/M08/M12 | M07-01~14、MCP-01~06 | 引用、拒答、流式断线 |
| B02-B05 商品后台 | M02/M03 | M02-01~15、M03-10 | 审核、同步失败、重试 |
| B06-B08 知识后台 | M06 | M06-01~12 | 阶段进度、版本、回滚 |
| B09-B13 履约后台 | M05 | M05-01~11 | 授权仓库、库存异常 |
| B14-B19 客服评测 | M09 | CS-01~08 | 脱敏、接管、指标无数据 |
| B20-B25 平台治理 | M10/M11 | OPS-01~08 | 403、审计、健康降级 |

---

## 19. 完整性审计

| 检查项 | 状态 | 说明 |
|---|---|---|
| 项目背景、研究意义、目标定位 | PASS | 第 1 章 |
| Spring AI、ES、RAG 技术选型 | PASS | 第 1.5、7 章 |
| 普通用户以外的完整角色体系 | PASS | 第 2 章，8 类参与者 |
| 核心用例图和用例规约 | PASS | 第 2.3、16 章 |
| 用户管理 | PASS | 第 4、15.1 章 |
| 商品、分类、库存、详情 | PASS | 第 5、15.2、15.5 章 |
| 搜索、购物车、下单、订单、支付预留 | PASS | 第 6、15.3、15.4 章 |
| 语义检索与 RAG | PASS | 第 7.2-7.9、15.7 章 |
| 自然语言导购与个性化推荐 | PASS | 第 7.10-7.13、15.8 章 |
| MCP 动态事实和权限 | PASS | 第 7.12、15.9 章 |
| 客服、知识版本、运营后台 | PASS | 第 8、15.6、15.10 章 |
| 异常、降级、安全、隐私 | PASS | 第 9、15 各矩阵异常列 |
| 接口、错误码、领域事件 | PASS | 第 17 章 |
| 页面、需求、场景、切片追踪 | PASS | 第 18 章及 `slices.json` |
| 真实线上效果结论 | EXCLUDED | 没有线上数据，不虚构结果 |
| 最终模型供应商、Embedding 维度 | NEEDS-CONFIRMATION | OQ-01/OQ-02 |

**结论**：本文件现在是完整的产品需求正文；“完整”指产品范围、角色、用例、功能、异常、权限、数据、接口、非功能、评测和验收均有明确条目，不等同于已经完成代码实现或导师最终批准。`[CONSTRUCTED: completeness audit] [L1: this file]`

---

## 20. 评审后修订要求（v1.1）

本章将负责人评审结论转为正式需求约束。详细属性登记、追踪矩阵、模型契约、证据政策、支付契约、数据治理、权限矩阵和 SSE 重连规则见同目录配套文件。

### 20.1 需求属性与状态

每条 P0/P1 需求必须在 `requirements-register.md` 中记录：`ID`、`type`、`text`、`source`、`rationale`、`owner`、`priority`、`status`、`release`、`verification`、`acceptance`、`trace` 和 `risk`。状态仅允许 `Proposed`、`Drafted`、`In-Revision`、`Approved`、`Implemented`、`Verified`、`Deferred`、`Rejected`；未达到批准条件的条目不得进入正式基线。

### 20.2 端到端追踪

需求必须按以下链路维护：

`BR -> UR/UC/US -> FR/NFR/IR/DATA/BRULE/CON -> TC/验收 -> 设计/实现/文档`

任何无法反查来源或无法正向链接验证项的条目必须标记为 `ORPHAN`，在基线前补齐或删除。

### 20.3 模型与向量契约

首期使用单一外部 Chat API 和单一外部 Embedding API；供应商、模型名、协议、维度、上下文窗口、超时、重试、限流、预算和数据区域在 `contracts/model-provider.md` 中登记。Embedding 维度在首次建索引前锁定；更换维度或模型时必须新建版本化索引并完成数量/hash 校验，不得原地修改既有 mapping。

### 20.4 RAG 证据与拒答政策

RAG 仅允许使用 `ACTIVE` 且 `VERIFY` 通过的知识分片。最低证据分数、最少证据数、版本冲突、引用 locator、引用长度、拒答模板和人工升级条件统一由 `contracts/evidence-policy.md` 管理，并在每次回答的 trace 中记录 policy 版本。动态价格、库存、订单和配送不得由 RAG 证据替代，必须来自授权业务工具。

### 20.5 交易和支付契约

本期只实现模拟支付，但支付接口必须使用供应商无关的 `PaymentIntent`、`PaymentAttempt` 和回调状态契约。金额以最小货币单位保存；客户端金额和状态不可信；重复回调、重复建单、超时关单和库存补偿必须幂等。详细状态转换和验收见 `contracts/payment.md`。

### 20.6 数据治理与权限

推荐行为、会话、引用、上传文件和审计数据必须记录目的、数据分类、同意状态、访问角色、保留期限、删除/匿名化规则和导出限制。后台权限细化到 `action/resource/scope/audit_required`，角色合并采用显式规则，拒绝优先。详细要求见 `data-governance.md` 和 `permission-matrix.md`。

### 20.7 质量与容量基线

首期本地演示目标至少记录：商品数、用户数、知识分片数、单文件大小、索引吞吐、并发搜索数、SSE 并发数、允许错误率、启动时间和恢复时间。所有目标均标记为“毕业设计演示目标”，不表述为生产 SLA；测量方法、数据集和通过阈值必须进入 `spec.md`。

### 20.8 评审修订状态

| 修订项 | 当前状态 | 关闭证据 |
|---|---|---|
| 外部模型契约 | IN-REVISION | `contracts/model-provider.md` + 项目负责人确认 |
| P0/P1 交付包 | PROPOSED | `plan.md` 与 `slices.json` 同步版本 |
| 需求属性与追踪 | IN-REVISION | `requirements-register.md` + `traceability-matrix.md` |
| RAG evidence policy | IN-REVISION | `contracts/evidence-policy.md` + 黄金集结果 |
| 支付状态契约 | IN-REVISION | `contracts/payment.md` + 幂等测试 |
| 数据治理与权限 | IN-REVISION | `data-governance.md` + `permission-matrix.md` |
| SSE 与错误语义 | IN-REVISION | `contracts/sse-reconnect.md` + 场景测试 |

在上述 P0 修订项全部关闭或由批准人书面风险接受前，`design-gate.json.approved` 必须保持 `false`。
