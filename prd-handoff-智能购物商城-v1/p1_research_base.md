# P1 Research Base

## 1. Evidence ledger

| ID | Finding | Tag | Source | Impact |
|---|---|---|---|---|
| F-01 | 产品被定义为消费者商城、运营工作台和 RAG/MCP 智能服务层的组合。 | FOUND | `[L2: docs/02-需求与产品/rag_smart_mall_product_requirements.md §1]` | 决定产品边界 |
| F-02 | P0 必须保证商城与 RAG 闭环，MCP 和运营增强可在 P1 交付。 | FOUND | `[L2: docs/02-需求与产品/rag_smart_mall_product_requirements.md §1.2-1.3]` | 决定优先级 |
| F-03 | MySQL 是用户、商品、库存、订单等事务事实源，ES 是搜索与知识读模型。 | FOUND | `[L2: docs/03-架构与技术方案/rag_smart_mall_technical_plan.md §1]` | 决定数据所有权 |
| F-04 | 后端当前是 Spring Boot 模块化单体骨架，应用端口 8080，MCP 壳端口 8081。 | FOUND | `[L2: backend/README.md]` | 说明现状与实施起点 |
| F-05 | 当前推荐方案以 AI 导购、ItemCF 和向量召回混合为路线，新增行为流水和四个接口。 | FOUND | `[L2: docs/03-架构与技术方案/智能推荐模块技术方案.md §1-6]` | 决定 P1 推荐范围 |
| F-06 | UI 文档定义前台 A/C 页面、后台 B 页面以及加载、空态、错误和无权限状态。 | FOUND | `[L2: docs/07-UI设计/rag_smart_mall_ui_design.md §1-8]` | 决定页面验收 |
| F-07 | 数据库设计覆盖 sys、mall、ai、cs、ops 五类表域，并通过 Outbox 驱动索引。 | FOUND | `[L2: docs/03-架构与技术方案/rag_smart_mall_database_design.md §2-4]` | 决定领域和异步流程 |
| F-08 | 旧技术文档写有 Ollama 本地模型方案。 | FOUND | `[L2: docs/03-架构与技术方案/rag_smart_mall_technical_plan.md §1-2]` | 与当前 L0 指令冲突，必须替换 |
| F-09 | 当前用户明确要求模型使用 API 接口，不使用 Ollama。 | FOUND | `[L0: current conversation]` | 覆盖 F-08 |
| F-10 | 没有线上用户行为和真实业务指标数据。 | NEEDS-CONFIRMATION | `[L2: backend/README.md; workspace files]` | 数字只能作为目标或离线评测 |

## 2. Research synthesis

### User problem

消费者需要在大量商品和说明资料中完成发现、理解、比较和购买；稳定商品知识适合检索增强回答，价格/库存/订单/配送等动态事实必须实时查询。`[INFERRED: F-01,F-03,F-05] [L1: this file]`

### Operational problem

商品、知识版本、索引任务、客服反馈和模型配置需要可追溯，否则回答无法解释、内容更新无法验证。`[INFERRED: F-06,F-07] [L1: this file]`

### Academic value

项目可同时展示检索增强生成、混合检索、可解释引用、受控工具调用和 ItemCF 对比实验；指标以离线黄金集和可复现演示为主，不声称生产效果。`[CONSTRUCTED: F-02,F-05,F-07,F-10] [L1: this file]`

## 3. Contradictions log

| ID | Contradiction | Resolution |
|---|---|---|
| C-01 | 旧文档使用 Ollama，当前要求使用外部 API。 | 采用当前用户指令作为 L0；PRD 中统一写外部 Chat/Embedding API，旧 Ollama 内容仅作为历史证据。 |
| C-02 | 推荐方案把 Embedding 维度写成 1024，但供应商尚未锁定。 | 保留 1024 作为当前索引兼容约束，模型名和供应商列为 OQ-02；若维度变化必须新建索引并迁移。 |
| C-03 | 既有文档同时称 PRD/SRS。 | 本交付包定位为产品需求说明书，并附工程交接结构；不替代详细技术设计。 |

## 4. Research gaps

- 缺少真实用户访谈、线上漏斗和商品规模；不得编造市场规模或转化率。
- 缺少最终模型 API 的限流、价格、区域和 SLA；性能目标是本地演示目标。
- 缺少导师对北极星指标和 P1 范围的正式确认；在 Gate 1 关闭。
