# 智能购物商城需求交接包

本目录是《智能购物商城设计与实现》毕业设计项目的当前权威需求基线，版本为 `v1.1-review-revision`。项目采用 Spring Boot + Spring AI + Elasticsearch 的 RAG 架构，模型调用边界为外部 Chat API 与外部 Embedding API；本基线不使用 Ollama。

## 先阅读什么

1. `PRD.md`：完整产品需求说明书。
2. `PRD-独立需求工程质量审查.md`：独立需求质量审查结果。
3. `PRD-多视角评审报告.md`：产品、架构、AI/RAG、测试、安全和答辩视角的交叉评审。
4. `PRD-负责人需求评审与决策讨论稿.md`：负责人讨论、分歧和待决策事项。
5. `review-revision-log.md`：评审问题到修订产物的对应关系。
6. `HANDOFF.md`、`spec.md`、`plan.md`、`data-model.md`、`contracts/`：可交接的范围、验收、排期、数据模型和接口契约。
7. `backend-owner-database-design.md`：后端负责人专用的表结构、事务边界、迁移顺序和交付责任。
8. `backend-owner-domain-diagrams.md`：功能依赖、分域 ER 图、关键时序图、状态机和当前/目标表差异，作为后端负责人梳理业务联系的图形基线。
9. `backend-role-function-business-logic.md`：从角色、权限、状态、购买资格到端到端业务流程的后端开发逻辑总览。
10. `ui-plan-independent-review.md`：UI 功能与信息架构方案的独立需求质量审查和缺陷记录。
11. `ui-function-information-architecture-plan.md`：评审修订后的 UI 功能、页面、角色权限、业务状态、交互链路和设计交付方案。
12. `low-fidelity-prototype-functional-baseline.md`：低保真原型范围、页面功能、状态门禁、页面串联和进入高保真的门槛。
13. `figma-high-fidelity-customer-design-plan.md`：Figma 可行性、C 端高保真页面、同步插图资产、组件库和交接规则。
14. `backend-code-generator-selection.md`：代码生成器选型、生成边界和安全工作流。

## 当前状态

- 评审修订已落地，交付包分为 `P0-Core`、`P1-Required`、`P1-Optional` 和 `P2-Out`。
- `M11` 保留为运行底座，推荐与行为模块统一编号为 `M12`。
- Embedding 维度当前建议为 1024，但必须在首次建索引前由负责人锁定；变更维度必须新建版本化索引。
- `design-gate.json.approved` 保持 `false`。OQ-01～OQ-03、P1 边界最终批准和黄金集实测结果仍需项目负责人/指导教师确认。
- 当前 `rag_smart_mall_schema.sql` 实际包含 75 张表和 155 个外键关系；支付三层语义和推荐行为表仍需迁移，详见 `backend-owner-domain-diagrams.md` 第 9 节。

## 目录外历史文件说明

根目录下的 `rag_smart_mall_*` 旧版技术方案、任务拆解和旧 Word 文件属于历史材料，其中部分仍写有 Ollama。它们不属于本次 `v1.1` 需求基线；如需继续使用，必须以本目录的模型供应商契约和交付包定义为准进行迁移。

## 封存校验

`.seal.txt` 和 `design-gate.json` 保存当前交接文件的 SHA-256 校验值。任何修改都应同步更新校验值，并重新执行 JSON、追踪矩阵和文档渲染检查。
