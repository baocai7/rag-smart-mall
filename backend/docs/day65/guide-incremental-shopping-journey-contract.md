# Day54 增量确认到导购与历史整链（2026-10-26）

## 验证目标

在同一真实游客会话上，经公开guide-proposals MERGE及布尔确认，再走公开chat/stream和messages，确认当前槽位真正影响MySQL同SKU复核与ES候选，而非只验预览DTO。生产服务不mock，目录、SKU、知识及Chat/Embedding内容使用合成数据；库存checkbox由已有显式guide-state PUT设置，V1模型不产生库存开关。

1. 首次MERGE确认分类、预算80–120、场景commute和排除品牌，保留库存checkbox；确认前不应用分类，确认后round仍0。
2. 无规格时实际向量窗口经预算/品牌/库存复核剩22项，生成选题式追问。
3. 预览Color改为black但不确认，下一聊天仍22项；聊天接收推进revision，因此原提案确认409。重新基于当前revision预览并确认，round不额外增加。
4. 新聊天使用black完整槽位，得到3项匹配SKU、价格100及商品专属引用；相同请求回放不增加模型调用。
5. 再MERGE改为blue，保留预算、场景、品牌和库存条件。修改后读取旧黑色结果仍为历史原计划和引用，不重新检索；新聊天为19项当前blue候选，最多展示3项。
6. SQL用户消息的guideSlots快照依次为规格未设置、未设置、black、blue；最终round4，确认不占轮次。

## 边界

沿用GuideShoppingJourneyHttpIT中的真实MySQL、Redis、ES/IK与HTTP Chat/Embedding客户端，继续覆盖既有轮次上限、引用原子回滚、ES故障恢复、Prompt门禁、回退及reset。新增部分只补整链回归，无生产代码或迁移变更，不把一个集成用例中的多个HTTP断言计为多个JUnit用例。

本地模型根据生产约束提示尾部的受审模板选择合成抽取/追问响应，抽取请求必须只含当前message。此检查不是正式模型语义质量、真实生产目录构建、推荐适配/比较理由、前端、容量或G4/P0验收。测试结果与失败记录以独立summary/http/manifest/integrity归档为准。

## 执行记录

11:54–11:55最终GuideShoppingJourneyHttpIT 1/1通过，114应用HTTP（原86＋新增整链28），27Embedding/13Chat均本地合成，其中4次Chat为槽位抽取。25商品/4知识文档/2持久化引用。首轮模拟模型误用完整system文本匹配模板，返回了错误类型响应而失败；仅修测试路由及核对后的SQL快照查询，未改生产服务，失败不计通过。

证据guide-incremental-shopping-*20261026.json，1130声明Java/构建/迁移输入及2证据HASHES_MATCH。该快照包含并行商品媒体新测试，不声明已执行它们；上一切片673单测不重跑、不与本次1IT累计为新测例。
