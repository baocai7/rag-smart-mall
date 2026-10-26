# Day54 槽位驱动的候选与模型选题式追问

## 入口与路由

沿用`POST /api/v1/assistant/chat/stream`的可选`guideTurn`，归属、Origin、幂等、轮次计数、唯一逻辑启动、回放及失败恢复规则保持`guide-chat-admission-contract.md`的约定。

带有效guideTurn的购物搜索请求进入本编排；“预算80到120元”“颜色黑色”“继续”等简短偏好续答也可进入，不要求每轮重复“推荐”。保修、说明书、如何使用、是什么等明确知识问题保留原知识RAG。订单、物流、实时/高风险路由不被本编排替代或绕过认证。路由是保守词法规则，不是已验收的模型意图识别或完整语义理解。

编排从已接收且仍有效的SQL ledger读取本轮不可变槽位快照，并复核当前owner/revision/期限/助手STREAMING状态。聊天文字本身不直接写槽位；用户须先使用既有提案确认或完整guide-state PUT明确提交偏好，再带当前revision聊天。本轮整链通过PUT逐步填写完整偏好，没有声称已把每次自然语言回答自动合并到现存槽位。增量提案合并与交互流程仍须继续实施。

## 决策

1. 缺品类：不访问ES/Embedding，允许模型从品类、缺失预算、缺失场景中选择1–2个问题。
2. 有品类：先通过catalog应用层检查当前有效叶分类、规格OPTION与排除品牌，不能继续使用已失效/歧义目录。失败发`GUIDE_PREFERENCES_STALE`、retryable=false；目录依赖故障是失败，不当成0候选。
3. 当前查询去首尾空白后最多200字符，超出则明确`SEARCH_FALLBACK/UNSUPPORTED_QUERY_LENGTH`，不截断或忽略硬条件。productId/constraints在该候选模式暂不支持；若提供则`UNSUPPORTED_REQUEST_SCOPE`且不查询，避免静默丢弃范围。原知识RAG仍沿用它们的既有语义。
4. 通过search应用DTO边界调用生产候选服务，使用当前消息及已确认场景生成Embedding、已发布alias纯向量检索、SQL当前事实复核。预算、同一SKU全部规格、精确排除品牌、可选正可用库存均保留。读取不创建/发布索引；无alias或ES/Embedding失败发`GUIDE_DEPENDENCY_UNAVAILABLE`，不假装空结果或自动SQL关键词搜索。
5. `candidateCount`只表示ES前100窗口内经过当前事实复核的数量。0时询问是否明确调整条件；缺预算/场景时询问缺项；>20或窗口满时允许进一步预算/规格问题。每次最多2问。条件只由后续明确操作调整，不自动放宽。
6. 当前轮次达到配置上限时不再追问，需要追问的分支返回`SEARCH_FALLBACK/ROUND_LIMIT`；上限轮若已有充分候选仍可返回。下一轮由接收层409拒绝，直到显式reset或状态自然过期。失败/取消也占已接收轮次。
7. 1–20项且偏好充分时，返回向量顺序前3项当前商品卡片；matchingPrice与defaultSkuId来自同一匹配SKU。不生成卖点、比较或推荐理由，不把卡片当作知识证据。

## 模型选题

使用独立`GUIDE_FOLLOW_UP`模板，必须ENABLED、唯一ACTIVE版本且内容SHA-256匹配；缺失/禁用/坏hash不调用Chat。该模板本轮只在隔离fixture登记，没有自动向业务库发布Prompt。

生产Chat客户端使用system/user角色，将当前消息、确认槽位、候选窗口数量及允许主题作为JSON数据。模型仅返回`{"topics":["CATEGORY"]}`等1–2个不同主题；服务端严格拒绝未知/重复字段、尾随JSON、空/过多/重复/未授权主题、截断输出与多余自由文本。主题固定为CATEGORY/BUDGET/SCENARIO/SPECS/CONSTRAINTS，最终中文问题由服务端模板渲染。模型不能决定商品事实、填写用户偏好、下单或生成任意卖点。

这是模型选择区分性主题，不是任意自由文本追问；是否足够区分候选仍须正式黄金集评价。输出非法/模型不可用/配额耗尽或Prompt不可用返回明确SEARCH_FALLBACK及安全reason，questions为空；每日预算门禁保留MODEL_DAILY_CALL_LIMIT信号。

## SSE、SQL与精度

正常序列为accepted/status(RETRIEVING)/retrieval/status(GENERATING)/token/done，不产生citation。retrieval含queryPerformed与`countScope=REVALIDATED_TOP_100_WINDOW`；queryPerformed=false时count=0只是没有查询，不能解读为全目录无候选。

`done.guide`含outcome、reason、guideRound、candidateCount、queryPerformed、countScope、windowFull、indexStale、questions及products。products结构为`{product: <PublicProductCard>, matchingPrice: <decimal>}`。回退另有`fallbackAction=ORDINARY_SEARCH`，done.status为DEGRADED；这只是明确回退动作，**尚未执行普通搜索**。其他正常计划done.status为COMPLETED。

计划先转换为纯JSON scalar/map/list，再由既有严格SSE冻结校验；不向该边界开放任意Java对象。Redis回放reader按BigDecimal读取小数，保留金额精度/scale，避免首次100.00变为回放100.0或大金额Double转换。

计划保存到助手metadata.guidePlan，与本轮guideSlots/guideRound等快照保留；答案与SEARCH trace在同一SQL事务持有会话锁后提交，通过既有完成屏障复核当前归属与状态，再发送token/done。trace的knowledge evidence计数为0，无伪造citation。产品召回逐项score/hit、完整模型usage和推荐理由证据尚未作为该切片的完整实验采集。

查询到的卡片事实只代表该次SQL复核，不冻结之后目录、价格或库存，购买时仍须走既有预览/下单检查。生成期间reset/认领/新revision会阻止迟到计划提交；已发生的provider调用不能撤回。当前策略由较新revision取代旧在途工作的提交资格，并非会话串行队列或即时取消外部HTTP。provider请求重试次数沿用既有配置，不宣称恰好一次。

后续message GET已增加owner限定的有界guidePlan历史投影，见`guide-plan-history-contract.md`；回放过期后可读取计划，坏计划单条UNAVAILABLE，不恢复状态。UI恢复仍未联调，不能由接口可读推断前端已完成。RAG推荐理由/引用、实际普通搜索回退、自然语言增量槽位合并、UI、正式provider/语义质量与多实例崩溃均独立待验。

## 证据

`GuideShoppingJourneyHttpIT`无业务mock，真实回环HTTP/MySQL/Redis/ES/IK和生产Chat/Embedding客户端连接本地合成provider。25个合成商品，逐步明确槽位，从缺品类问题到25项窗口，再>20项追问，收敛3个匹配SKU；涵盖无“推荐”关键词的预算续答、轮次上限、故障/回放、Prompt门禁、目录变更及迟到结果取消。

证据见`evidence/guide-shopping-{http,summary,manifest}-20261024.json`。独立fixture与显式alias发布不代表正式数据、全量召回或生产容量。历史候选/接收证据保留，新源码以本轮manifest绑定；Day54/G4/P0保持部分完成。
