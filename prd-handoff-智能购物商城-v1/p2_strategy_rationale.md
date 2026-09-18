# P2 Strategy Rationale

## 1. Strategic bet

以“可追溯的智能购物决策”作为产品主线：先用可靠的商城交易与商品目录建立事实基础，再用 Elasticsearch 的 BM25 + 向量混合检索召回证据，用 Spring AI 调用外部 Chat API 组织回答；对价格、库存、订单和配送等动态意图，使用受控只读 MCP 查询业务事实；推荐模块用 AI 导购解决冷启动和交互式选购，用 ItemCF 提供行为基线和论文对比。`[INFERRED: p1_research_base.md F-01-F-09] [L1: p1_research_base.md]`

## 2. Why this strategy

1. 交易事实和知识证据分离，减少过期价格或库存进入回答的风险。`[INFERRED: F-03,F-09] [L1: p1_research_base.md]`
2. ES 同时承担关键词、过滤和向量召回，降低本科项目的中间件数量。`[FOUND: rag_smart_mall_technical_plan.md §2-3] [L2: docs/03-架构与技术方案/rag_smart_mall_technical_plan.md]`
3. 外部 API 让模型能力可替换，避免把毕业设计绑定到本地推理环境；模型和 embedding 均配置化。`[INFERRED: current conversation + technical baseline] [L0: current conversation]`
4. AI 导购和 ItemCF 形成可解释的混合推荐实验，对答辩更容易展示“基线-改进-对比”。`[FOUND: 智能推荐模块技术方案.md §9-10] [L2: docs/03-架构与技术方案/智能推荐模块技术方案.md]`

## 3. Priority strategy

| Tier | Product bet | Rationale |
|---|---|---|
| P0 | 商城交易闭环 + RAG 闭环 | 直接支撑题目和答辩主线 |
| P1-Required | MCP、AI 导购、客服质量闭环、黄金集评测 | 提升智能化深度；P0 稳定后交付 |
| P1-Optional | ItemCF、推荐行为闭环、扩展运营报表 | 论文增强；不阻塞答辩主线 |
| P2 | 真实支付、复杂促销、多租户、多智能体 | 研发和安全成本超过毕业设计收益 |

## 4. Success metric hierarchy

| Level | Metric | Definition | Target type |
|---|---|---|---|
| North star | 有效智能购物闭环率 | 有证据咨询后点击商品或进入结算的会话 / 有效咨询会话 | 需 Gate 1 确认 |
| Leading 1 | Recall@5 | 黄金集问题的期望来源进入前 5 的比例 | 离线测量 |
| Leading 2 | 引用命中率 | 回答引用与实际证据来源一致的比例 | 离线人工/规则测量 |
| Leading 3 | 无证据拒答正确率 | 无证据问题被正确拒答或转人工的比例 | 离线测量 |
| Leading 4 | SSE 首 token 延迟 | 请求到首个文本事件的耗时 | 本地演示目标 |
| Guardrail | 订单金额一致性、库存不为负、越权拒绝率 | 交易与安全不可回归约束 | 必须 100% 通过 |

## 5. Explicit drops

- 不做真实支付和退款资金链路：使用模拟支付并记录幂等结果。
- 不做开放网络搜索：RAG 只读取已发布知识，实时信息走白名单工具。
- 不做多智能体自主决策和自动下单：AI 只能建议和查询。
- 不引入 Milvus、FAISS、Spark 或独立消息队列：复用 Elasticsearch、Redis 和 Outbox。
- 不承诺线上转化提升：仅提供离线评测和演示指标。

## 6. Risk register

| Risk | Level | Mitigation | Kill criterion |
|---|---|---|---|
| 外部模型 API 不稳定或超额 | RED | 超时、重试、熔断、降级为关键词搜索；记录 traceId | 连续失败导致 P0 演示不可完成 |
| Embedding 维度/模型变更 | AMBER | mapping 校验、模型版本化、新索引迁移 | 无法重建全部 ACTIVE 分片 |
| RAG 生成幻觉 | RED | 引用约束、无证据拒答、黄金集回归 | 动态事实被猜测或引用不存在 |
| 交易并发库存错误 | RED | 事务、固定锁序、幂等、库存流水 | 库存为负或重复建单 |
| 范围膨胀 | AMBER | P0/P1/P2 门控和变更登记 | P0 主链路延期超过 2 周 |
