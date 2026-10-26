# Day53 导购向量候选应用边界

本切片最初入口是Spring应用服务`GuideCandidateService.find(GuideCandidateCriteria)`。后续新增同服务的GuideCandidateRequest应用DTO入口，供rag模块调用而不导入search.domain，并已接到可选guideTurn购物编排，见`guide-shopping-orchestration-contract.md`。它接收明确确认的条件，执行生产Embedding客户端、已发布商品alias纯向量kNN及当前目录复核，不提取或保存长期偏好；最初内部专项和后续HTTP证据分开归档。

## 输入

- `text`：必填，去除首尾空白后最多200字符。
- `categoryId`：可选正数叶分类ID，精确匹配，不把自然语言品类或父分类自动映射为叶分类。
- `budgetMin/budgetMax`：可选非负金额，最多2位小数、最大9999999999.99，最小值不超过最大值，包含边界。
- `scenario`：可选、最多200字符，仅补充Embedding语义，不作为已保证满足的硬条件。
- `specs`：最多10个明确的SKU规格编码/值；编码为1–64位字母、数字、下划线或短横线，值非空、最多128字符，精确匹配，不将自由文本参数自动转成规格条件。
- `excludeBrands`：最多10个明确品牌名，长度1–128字符，精确排除，不自动推断同义词。规格值和品牌名不得带首尾空白；列表去重，输入作不可变副本。
- `onlyInStock`：显式布尔条件，实际有货要求匹配SKU在启用仓库存在正可用库存。

无效条件在构造阶段拒绝，不静默删除硬条件。当前没有模型槽位抽取或别名解析；后续提取器必须先产生这个有界Schema，再调用候选服务。

## 召回与当前事实

读取时只获取已配置索引契约，不创建索引或发布alias。Embedding批次必须恰好包含index=0的一条向量，并符合锁定维度、有限float32及非零约束。kNN固定k=100、numCandidates=300；使用共享有界执行器和配置超时约束Embedding+ES阶段，不持有数据库事务。

ES在top-k之前过滤ON_SALE、精确叶分类、品牌排除和商品库存提示。预算与所有规格位于同一个 `skuSummaries` nested条件中，必须有同一SKU同时满足；不能用低价SKU与另一个SKU的规格拼接命中。服务不调用关键词检索或普通搜索的BM25降级。

ES选中最多100个ID后，通过catalog应用层执行一次受ID集合限定的MySQL查询。再次要求当前商品上架/未删、当前分类启用/未删、已分配品牌有效且未被排除，并要求同一个启用/未删SKU满足预算、规格及可选库存。按该商品符合条件SKU的价格、sort_order、id选择一条；返回的 `matchingPrice` 和 `product.defaultSkuId` 属于同一SKU。最终结果保留向量召回顺序，不读取全目录作关键词扫描或补足丢失候选。本切片卡片cover为空，后续可单独接现有媒体读取能力。

此处精确规格、品牌比较采用二进制字符串语义，与ES keyword一致。目录复核过滤失效候选，不能补召回索引尚未纳入的新商品或新状态；事实只代表该次查询时刻，购买前仍须重新预览与校验。

## 输出与失败

返回 `candidates/candidateCount/indexStale/windowFull/outcome`。`candidateCount`只计本次kNN前100窗口内经当前事实复核仍有效的候选；不是全目录精确数量。`windowFull=true`表示ES窗口达到100，不能解读为目录恰好有100项。没有全目录总数或长期偏好字段。

复核过滤任何候选时 `indexStale=true`。数量超过20时 `NEEDS_NARROWING`，1–20为 `CANDIDATES`，0为 `NO_CANDIDATES_IN_WINDOW`；本服务不生成追问，不保证全目录无结果，也不自动输出Top-3或推荐理由。

Embedding失败/配额或维度异常、ES缺alias/超时/分片失败、执行器饱和、目录数据库故障均抛出安全的 `ProductSearchUnavailableException`。不会作为成功空集合返回，不自动切provider或SQL搜索。中断保持线程中断标志并取消任务；数据库复核使用现有数据源超时，网络阶段超时不表示数据库阶段也具有同一总时限。

## 剩余范围

模型意图/槽位提取、父分类/品牌及规格映射、导购HTTP权限和限流、会话归属、有限追问/reset、Redis短期状态、guideSlots/guideRound消息快照、Top-3与RAG引用解释、前端及正式provider/索引数据均未由本切片验收。Day53是内部候选能力，不据此关闭完整导购或G4/P0 Gate。
