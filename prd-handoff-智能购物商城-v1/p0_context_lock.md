# P0 Context Lock

## 1. Locked constants

| Constant | Locked value | Evidence/status |
|---|---|---|
| Company | 毕业设计项目，暂不对应真实商业公司 | `[NEEDS-CONFIRMATION -> 项目负责人: blocks ownership metadata]` |
| Product | 智能购物商城 | `[FOUND: rag_smart_mall_product_requirements.md §1] [L2: docs/02-需求与产品/rag_smart_mall_product_requirements.md]` |
| Strategy statement | 用模块化单体承载商城交易闭环，并用 Elasticsearch 检索、Spring AI 生成、外部模型 API 和受控实时工具增强购物决策的可解释性。 | `[INFERRED: from rag_smart_mall_technical_plan.md §1-3] [L2: docs/03-架构与技术方案/rag_smart_mall_technical_plan.md]` |
| Release target | 毕业设计首期可答辩版本，14 周主计划，预留 2 周缓冲 | `[FOUND: rag_smart_mall_technical_plan.md metadata] [L2: docs/03-架构与技术方案/rag_smart_mall_technical_plan.md]` |
| Surfaces | 消费者前台、运营后台、Spring Boot REST/SSE API、外部模型 API、Elasticsearch、MySQL、Redis、MinIO | `[CONSTRUCTED: from existing UI/backend documents] [L2: docs/07-UI设计/rag_smart_mall_ui_design.md]` |
| Period | 14 周开发周期，最终答辩前完成 | `[FOUND: rag_smart_mall_technical_plan.md metadata] [L2: docs/03-架构与技术方案/rag_smart_mall_technical_plan.md]` |
| Geography | 中文单区域演示环境 | `[NEEDS-CONFIRMATION -> 项目负责人: blocks localisation acceptance]` |
| Decision shape | `solo`，由项目负责人作日常决策，指导教师在 Gate 1/2/3 进行评审 | `[INFERRED: project context] [L2: docs/01-任务与开题/发给导师的选题沟通.md §1]` |
| Owner | 项目负责人（毕业设计作者） | `[NEEDS-CONFIRMATION -> 项目负责人: blocks final gate approver]` |
| North-star metric | 有效智能购物闭环率：完成一次有证据的智能咨询，并点击推荐商品或进入结算的会话数 / 有效智能咨询会话数 | `[CONSTRUCTED: product outcome definition] [L2: docs/02-需求与产品/rag_smart_mall_product_requirements.md §1.4]` |
| Leading metrics | Recall@5、引用命中率、无证据拒答正确率、SSE 首 token 延迟、模拟下单成功率 | `[CONSTRUCTED: from RAG and transaction acceptance requirements] [L2: docs/03-架构与技术方案/rag_smart_mall_backend_architecture_design.md §7]` |

## 2. Scope lock

### In scope

- P0-Core: 注册登录、商品目录、搜索筛选、购物车、结算、模拟支付、订单、库存/发货、知识入库、Hybrid RAG、SSE、引用、拒答、后台基础治理。
- P1-Required: 三个只读 MCP 工具、AI 导购、客服接管、FAQ/版本和黄金集评测。
- P1-Optional: ItemCF 首页推荐、推荐行为闭环和扩展运营报表；只有在 P0-Core/P1-Required 稳定后交付。
- P2-Out: 真实支付、复杂促销、多租户、多智能体自动决策、自动下单、生产级财务对账。

`[FOUND: rag_smart_mall_product_requirements.md §1.2-1.3] [L2: docs/02-需求与产品/rag_smart_mall_product_requirements.md]`

### Technical baseline

Java 21、Spring Boot 3.4.5、Spring AI 1.0.0、Vue 3 + TypeScript + Vite、MySQL 8、Redis 7、Elasticsearch 8.15.3、MinIO、Docker Compose。模型通过外部 Chat API 和外部 Embedding API 接入，API Key 由环境变量或密钥文件提供；不使用 Ollama。

`[FOUND: backend/pom.xml] [L2: backend/pom.xml]`  
`[INFERRED: user directive and current recommendation document] [L0: current conversation]`

## 3. Input readiness

| Input | Status | Treatment |
|---|---|---|
| 现有产品需求文档 | available and sufficient | 用于角色、范围、流程和优先级基线 |
| 技术方案 | available but needs processing | 移除历史 Ollama 方案，保留 API、ES、Redis、Spring AI 边界 |
| 推荐模块方案 | available and sufficient | 作为 P1 推荐能力与论文实验输入 |
| UI 设计说明 | available and sufficient | 作为页面、状态和导航验收输入 |
| 数据库设计 | available and sufficient | 作为数据模型与所有权输入 |
| 真实用户数据/线上分析 | not available, accepted gap | 相关数字改为评测目标或 NEEDS-CONFIRMATION，不虚构线上结果 |
| 最终模型供应商和 embedding 模型 | not available, accepted gap | 配置化，交付前锁定名称、维度和限额 |

## 4. Decision registers

### Locked decisions

| Decision | State | Owner | Notes |
|---|---|---|---|
| 模块化单体 | locked | 项目负责人 | 适合本科毕设部署与联调 |
| MySQL 是交易事实源 | locked | 项目负责人 | ES 只作为搜索/RAG 读模型 |
| 外部 API 模型 | locked | 项目负责人 | 不引入 Ollama；端点、模型名配置化 |
| ES 同时承载关键词和向量检索 | locked | 项目负责人 | 不新增 Milvus/FAISS |
| RAG 与 MCP 分工 | locked | 项目负责人 | 稳定知识用 RAG，动态事实用受控只读工具 |
| 推荐采用 AI 导购 + ItemCF 混合路线 | locked | 项目负责人 | AI 导购为主功能，ItemCF 为基线/增强 |

### Open questions

| ID | Question | Confirmer | When | Blocks |
|---|---|---|---|---|
| OQ-01 | 最终 Chat API 供应商、模型名、额度和区域是什么？ | 项目负责人 | 开发前 | 模型配置和性能验收 |
| OQ-02 | Embedding API 供应商、模型名及最终向量维度是什么（当前建议 1024）？ | 项目负责人 | 建索引前 | ES mapping、重建策略 |
| OQ-03 | 指导教师是否接受“有效智能购物闭环率”作为北极星指标？ | 指导教师 | Gate 1 | 论文指标和验收口径 |
| OQ-04 | 是否需要生成 DOCX/PDF 版提交稿？ | 项目负责人 | Gate 2 | 文档排版交付 |
| OQ-05 | 外部 MCP 服务是否仅使用本地业务服务 Mock？ | 项目负责人 | P1 开始前 | MCP 部署与安全边界 |

## 5. Correctness contract

- 动态价格、库存、订单状态和配送时间只能来自当前业务服务或 MCP 结果，并带时间戳；工具失败时必须说明失败，不得猜测。
- 商品知识回答只能引用 ACTIVE 知识版本的 ES 分片；无证据时拒答或要求补充信息。
- 结算金额、库存和订单归属由后端重新校验，前端金额和 userId 不可信。
- 所有需求条目都带 `risk_class`、`money_path`、`analytics_touch` 和 `requirement -> scenario -> slice` 追踪三元组。
- 真实业务数据和线上效果未提供时，使用 NEEDS-CONFIRMATION 或评测目标，不将预期写成结果。

## 6. P0 stress test

1. 常量来源只使用项目负责人指令和本周期工作区文档。
2. Persona 不参与常量推导，只参与产品设计。
3. 历史文档若与当前外部 API 指令冲突，按当前指令处理并记录为冲突。
4. 未读取的线上数据不进入成功结论。
5. 中文本地化评审责任人暂记为项目负责人，待导师确认。

## 7. Contract echo

本周期为“智能购物商城设计与实现”毕业设计首期版本，范围覆盖商城交易闭环、基于 Elasticsearch 的商品/知识检索、基于 Spring AI 与外部模型 API 的 RAG 问答，以及可选的只读 MCP 和混合推荐增强；决策形状为 solo，项目负责人接受交付，正确性以可追溯引用、动态事实不猜测、后端事务事实和可重复验收为准；真实支付、复杂促销、多智能体和生产级运营分析明确降级，不作为首期承诺。`[CONSTRUCTED: P0 synthesis] [L1: this file]`
