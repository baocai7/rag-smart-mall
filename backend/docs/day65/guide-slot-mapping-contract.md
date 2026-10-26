# Day52 目录映射与确认预览契约

`GuideSlotMappingService.propose(currentMessage)` 是内部应用服务：当前消息经既有 ACTIVE Prompt/hash、ChatClient 和严格提案解析后，再经 `GuideSlotSafetyPolicy` 与 catalog 应用层 `GuideCatalogMappingService` 解析当前业务定义。它不接收模型给出的业务 ID，也不写状态、消息或 trace，不执行搜索或工具。

## 精确映射

- 分类只按名称逐字匹配。递归目录从 ENABLED、未软删的一级根出发，所有祖先必须有效且层级连续，深度最多5；候选必须没有未软删子类。重复有效叶分类名称拒绝，不选第一个。停用子类仍使父类不是叶类。
- 规格必须先确定分类，只查询该分类 `sku_flag=1` 且 ENABLED 的属性。名称或属性 code 均按二进制精确比较，最多读取2个匹配以检测歧义。输出 key 为当前 `attribute_code`，value 为 OPTION 字典中的精确字符串；与现有 SKU 规范化和向量候选条件一致。
- 本切片只接受 OPTION 轴。TEXT/NUMBER/BOOLEAN 不做语义转换或从在售商品猜测取值，返回 `UNCONTROLLED_SPEC`；它们的显式规范化契约仍待后续。选项 JSON 必须为1–200项不重复字符串数组，长度最多32000字符，每项1–128字符；坏定义拒绝。名称与 code 同时指向同一轴会整份拒绝，不能静默覆盖。
- 排除品牌只按当前 ENABLED、未软删品牌名称精确映射，重复有效名称即歧义。大小写、重音、别名、近义词、空格折叠均不自动等价。SQL 使用参数与 `BINARY` 比较，不沿用 MySQL 默认不区分大小写的匹配。
- 输入最多10个规格和10个品牌，定义查询均为有界返回。目录读取在同一只读事务内完成，事务在 Chat 返回后才开始，不在模型调用期间持有目录事务。

任何未知、歧义、冲突或不可控规格使整份预览失效，不保留部分硬条件。数据库读取异常成为 `CATALOG_UNAVAILABLE` 回退决策，不伪装成空目录成功；异常正文不外传。

## 否定与确认边界

品牌引文本身必须是 `不要/排除/不选/避开` 加空白可选及完整品牌值，不能把单纯出现品牌当作排除。移除这些窄形式的排除引文后，全文若仍出现可识别的否定、转折、替换、选择或数量方向标记，则返回 `SEMANTIC_REVIEW_REQUIRED`。例如“不要耳机”“并非不要品牌A”“颜色不是黑色”“耳机或者音箱”“预算至少120元”都不能自动映射为硬条件。

这是保守的词法阻断，可能误拒绝名称，也不能证明未出现其他否定、遗漏或隐含冲突。**全部成功映射仍返回 `REVIEW_REQUIRED`、`requiresConfirmation=true` 和 `proposedSlots`，永不返回已应用状态。** 预算、场景只是先前验证的提案字段，库存开关默认 false，不额外推断偏好。提案包含 Prompt 版本身份，便于后续确认展示。

其他结果为 `SEARCH_FALLBACK` 与固定 reason、空 `proposedSlots`；这是供后续编排使用的决策，本服务不执行普通搜索。既有每日模型 `RateLimitException`/Retry-After 原样抛出。没有确认 HTTP、确认令牌或提交接口；后续接入必须重新核验会话 owner、revision 和当前目录，取得明确确认后再写状态，不能直接把预览接到 `GuideStateService`。

## 验证及下一项

证据见 `evidence/guide-slot-mapping-summary-20261024.json`、`guide-slot-mapping-observations-20261024.json` 和源码绑定 `guide-slot-mapping-manifest-20261024.json`。专项从真实 MySQL ACTIVE Prompt、生产 Chat HTTP 适配器、本地合成回答及 Redis 预算进入实际目录查询，动态改变目录定义后核验结果；没有 mock 业务服务。

该证据不代表导购业务 HTTP、自动语义理解质量、确认提交、多轮追问、`guideSlots/guideRound` 消息 metadata、Top-3/RAG解释、正式 provider 或 UI 验收。下一项优先把显式确认后的槽位与会话 owner/revision 接到有限轮次聊天提交及消息快照，继续保持 G4/P0 未关闭。
