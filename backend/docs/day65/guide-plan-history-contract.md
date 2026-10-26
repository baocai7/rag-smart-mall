# Day54 导购计划历史投影

## 入口和归属

复用 `GET /api/v1/assistant/sessions/{sessionId}/messages?limit=50`，不新增endpoint或迁移。limit仍为1–100、按sequenceNo升序、读取一条lookahead决定hasMore；现阶段仍是有界首段读取，没有新增cursor或完整长会话翻页能力。

每次SQL通过当前有效会话的user_id/guest_key_hash过滤，排除删除/过期/关闭会话及已删消息。沿用原消息接口语义：缺已有owner401，不签发游客cookie；非owner（包括管理员）、无此会话或失效会话均200空items/hasMore=false，不泄露资源存在性。读取成功显式no-store。

游客认领后，旧游客不能再读取，新owner可读取已认领会话的历史。这只转移会话历史可见性，不将其中的槽位或轮次导入当前Redis状态。并发认领和查询依赖数据库读取时刻的归属视图，本轮验证顺序边界，不承诺撤回已经授权并发查询的响应。

## 新字段

每条消息新增guidePlanState，另两个字段只在有可用计划时返回：

| guidePlanState | guidePlan / guidePlanHistorical | 含义 |
| --- | --- | --- |
| NONE | 不返回 | 非完成助手消息，或没有声明计划；不暴露用户/失败/待生成消息中夹带的计划 |
| AVAILABLE | 有界类型化计划 / true | 可读取的历史快照，不是当前商品或状态证明 |
| UNAVAILABLE | 不返回 | 已声明计划但超界、损坏、不认识或不一致，原消息/引用仍可读取 |

guidePlan的结构见`guide-shopping-orchestration-contract.md`。只投影outcome/reason、轮次、窗口数量与状态、最多2题、最多3卡片及明确回退动作；不返回metadata原始对象、guideSlots、owner证明、Prompt或其他额外字段。既有content/citations语义保留，不对普通消息原文执行新的内容清洗。

## 校验与失败

SQL只为COMPLETED的ASSISTANT选取metadata.guidePlan和guideRound，不把整个metadata传到应用。超过16000字符时只返回内部拒绝标识。内嵌guideRound须为整数1–5且与消息快照轮次一致；queryPerformed/候选数量/满窗口等必须自洽。

解析器限制JSON嵌套16层、数字字面量64字符和总体字符数，拒绝重复/未知字段、尾随JSON及标量强制转换。值模型校验当前V1已知outcome/reason、问题主题及固定文案、候选数量/卡片基数、唯一商品与SKU、合法ID、字段长度和金额界限。封面兼容旧空值/空串，并允许规范`/api/v1/files/{positive-signed-long}/content`；外部、签名参数、查询/fragment、遍历/编码或非法ID均拒绝。站内入口仍受当前文件ACL约束，历史保留地址不等于下架后仍可下载。真实商品/媒体到导购补证见`published-product-guide-contract.md`，未来扩展仍须维护类型化契约，不可直接开放raw Map。

金额用BigDecimal解析，拒绝超过两位有效小数或越界值；MySQL JSON可能规范化数字显示，返回时统一两位小数，100.0按100.00输出，不做金额舍入。不能把JSON原始显示位数当作MySQL存储保证。

单条无效计划显示UNAVAILABLE，而不是NONE或空成功卡片，不回显原始值/解析异常，不修复或写回记录。数据库资源故障仍503，不伪装空页。数据投影只依赖SQL；游客历史读取已验证Redis暂停下可用，不据此宣称JWT鉴权/RBAC永远不访问Redis。

## 历史语义

卡片保留生成/存储时的商品与匹配SKU、价格，不因后来下架、改价或库存变化重写。guidePlanHistorical=true明确其历史属性；进入详情、加购和结算继续使用既有当前事实校验，不能把历史价格或SKU当作购买授权。此读取不调用Chat、Embedding、ES或当前商品查询，也不恢复guide-state或消耗轮次。

结构化计划可在有限SSE回放窗口消失后读取。问题/候选/回退的生成完成事务继续写同一metadata，写端也校验该值模型。回放与历史是两个入口，读取历史不重新生成或补发原事件。

## 验证和范围

`GuidePlanHistoryHttpIT`使用真实HTTP/JWT/MySQL/Redis和合成存储夹具，验证归属、认领、分页、3可用/4不可用/6无计划消息、两条既有引用保留、回放过期、改价下架、Redis暂停、SQL满池503/恢复及零状态键。它是读取契约专项，不冒充生成质量。

`GuideShoppingJourneyHttpIT`另从真实5轮候选/追问生成读取全部10条消息，确认5条助手计划都AVAILABLE、轮次1–5、三SKU/金额稳定且不增加模型调用/改当前轮次。证据在`evidence/guide-plan-history-{http,generated,summary,manifest}-20261025.json`。

未实现导购UI恢复、保留期/物理清理、长历史cursor、性能容量、RAG推荐理由和实际普通搜索回退；正式provider、语义黄金集与多实例故障仍独立待验，Day54/G4/P0保持部分完成。
