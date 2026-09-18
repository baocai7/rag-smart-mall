# 需求属性登记表（v1.1 修订稿）

## 1. 使用规则

本表是 PRD 功能矩阵的管理补充，不替代 `PRD.md` 的用户可读正文。P0/P1 条目必须具备来源、理由、负责人、状态、发布包、验证方法、验收标准和追踪链接后，才可标记为 `Approved`。

状态流转：`Proposed -> Drafted -> Approved -> Implemented -> Verified`；延期使用 `Deferred`，不采纳使用 `Rejected`。状态变更须记录日期、变更人和理由。

## 2. 属性字段

| 字段 | 说明 |
|---|---|
| ID/type | 稳定标识和需求类别，如 `M04-07/FR` |
| Text | 单一、可观察、可测试的需求陈述 |
| Source | 来源文件、角色或会议决策 |
| Rationale | 对业务目标或用户价值的理由 |
| Owner | 能解释和批准该需求的人 |
| Priority/release | P0/P1/P2 与 P0-Core/P1-Required/P1-Optional/P2-Out |
| Status/version | 生命周期状态和当前版本 |
| Verification | 测试、检查、演示、分析中的一种或多种 |
| Acceptance | 客观通过/失败条件 |
| Trace | 上游 BR/UR/UC 和下游 TC/切片/契约 |
| Risk | GREEN/AMBER/RED 及风险说明 |

## 3. P0/P1 样例登记

| ID/type | Text（摘要） | Source | Rationale | Owner | Priority/release | Status | Verification | Acceptance | Trace | Risk |
|---|---|---|---|---|---|---|---|---|---|---|
| M04-07/FR | 系统使用服务端快照创建订单并在同一事务预占库存 | PRD §6.3；DEC-01 | 防止金额和库存不一致 | 交易/后端负责人 | P0/P0-Core | Drafted | 集成测试、并发测试 | 重复请求只创建一个订单且库存不为负 | BR-02→UC-04→SC-ORDER-02/03→S5 | RED |
| M07-03/FR | 系统仅从 ACTIVE 知识版本召回证据 | PRD §7.5-7.8 | 防止引用草稿或过期内容 | AI/RAG 负责人 | P0/P0-Core | Drafted | 索引验证、RAG 回归 | 草稿/FAILED 分片不进入上下文 | BR-03→UC-03→SC-RAG-01/02→S8 | RED |
| M07-06/FR | 回答保存 source/version/page/chunk 的引用快照 | PRD §7.7；DEC-03 | 支持可追溯和答辩复核 | AI/RAG 负责人 | P0/P0-Core | Drafted | 数据检查、演示 | 每条事实回答至少一条可定位引用 | BR-03→UC-03→SC-RAG-01→S8 | RED |
| M03-06/FR | 搜索合并 BM25、kNN 和过滤结果并记录两路耗时 | PRD §7.5 | 支持检索质量对比 | 架构/AI 负责人 | P0/P0-Core | Drafted | 评测、性能测试 | 固定黄金集可重放且记录候选来源 | BR-03→UC-02→SC-SEARCH-01→S3 | AMBER |
| M01-10/FR | 受保护接口从认证上下文获取 subject 和 roles | PRD §2.2；DEC-01 | 防止越权读取 | 安全/后端负责人 | P0/P0-Core | Drafted | 安全测试 | 他人订单和后台接口返回统一授权结果 | BR-04→UC-09→SC-AUTH-02→S1 | RED |
| M06-06/FR | 知识版本通过数量/hash/version 校验后才可 ACTIVE | PRD §7.6；DEC-03 | 防止不完整索引上线 | 内容运营/AI 负责人 | P0/P0-Core | Drafted | 任务集成测试 | 校验失败保持 FAILED 且可重试 | BR-03→UC-05→SC-KB-01/02→S7 | RED |
| MCP-01/IR | 动态商品事实来自白名单只读工具并带 source/timestamp | PRD §7.12；DEC-03 | 防止模型猜测动态数据 | AI/RAG 负责人 | P1/P1-Required | Proposed | 工具契约测试 | 工具超时不进入事实上下文 | BR-03→UC-02→SC-MCP-01/02→S10 | RED |
| REC-01/FR | 导购从自然语言提取槽位并在最多 5 轮内给出候选或降级 | PRD §7.10；DEC-06 | 支持自然语言选购 | 产品/AI 负责人 | P1/P1-Required | Proposed | 场景测试、人工评测 | 低置信度澄清，超限停止追问 | BR-01→UC-01→SC-REC-01/02→S11 | AMBER |
| OPS-02/CON | 外部模型参数必须版本化并在建索引前锁定维度 | PRD §1.5、20.3；DEC-04/05 | 保证 mapping 和实验复现 | 架构/项目负责人 | P0/P0-Core | Proposed | 配置检查、索引演练 | 维度变化创建新索引版本 | BR-03→OPS-01→S9 | RED |
| DATA-01/DATA | 推荐行为采集必须有目的、同意、保留和删除规则 | PRD §7.11、20.6；DEC-08 | 满足数据最小化和注销要求 | 安全/数据负责人 | P1/P1-Optional | Proposed | 隐私检查、删除演练 | 关闭个性化后停止个性化采集 | BR-05→REC-05→S11 | AMBER |

## 4. 管理指标

| 指标 | 目标 |
|---|---:|
| P0 条目具备完整属性比例 | 100% |
| P0 条目有上游和下游追踪比例 | 100% |
| P0 条目具备至少一个验证项比例 | 100% |
| 未关闭 TBD 且无 Owner 的数量 | 0 |
| 基线后未经 CR 的需求变更数量 | 0 |
