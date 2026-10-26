# Day52 模型槽位提案契约

入口为内部 `GuideSlotExtractionService.extract(currentMessage)`，当前没有新增业务HTTP端点。输入只包含当前消息（去除首尾空白后1–2000字符），不读取会话历史、Redis状态、用户身份或长期偏好。本切片输出带原文引文的提案；分类标签/规格名尚未映射为业务ID/编码，不直接写GuideSlots。

## Prompt与调用门禁

读取 `GUIDE_SLOT_EXTRACTION` 模板的ENABLED/ACTIVE版本，校验内容SHA-256及长度上限12000，返回提案时携带Prompt版本ID/号和固定Schema版本 `GUIDE_SLOT_PROPOSAL_V1`。没有有效版本、模板禁用或hash不符时不调用模型，给出PROMPT_UNAVAILABLE决策；不回退到未审批的内置Prompt。

应用层固定结构/安全约束与ACTIVE模板位于system消息，当前用户消息作为单独user消息内的JSON数据。temperature=0、maxTokens=2048。使用生产ChatClient，其逐次调用预算、配置超时/有限重试继续生效；本服务没有额外重试、工具调用或供应商切换。Prompt查询事务结束后才调用模型。

本切片没有创建或自动激活生产模板，也没有修改Flyway；后续正式配置仍需通过受控模板初始化与现有版本管理流程完成。测试中的模板/版本均为隔离合成夹具。

## 输出Schema与原文约束

模型必须输出一个JSON对象，恰含以下5个字段；未提及时用null或空数组，不能省略字段：

```json
{
  "category": {"value":"耳机","quote":"耳机"},
  "budget": {"min":80,"max":120,"quote":"80到120元"},
  "scenario": {"value":"通勤","quote":"通勤"},
  "specs": [{"name":"颜色","value":"黑色","quote":"颜色黑色"}],
  "excludeBrands": [{"value":"品牌A","quote":"不要品牌A"}]
}
```

category/scenario可为null，否则必须为value/quote；budget可为null，否则恰有min/max/quote，至少一侧非null。specs最多10项name/value/quote，规格名不重复；excludeBrands最多10项value/quote，品牌值不重复。标签/品牌/规格值最长128，场景200，规格名64，quote500；文本非空、无首尾空白及控制字符。输出整体上限12000字符。

每个quote必须逐字出现在当前消息，每个标签/品牌/规格名及值还必须出现在该quote。金额严格为JSON数字或null，复用非负、最多2位小数、上限9999999999.99及min≤max约束；每个非null边界须与quote中的独立阿拉伯十进制金额相等。1200不能支持12或120，独立负数不能支持正数边界；80-120中的连接短横线作为区间分隔处理。quote须有元/人民币/CNY标记，明确美元、日元等外币被拒绝，不转换币种或猜测未出现的边界。

拒绝重复JSON键、未知字段（含categoryId等）、尾随对象/文字、Markdown围栏、非严格类型、缺失字段、超限及不完整finish_reason。任一字段失败则丢弃整个提案，不部分套用。

这些规则证明结构和字面来源，**不能证明语义蕴含**：否定、转折、比较对象、预算范围含义和用户真实意图仍需后续冲突/映射规则与黄金集验证。不能因value/quote均出现就自动把标签当作已确认硬条件。提案没有可直接使用的categoryId或SKU规格编码。

## 返回与回退边界

内部Result为outcome、reason、proposal、promptVersionId/promptVersion及schemaVersion。有效非空提案为PROPOSED；下列情况返回SEARCH_FALLBACK且proposal=null：PROMPT_UNAVAILABLE、MODEL_UNAVAILABLE、MODEL_QUOTA_EXHAUSTED、INCOMPLETE_OUTPUT、INVALID_OUTPUT、NO_EXPLICIT_SLOTS。原因是安全枚举，不复制Prompt、上游原始响应或异常信息。

SEARCH_FALLBACK是调用方需要转普通搜索的决策，当前没有自动执行搜索、HTTP错误映射或前端入口。模型/Prompt不可用的后续HTTP接线仍须保持既有503降级契约；不能把内部回退记录当作已完成普通搜索HTTP验收。每日调用门禁的RateLimitException及Retry-After保持抛出，后续HTTP应继续429，不降为通用模型故障。

## 待接线

自然语言意图识别、分类/品牌/规格映射、否定/冲突消解、当前归属与整体调用限流、明确状态提交及guideSlots/guideRound消息metadata、有限追问/候选/解释、普通搜索入口和正式provider质量仍未完成。无状态或聊天写入，不把这项提案契约等同于完整槽位提取/多轮导购/G4或P0 Gate。
