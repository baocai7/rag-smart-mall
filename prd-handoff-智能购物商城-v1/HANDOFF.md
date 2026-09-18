# 《智能购物商城设计与实现》PRD Handoff

## 1. Substance summary

本交付包定义一个基于 Vue 3、Spring Boot、Spring AI、Elasticsearch、MySQL、Redis 和 MinIO 的智能购物商城。P0 形成“登录/浏览/搜索/购物车/模拟支付/订单”和“知识入库/混合检索/RAG/SSE/引用”两条可演示闭环；P1 加入只读 MCP、AI 导购、ItemCF、客服接管、FAQ 版本和黄金集评测；P2 明确不承诺真实支付、复杂促销、多智能体和生产级平台能力。模型调用统一使用外部 Chat API 和外部 Embedding API，不使用 Ollama。完整的人读版需求正文见 `PRD.md`，覆盖 100 余条模块化需求、用例、异常、接口和验收矩阵。`[CONSTRUCTED: p0_context_lock.md + p2_strategy_rationale.md + PRD.md] [L1: p0_context_lock.md]`

## 2. Task record

| Item | Value |
|---|---|
| Requester | 项目负责人（毕业设计作者） |
| Desired outcome | 可直接用于毕业设计开发、导师评审和答辩验收的完整 PRD 与工程交接包 |
| Sources | 工作区需求、技术、推荐、UI、数据库、后端架构文档；当前对话中的外部 API 指令 |
| Acceptance | `spec.md` 场景可复现；`plan.md` 可排期；数据和接口契约无关键冲突；动态事实和引用边界明确 |
| Boundaries | 只写需求和交接资料，不实现代码，不宣称线上业务效果 |
| Blocker rule | 每个阻塞项只保留一个问题、一个确认角色和一个关闭时间 |
| Receipt | 本目录已生成 P0-P4 文档、数据模型、契约、切片图和设计门；未执行 Gate 3 审批 |

## 3. Artifact map

- `PRD.md`: 面向导师、开发和答辩评审的人读版完整产品需求说明书，覆盖项目概述、角色用例、全模块功能和智能搜索/推荐重点需求。
- `p0_context_lock.md`: 常量、范围、指标、输入就绪度、决策寄存器。
- `p1_research_base.md`: 证据账本、研究综合、冲突和缺口。
- `p2_strategy_rationale.md`: 战略下注、优先级、成功指标、风险和明确降级。
- `p3_product_spec.md`: 需求条目、用户故事、业务规则和追踪关系。
- `spec.md`: 可独立执行的验收场景和非功能要求。
- `plan.md`: 12 个切片、依赖、14 周排期和 Done 标准。
- `data-model.md`: 数据所有权、核心实体、ES/Redis 边界和一致性。
- `backend-owner-database-design.md`: 后端负责人表结构、事务边界、迁移顺序和责任证据。
- `backend-owner-domain-diagrams.md`: 功能依赖图、交易/AI 分域 ER 图、下单与 RAG 时序图、状态机，以及当前 SQL 与目标模型的差异标注。
- `backend-role-function-business-logic.md`: 按角色拆解功能、权限、状态前置条件、购买资格、端到端流程、错误幂等和后端实现检查项。
- `ui-plan-independent-review.md`: UI 方案独立需求审查，记录 P0/P1/P2 缺陷、修订要求、验证方式和复审门槛。
- `ui-function-information-architecture-plan.md`: 评审修订后的前后台页面、角色权限、业务状态、SSE、支付、推荐隐私和原型验收方案。
- `low-fidelity-prototype-functional-baseline.md`: 首轮低保真原型的页面范围、功能冻结决定、状态门禁和原型走查门槛。
- `figma-high-fidelity-customer-design-plan.md`: Figma 能力边界、C 端高保真页面、同步插图资产、组件库和 Figma-to-Vue 交接规则。
- `backend-code-generator-selection.md`: MyBatis-Plus FastAutoGenerator 选型及生成/人工编码边界。
- `requirements-register.md`: 需求属性、状态、验证方法和管理指标。
- `traceability-matrix.md`: 业务目标到需求、验收和切片的追踪矩阵。
- `data-governance.md`、`permission-matrix.md`: 数据生命周期和操作级权限。
- `contracts/model-provider.md`、`contracts/evidence-policy.md`、`contracts/payment.md`、`contracts/sse-reconnect.md`: 评审后补充的关键契约。
- `contracts/`: 助手、搜索、交易、知识和推荐接口契约。
- `slices.json`: 机器可读的依赖图和业务不变量。
- `case-contract.md`: 常量、不变量、停止条件和 Gate 状态。
- `design-gate.json`: 人工审批标记，当前为 `approved=false`。

## 4. Claim manifest

| Claim | Tag | Source | Depends on |
|---|---|---|---|
| 产品由商城、运营后台和智能服务层组成 | FOUND | `[L2: docs/02-需求与产品/rag_smart_mall_product_requirements.md §1]` | Scope |
| MySQL 是交易事实源，ES 是读模型 | FOUND | `[L2: docs/03-架构与技术方案/rag_smart_mall_technical_plan.md §1]` | Data model, checkout |
| 外部 API 替代 Ollama | FOUND | `[L0: current conversation]` | Model boundary |
| AI 导购 + ItemCF 是推荐路线 | FOUND | `[L2: docs/03-架构与技术方案/智能推荐模块技术方案.md §1,§9]` | P1 recommendation |
| 有效智能购物闭环率是 NSM | CONSTRUCTED | `[L1: p2_strategy_rationale.md §4]` | Gate 1 confirmation |
| 线上转化率、SLA 和真实用户规模 | NEEDS-CONFIRMATION | `[L2: workspace inputs]` | No load-bearing claim |

## 5. Gate brief

状态：AMBER/IN-REVISION。评审提出的模型契约、P0/P1 交付包、需求属性、追踪、证据政策、支付、数据治理、权限和 SSE 契约已形成修订产物；仍需项目负责人/指导教师关闭 OQ-01 至 OQ-03 并提供对应证据。`design-gate.json` 继续保持 `approved=false`。`[CONSTRUCTED: review-revision-log.md + revised artifacts] [L1: review-revision-log.md]`

## 6. Five confirmation questions

1. 指导教师是否接受“有效智能购物闭环率”作为本项目北极星指标？
2. 最终 Chat API 的供应商、模型名、限额和区域是什么？
3. Embedding API 的供应商、模型名和向量维度是否锁定为 1024？
4. MCP 是否只连接本地业务服务 Mock，且首期只读？
5. 最终提交是否需要由本包再生成 DOCX/PDF 版？

## 7. Assumptions and judgement log

| Assumption | Decision | Risk if wrong | Validation |
|---|---|---|---|
| 项目为单一毕业设计负责人 | 采用 solo decision shape | Gate 责任不清 | 项目负责人确认 |
| 采用外部 API | 所有模型能力配置化 | API 限额或延迟不满足 | 用黄金集和预算实测 |
| Embedding 维度 | 当前建议 1024，尚未锁定 | 首次建索引前锁定；变更需新索引 | OQ-02 锁定 |
| 真实支付不在首期 | 使用模拟支付 | 业务展示不等于真实商业系统 | 论文范围说明 |

## 8. NEEDS-CONFIRMATION queue

见 `p0_context_lock.md` 和 `inference-confirmed.json`。当前未关闭，因此本包不能标记为最终批准交付。

## 9. Considered and deprioritised

- Ollama：与当前用户 API 指令冲突，移出当前方案。
- Milvus/FAISS：与 ES 单一检索平台原则冲突。
- Spark/训练平台：超出本科毕设周期，ItemCF 采用单机离线作业。
- 真实支付/退款：资金和合规边界过大，保留模拟流程。
- 多智能体和自动下单：不可控风险高，不作为验收条件。

## 10. Success metrics

| Metric | Tool/query | Window | Evaluation | Threshold |
|---|---|---|---|---|
| Recall@5 | 黄金集期望来源是否在检索前 5 | 固定数据集 | Gate 2, final | 记录基线和改进，不预设线上结论 |
| Citation hit rate | 引用 source/version/page 是否匹配证据 | 固定数据集 | Gate 2, final | 目标 >= 95%（待导师确认） |
| No-evidence refusal accuracy | 无证据问题是否拒答/转人工 | 固定数据集 | Gate 2, final | 目标 >= 95%（待导师确认） |
| SSE first-token p95 | trace latency histogram | 本地演示 | 每次演示 | <= 3s 目标 |
| Order invariants | DB assertions for amount/idempotency/inventory | 全部交易场景 | 每次验收 | 100% |

## 11. Self-assessment

- Strongest: 需求、数据、接口、场景和切片之间有追踪关系。
- Weakest: 缺少真实用户和模型服务数据，效果指标仍是评测目标。
- Top assumption: Embedding 维度和外部 API 限额；必须在建索引前实测。
- Recommended next step: 先让项目负责人和指导教师关闭 OQ-01 至 OQ-03，再按 `plan.md` 从 S1 开发。

## 12. Standalone status

本包为 STANDALONE 交付，未配置下游工程注册表和 seam check；因此 `slices.json` 的 surfaces 来自本次需求并标记为项目约定，不表示已经完成代码交接。`design-gate.json` 保持 `approved=false`，须由人类评审后修改。

## Domain diagram baseline

后端实现应先以 `backend-owner-domain-diagrams.md` 的图形基线梳理模块调用链和事务边界，再拆分 Controller、Application Service、Domain Service、Repository 与异步 Worker。图中标记为“当前表”的实体来自 `rag_smart_mall_schema.sql`；标记为“目标表”的实体必须先完成 Flyway 迁移和回填验收，不能直接生成或调用对应接口。当前 SQL 统计为 75 张表、155 个外键关系。
