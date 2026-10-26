# Day54 有证据约束的候选适配说明与价格比较（2026-10-26）

## 输出与依据

CANDIDATES可附assessment；旧历史没有该字段仍有效，CLARIFY/SEARCH_FALLBACK不得携带。没有新模型调用，不改变当前向量候选顺序，不使用CF。说明仅处理已通过当前目录同SKU硬条件复核的最多3项展示商品：

- basis=CURRENT_CATALOG_SAME_SKU，constraints记录确认分类、预算上下界、规格数量、排除品牌数量及有货要求；不复制整份规格值/品牌名单或模型输入。每项matchingPrice/defaultSkuId仍来自同一匹配SKU。说明是本轮目录复核时的快照，不保证网络调用期间目录不会变化。
- scenario保留本轮明确场景。scenarioMatches与展示商品同序、同ID，逐项声明AVAILABLE或UNAVAILABLE。AVAILABLE只能复用该商品现有recommendation的专属引用序号；无证据不产生新引用。
- comparisonScope=DISPLAYED_MATCHING_SKUS，priceComparisons按展示顺序生成全部唯一配对，最多3对。relation为LESS/EQUAL/GREATER，difference为两个匹配SKU价格的绝对差，两位金额；同价差额0，其余差额正。不比较未展示候选或索引最低价，不宣称综合排名、性价比/品质或全市场最低价。

## 场景证据规则

知识出处必须先通过既有精确商品归属、当前发布状态、真实chunk/source/version、内容hash、分数及引文子串验证，并在完成事务保存相同citation。新规则进一步只接受引文中具有明确肯定谓词的字面表述：例如“适合通勤使用。”“suitable for commute.”或“recommended for running.”，场景本身按字面转义、须有封闭边界，不能把commuteX或正则通配值当作匹配。

只有场景关键词、头梁/续航等可能相关卖点，均不推断适配。含否定、问题、条件、限定或指令提示的表述保守标记AMBIGUOUS_SOURCE_STATEMENT；正文提示需核对，不把它展示为肯定适配。缺精确商品引用为NO_PRODUCT_EVIDENCE，缺明确肯定表述为NO_EXPLICIT_SCENARIO_STATEMENT，以上均无场景引用序号。资料原文仍可作为引用显示，即使其场景表述含否定；是否适配须看独立状态。

这是一组有界、可复算的来源归因规则，不能判定任意中文蕴含、来源事实真伪或综合场景适配；条件/否定识别可能保守漏掉可用依据。不会由“词面通过”声称正式推荐质量已验收，也不会由来源不足把资料外常识当结论。

## 传输、持久化与历史

assessment进入同一guidePlan、正文及既有完成事务，复用owner/revision/取消屏障、商品资料citation持久化和token→citation→done顺序。结构化约束及金额为服务器计算，正文由固定模板渲染；没有自由模型理由或新的Prompt版本。普通搜索回退仍不携带此assessment。

历史读取保持16KB/depth16及严格字段/类型界限。assessment必须完整声明有含义的primitive字段；缺字段、未知模型结论、额外比较、商品/分类/预算不一致、价格方向/差额不符或场景状态/引用序号与原摘录不符均使该计划UNAVAILABLE，正文与正常引用仍保留。场景状态和全部配对从历史商品价格及摘录再次计算，不查询当前目录/检索/模型；既有RagMessageView仍将商品摘录绑定到实际持久化引用。

## 验收范围

单测覆盖明确表述/否定/疑问/条件/指令/部分匹配/正则、金额比较方向及伪造状态；真实导购HTTP加入当前SQL第二SKU价格110而旧ES仍100、3项两两比较、明确/否定/无证据三类场景、历史回放及篡改差额失效。当前测试以合成知识、目录和本机Chat/Embedding为准。正式provider/资料质量、开放语义比较理由、UI、容量与全角色G4/P0仍独立待验。

## 本次执行

首轮定向22项单测、全量680单测（新增5说明服务＋2历史共7项）与购物链1/历史1/接收4/账本6/SSE12共24集成全部通过，无失败重跑。购物链122应用HTTP（201×13、200×107、409×2），25商品/5知识文档/4持久化引用、31Embedding/13Chat均本地合成。新说明场景含2引用，否定资料无肯定适配序号；价格比较为100/110/100、差额10/0/10；篡改历史差额999后计划UNAVAILABLE，原2引用保留。证据guide-assessment-*20261026.json，1133声明输入/2证据HASHES_MATCH；最终快照含编译后仅Java说明注释调整及并行测试，不冒充所有声明文件逐项执行。
