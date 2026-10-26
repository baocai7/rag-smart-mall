# Day54 实际普通搜索回退契约（2026-10-25）

## 执行路径与硬约束

导购的 SEARCH_FALLBACK 不再只有 ORDINARY_SEARCH 动作。达到轮次上限或追问模板/模型输出不可用时，使用当前消息原样去除首尾空白作为 BM25 查询，最多200字符，不截断、不让模型重写。查询发布的商品读alias前100项，不调用Embedding/Chat；此前正常向量候选或追问模型可能已有调用。

ES只以分类（如已确认）和ON_SALE状态筛选，不用索引的商品最低价/库存先筛选：另一个SKU可能符合预算，索引库存也可能滞后。随后通过既有MySQL findGuideEligible复核当前有效商品/品牌/分类及同一SKU的预算、全部规格、排除品牌、可售库存。最低匹配SKU决定 defaultSkuId 与 matchingPrice，保持BM25顺序，最多展示10项。场景仍是软偏好，普通关键词搜索不做新的场景语义排序。

检索前复核当前目录语义；分类/规格/品牌已失效则 GUIDE_PREFERENCES_STALE，不能放宽条件继续查。ES缺失/部分失败/超时、异常页或SQL不可用不返回空成功，也不在SQL执行无界目录搜索。ES调用沿用共享有界executor及超时，SQL只复核最多100个ID；不新增分页/cursor。

## 返回值

原导购 outcome/reason、向量 candidateCount/queryPerformed/countScope 保留，fallbackAction=ORDINARY_SEARCH；新增独立 ordinarySearch：

- EXECUTED：实际完成BM25和MySQL复核。reason为RESULTS或NO_CANDIDATES_IN_WINDOW；products最多10项，candidateCount为该前100项窗口中符合条件的数量，countScope固定REVALIDATED_BM25_TOP_100_WINDOW。filtered表示MySQL移除了部分召回项，不把正常硬约束过滤冒充索引陈旧；windowFull表示窗口已满/尚有索引命中，未显示数不等于目录总数。durationMs为本次搜索耗时。
- NOT_EXECUTED：UNSUPPORTED_QUERY_LENGTH或UNSUPPORTED_REQUEST_SCOPE。现有productId或未确认constraints不能静默忽略；不截断长查询。无搜索调用，无结果，计数/耗时为0。
- UNAVAILABLE：DEPENDENCY_UNAVAILABLE。已尝试但未完成，不能用计数0解释为真实无商品；结果为空，计数/耗时为0仅占位。未输出异常详情或私有地址。

ordinarySearch.products使用有界商品/同SKU金额类型，不带推荐摘录/引用。所有SEARCH_FALLBACK回答仍以done.status=DEGRADED结束，正文根据以上状态明确显示已搜索/不可执行/暂时不可用；无额外轮次推进、槽位变更或自动重试。

## 归属、持久化和历史

继续使用公开导购消息接收、唯一生成领取、当前owner/revision取消栅栏；搜索后和完成事务内复核当前资格。回答与guidePlan/trace同事务完成后发送token/done，检索在事务外执行。不因回退绕过请求幂等、最大轮次、归属、当前角色或原有限流。

历史只读投影新增可选ordinarySearch，兼容旧的动作型回退记录；严格字段/类型/数量/金额/父分支/原因一致性校验。新对象缺字段、含未知字段、数量不一致或被塞进非回退分支会使该计划UNAVAILABLE，原正文及普通引用保留。历史不重搜、改价或恢复当前状态。

无新增迁移、正式provider/数据集、前端接入及容量验收。结果受关键词召回、索引分类/状态和前100窗口限制，即使空窗口也不能宣称全目录没有匹配商品；现有HTTP状态/来源竞态边界仍适用。自然语言增量确认、综合适配/比较理由及UI仍独立待办，不关闭G4/P0。
