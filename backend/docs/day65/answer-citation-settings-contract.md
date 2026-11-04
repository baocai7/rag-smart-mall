# B21 每次回答的引用上限

2026-10-30。管理页 B21 的 `maxCitations` 范围为 1..10，初始值 5；技术方案约 top5 为初始注入值，不是要求永久固定五条。现有实现硬编码最多五条窗口，策略与 Prompt 仅支持八条。本项保留默认 5，明确将有界支持范围扩至 10，使发布值进入证据选择、Prompt、SSE 和持久化全过程。

## 管理发布

GET/POST `/api/v1/admin/platform/answer-citation-settings`，仅管理非敏感键 `rag.answer-citation-limit`。POST 精确接受 confirmed=true、expectedVersion、maxCitations 三字段，最大引用为 JSON 整数 1..10。拒绝查询参数、未知/重复字段、尾随 JSON、浮点/字符串/溢出、0/11。默认部署值 5，`smart-mall.rag.answer-citations.max-citations` 可配置；非法部署值阻止启动。

数据库 ACTIVE 文档优先部署默认，文档损坏、敏感标志或依赖失败 503，不回退。GET 返回有效版本、部署默认和最近 20 个 ACTIVE/RETIRED 版本。JWT config:manage 之外，短 READ_COMMITTED/5 秒事务在读历史/重读 ACTIVE 后再查当前同 actor 的 ACTIVE 未删用户、ACTIVE 管理员及 config:manage；撤权 403 优先，配置改变 409，不返回混合快照。

POST 以 expectedVersion 退役/插入递增版本并写 SYS_CONFIG_UPDATE/ANSWER_CITATION_SETTINGS 审计，写后再复核当前同 actor 权限；拒绝/异常全回滚。200/no-store，400 非法，401/403 身份或权限，409 版本冲突，503 依赖。只读固定 JSON 列，不选择任意键或 value_cipher。无新 DDL、历史回填或既有库迁移。

## 普通 RAG

生产 RagKnowledgeRetrievalAdapter 在开始检索前读取一次 `AnswerCitationLimit`，将明确快照传给 RRF/证据门禁。仍是每路最多 top10，RRF 最多 100 个有界候选；在分数门禁之前截取本次 maxCitations 窗口，低位强证据不能绕过已限定窗口。门槛 0.72、ACTIVE/完整 SQL chunk 登记/ES 投影一致性、片段 500 字和无证据拒答保留。

参数不是“必须凑够 N 条”。低证据可能少于上限或拒答。上限为 10 时真实允许选择/注入 10 条，策略/Prompt 的范围一致扩大到 10；Prompt 总长度仍 20000、模板 12000、问题 4000、约束 2000、工具数 3 等独立约束不变，过长仍失败，不截掉来源信息或静默扩大总预算。

同一 selected 集合生成 Prompt、trace/retrieval hits、citation 与 SSE；先完整提交回答/引用，再发 citation/done。参数在生成期间改变不重写已选证据或在途回答，下一次检索读取新值。既有两参数检索 API 保留；新增带明确快照的重载供组合调用，生产搜索适配器覆盖它以真正扩大/缩小窗口，默认实现对其他适配器返回的 selected 施加上限。

## 导购回答

开始商品摘录阶段时读一次参数，最多三件卡片的检索共享该快照，不因各商品重新读取配置。每个成功匹配的商品专属摘录消耗一个引用名额，ordinal 连续；通用、跨商品、低分/无效/不可用证据不消耗。达到上限后保留剩余商品卡片，不再发这些商品的检索，recommendation 为 UNAVAILABLE/CITATION_LIMIT_REACHED，quote/ordinal 为空，回答明确说明“本次引用已达上限，未展示该商品资料摘录”。不能伪称未检索商品没有资料。

既有每商品最多一个摘录、每回答最多三张卡片保持，因此配置大于三不要求导购产生更多引用。该限制不扩展商品数量、模型理由或开放语义质量。新 reason 被公开计划和历史投影明确接受；旧历史缺失 recommendation 的兼容保持。配置故障在商品检索循环之外失败，不能被吞成一组普通“检索不可用”摘录；商品规划可能已完成自己的搜索，参数快照只覆盖本次引用阶段，不声称所有导购依赖在故障前均未调用。

## 回放、历史与验证

配置发布不重算历史或重放，不重新请求模型。原引用快照、Prompt 证据数、trace/hit 与已生成 guidePlan 均按其生成时结果保留，即使后来引用额度降低/升高或来源停用。

新单测覆盖严格文档/范围/默认、治理授权/CAS/审计、真实门禁窗口 1/9/10、低分拒绝、Prompt 10/11 和总长度预算、组合快照、导购共享额度/保留卡片/故障。新增 HTTP 场景使用真实认证、MySQL/Redis/ES/IK、生产 RAG 与导购消费者和本机合成 Chat/Embedding，手工准备知识/商品及对应索引夹具，不 mock 业务。检查 5→1→10、Chat 阻塞期间发布后仍按原 10 提交、下一答 1、再次升至 10，配置坏值不新增该普通检索/模型调用，导购整答 1/3 与历史/重放保持。

平台授权 HTTP 场景扩展第五类，另行重跑限流、知识发布/历史、完整购物和 RAG 传输回归。此项不替代上传/解析/worker 发布、真实 provider/语义质量、管理 UI 接线、容量/多实例或系统 Gate；原待批 Embedding 超时补丁未应用。

## 2026-10-30 固定输入验证

最终独立快照 `/private/tmp/backend-answer-citation-final-v3-20261030` 在 19:01:40 完成，03:58，1585 应用 unit/215 类、17 IT/6 类全部通过。新增 38 unit（五新类 34 项和旧导购类新增 4 项）、一个新 HTTP IT；旧传输类仅增加压力回归部署额度 1000/2000，生产默认 20/100 不变。新场景 70 次应用 HTTP 含四登录，真实 Prompt 数精确 `[5,1,10,1,10]`，导购整答 `[1,3]`，最终 SQL citation 31、配置 v24/24 审计/历史 20；坏配置时普通问答新增模型请求为零。新场景本机合成 Chat/Embedding 5/11，外部 provider 零。

五类平台最终授权 54 HTTP，实际读后撤权 5 组、审计写后撤权回滚 5 组、读期间发布冲突 5 组，最终十版本/十审计；旧限流 74、购物 155、知识五阶段 27/31/30/22/32 共 142，分列总 495 应用 HTTP 观察。另十二项真实 RAG 传输 JUnit 不纳入该观察总数，检索在传输类显式 mock；购物 15 Chat/45 Embedding、知识初始阶段 2 Chat/3 Embedding 为本机合成请求。不能称全部模型零、全部新增或把 HTTP 次数当 JUnit。

失败尝试单独保留：首 unit 1585/三错误为内容 SHA 不匹配；首 full 在 unit 1585/三错误即停，为每路 top10 与 total 夹具错误；第二 full 的 1585 unit 全过、17 IT 八失败三错误，为多版本装入单版本索引快照及旧传输累计请求超过新小时默认额度。均只修测试夹具/测试部署，不降低生产门禁；失败与成功数量不相加。

1458 复制输入前后稳定，1441 Java/迁移/POM 用独立校验器、17 配置/资源/seed 单列哈希；28 自有 Java（14 新14改）与当前一致。当前 53 声明输入/7 数据证据和快照 1441/7 均 HASHES_MATCH；V1–V22、三 POM、原 Embedding 客户端不变，Security 仅新增本参数精确 GET/POST 路由。证据 `evidence/answer-citation-settings-*20261030.json`，主 manifest SHA256 `829ad87830f2807d55bbec73fad7903c13f8b3c9bd847565e6772414d411b7e1`，快照 manifest `c2e87f6e542d2093408a5be6013f66383551a2ffa7cd4cfdfc3c2f1faa5cba8f`。哈希只证明声明字节，Gate 仍 NOT_EVALUATED。

无新 DDL、既有库迁移、前端接线、真实秘密/provider、提交推送或部署。管理事务最后复核到提交/响应仍有窗口，REQUIRED 可继承外层事务；不据此宣称任意外部历史修改或多实例的永久原子授权。下一独立候选为 B21 订单支付保留时长与现有超时取消任务，先明确改变参数对既有待支付订单的影响。
