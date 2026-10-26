# Day54 商品专属摘录依据契约（2026-10-25）

## 对外行为

既有导购 CANDIDATES 分支仍展示向量顺序靠前的最多 3 项、经过 MySQL 同 SKU 偏好复核的商品。每项新增可选 `recommendation`；历史无此字段仍可投影。该字段提供资料摘录依据，不生成“更适合你”“最好”等个性化或相对优劣结论，也不改变商品顺序。

- AVAILABLE / EXACT_PRODUCT_QUOTE：`quote` 为当前选中知识片段中的原样子串，1–500 字符，无控制字符；`citationOrdinal` 为当前回答从 1 开始的连续引用序号。
- UNAVAILABLE / NO_PRODUCT_EVIDENCE：没有允许使用的商品专属证据；通用来源和其他商品来源不会变成当前商品的理由。
- UNAVAILABLE / INVALID_EVIDENCE：来源/索引归属、登记信息、hash、分数、页码或摘录等校验未通过。
- UNAVAILABLE / RETRIEVAL_UNAVAILABLE：依赖失败，保留原卡片且不暴露异常信息。
- UNAVAILABLE 的 `quote`、`citationOrdinal` 为 null/省略。取消和 revision/owner 栅栏失效直接停止，不降级为可用理由。

每张卡片只检索一次，单轮最多 3 次；查询为商品标题（目录限制不超过 200 字符），使用既有有界 BM25 + kNN + RRF 和最低 0.72 证据门槛。检索 SQL 包含当前商品及通用来源，但摘录只取第一个精确商品归属的合格片段。通用结果占据前五证据窗口可能使专属资料不可用；不宣称穷尽所有知识。无新增 Chat 调用、模板或迁移。Embedding 仍可能产生模型配额/费用，受已有预算与超时控制。

## 归属、事务和传输

MySQL 当前 ENABLED 来源、ACTIVE 版本、完整 INDEXED chunk 登记限定检索范围；adapter 校验 source/version/chunk/hash/页码，并新增 ES productId 与 MySQL source.product_id 一致性校验。登记的真实数据库 chunk ID 用于引用，不把 ES 文档 ID 当数据库 ID。

回答正文、guidePlan metadata、trace、retrieval hit、citation 在同一 MySQL 完成事务中提交；先复核当前 owner/revision/STREAMING。提交前不发送 token/citation/done；失败时事务回滚，消息转 FAILED 并发送 error。事务后传输失败仍可能留下已完成回答，按既有回放/历史契约恢复。

hit 的 `selected_for_prompt=false`，metadata 仅 `{"usage":"EXTRACTIVE_GUIDE"}`。trace 校验仅为 SEARCH 路由、定位完整且具有该精确用途标记的摘录开放引用资格，仍执行正文 hash、原样子串和来源快照校验；其他未选中证据仍不可引用。该标记不是模型调用证明。引用事件沿用 token → citation → done 顺序，三者均在完成事务提交后，包含 product/source/version/chunk 的字符串 ID、来源标题/版本、页码和摘录；done.guide.products 的序号与其一致。

## 历史与局限

历史返回有界、类型化的 recommendation，旧版卡片不补造理由。AVAILABLE 摘录必须匹配同一历史消息已持久化 citation 的商品、序号和原文，否则 guidePlanState=UNAVAILABLE，原正文和正常引用仍返回。历史不调用模型、ES，也不因来源停用而改写已提交的资料快照；不是当前价格、库存或知识有效性证明。

检索与完成事务之间来源可能变化，本轮保证检索时验证及历史快照，不宣称知识发布锁跨网络原子化。未实现针对已确认场景生成的综合推荐理由、比较理由、真实普通搜索回退、自然语言增量确认或前端接入。合成 provider/索引证据不代表正式语义质量、容量或 G4/P0 验收。
