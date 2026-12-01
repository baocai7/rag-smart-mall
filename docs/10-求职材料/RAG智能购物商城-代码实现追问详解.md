# RAG 智能购物商城：代码实现追问详解

整理日期：2026-11-11。配合 [完整面试问答手册](/Users/ahs/Documents/毕设/docs/10-求职材料/RAG智能购物商城-完整面试问答手册.md) 使用。

这份材料专门回答面试官的下一句：**“你刚讲的是思路，具体 Java、SQL、Redis 代码怎么实现？”**

以下依据当前源码整理，不是新实现方案。标为“简化示意”的片段省略了部分参数、鉴权、校验、日志或构造器，部分辅助函数名用于表达流程，不能直接复制运行。源码节选也要结合完整方法理解。本次只更新文档，没有改业务代码或重新运行测试。

## 先记住：代码层回答要说到什么程度

不需要背整段代码，至少要说明：

1. **入口在哪里：** 哪个 Service 的什么方法接收什么参数。
2. **用什么结构：** Java 对象、Map、Future、Redis String、ZSet 或数据库记录。
3. **关键判断是什么：** 比较哪个版本、哪个状态、哪个数量。
4. **原子性由谁提供：** MySQL 事务、唯一约束、行锁、Redis Lua 或 ES 外部版本。
5. **失败怎么走：** 抛异常、回滚、返回冲突、降级还是记录重试。

例如“我用了幂等”还不够；“订单表对用户和幂等键加唯一索引，事务外捕获 DuplicateKeyException，按同一对字段查回并比较摘要”就已到代码层。

## 快速导航

| 编号 | 代码主题 | 对应主手册 |
| --- | --- | --- |
| C01 | 模型 JSON 解析与原文校验 | Q09—Q13 |
| C02 | 只改预算、保留其他条件 | Q15 |
| C03 | Redis JSON、待确认提案和 Lua 确认 | Q20—Q25 |
| C04 | 追问、展示与回退规则 | Q16—Q17 |
| C05 | Future 并发、共同截止与分阶段降级 | Q47—Q51 |
| C06 | 自写 RRF 融合类 | Q49 |
| C07 | 分块、向量化和证据筛选 | Q30—Q41 |
| C08 | SSE 半途失败后的消息状态 | Q42—Q43 |
| C09 | 同一事务修改商品和写 Outbox | Q55—Q57 |
| C10 | 领取事件、续租与失去处理权 | Q58—Q60、Q63 |
| C11 | ES 外部版本、重复与乱序 | Q61—Q64 |
| C12 | 有限重试和退避 | Q65—Q66 |
| C13 | 订单事务、唯一冲突和摘要 | Q69—Q74 |
| C14 | SKU 分批查询与 Map 取值 | Q80—Q82 |
| C15 | 库存锁定读、跨仓分配和预占 | Q75—Q78 |
| C16 | Redis 日预算与并发许可 | Q109 |

## C01：模型返回 JSON，Java 怎样验证不是编的？

### 面试官会这样追问

“模型给了一个 gpu=RTX4060，但原话没有提到，具体哪段 Java 把它拦掉？”

### 源码入口

- [GuideSlotExtractionService.extract](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/GuideSlotExtractionService.java:38)：调用生成模型并把解析失败转成回退结果。
- [GuideSlotProposalParser.parse](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/GuideSlotProposalParser.java:22)：严格结构和原文校验。
- [GuideSlotSafetyPolicy](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/GuideSlotSafetyPolicy.java)：对否定、转折等风险表达保守处理。

### 实际执行顺序

```text
模型返回 completion
    → 检查 finishReason 是否完整结束
    → Jackson 解析 JsonNode
    → 检查根字段集合、类型、长度和重复项
    → 检查 quote 是否来自当前用户原话
    → 检查 value 是否被 quote 支持
    → 风险表达检查与真实目录映射
    → 通过后才能产生待确认提案
```

### 核心代码如何读

解析器启用了严格重复检测和尾随内容检测，根字段必须恰好是以下集合：

```java
// 源码节选
fields(root, "category", "budget", "scenario", "specs", "excludeBrands");
```

因此根节点擅自加 `gpu` 不是合法扩展字段，会直接失败。正确位置应当是 specs 数组里的规格对象，也仍然要通过校验。

```java
// 将源码压缩后的等价校验思路
String quote = readBoundedText(spec.get("quote"));
String name = readBoundedText(spec.get("name"));
String value = readBoundedText(spec.get("value"));

if (!message.contains(quote)) {
    throw invalidProposal();
}
if (!quote.contains(name) || !quote.contains(value)) {
    throw invalidProposal();
}
if (!seenSpecNames.add(name)) {
    throw invalidProposal();
}
```

这里的 Set 还防止同一规格名重复出现。金额则使用 BigDecimal，检查范围、精度、人民币表达，并从 quote 中提取数字，比较 min、max 是否确实出现。

### 校验失败后具体怎样返回

```java
// GuideSlotExtractionService 中的关键分支节选
try {
    var proposal = parser.parse(completion.text(), message);
    return proposal.empty()
        ? fallback("NO_EXPLICIT_SLOTS", prompt)
        : new Result("PROPOSED", null, proposal,
            prompt.id(), prompt.version(), "GUIDE_SLOT_PROPOSAL_V1");
} catch (IllegalArgumentException ex) {
    return fallback("INVALID_OUTPUT", prompt);
}
```

fallback 结果的 outcome 是 SEARCH_FALLBACK。这时没有可确认提案，也不会把本次编造条件写成生效偏好。提案接口返回回退决策，不等于已经执行普通搜索。

### 可以口述的代码层答案

我用 Jackson 把模型结果解析成树，先限制根字段和子字段，检查重复、类型和长度。每个条件要求提供 quote，quote 必须是本轮原话的子串，规格名和值也必须出现在引用里。检查失败抛出解析异常，外层转换成 INVALID_OUTPUT 回退，不生成生效条件。文字匹配不能完整判断语义，所以还有风险规则和用户确认。

### 再追问时别答错

- “字段在原话里”不等于“用户肯定想要它”。“不要黑色”仍需风险处理。
- 这里不是调用一个现成的“幻觉检测 API”。
- 当前规则偏严格，可能拒绝部分合理输入；不要说它能识别所有编造和否定句。

## C02：用户只修改预算，怎样只覆盖这一项？

### 源码入口

- [GuideProposalService.preview](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/GuideProposalService.java:24)：区分 MERGE 与 REPLACE。
- [GuideSlotIncrementalMappingService.propose](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/GuideSlotIncrementalMappingService.java:24)：读取既有条件后做增量合并。

### 先理解三份数据

```text
confirmed：耳机、通勤、预算上限 500
delta：本次明确提取的预算上限 300
merged：耳机、通勤、预算上限 300
```

### 关键代码

```java
// 合并规则的简化示意，金额对象均为 BigDecimal
BigDecimal nextMin = deltaBudget == null || deltaBudget.min() == null
    ? confirmed.budgetMin() : deltaBudget.min();
BigDecimal nextMax = deltaBudget == null || deltaBudget.max() == null
    ? confirmed.budgetMax() : deltaBudget.max();

String nextScenario = delta.scenario() == null
    ? confirmed.scenario() : delta.scenario().value();

Map<String, String> nextSpecs = new LinkedHashMap<>(confirmed.specs());
nextSpecs.putAll(mapped.specs());
```

规格同名 key 被新值覆盖，其他 key 保留。排除品牌当前按集合合并，明确清除条件另有显式编辑逻辑，不是用任意 null 自动清空。

合并后会重新构造 GuideSlots，检查金额上下限是否冲突；还会核对整个合并状态是否能对应当前目录。比如改了类目，但旧规格在新类目无效，不能悄悄保留错误条件。

### 可以口述的代码层答案

接口有 MERGE 和 REPLACE 两种模式。MERGE 先拿当前已确认的 GuideSlots，把这次输入解析成 delta，逐字段合并：有明确新值才替换，没有则沿用旧值；规格 Map 用新条目覆盖同名条目。合并后再检查金额范围和完整目录映射，先返回待确认提案，不直接改生效状态。

### 必须补充的边界

默认模式是 REPLACE，只有明确选择 MERGE 才按增量走。对于预算更新，当前优先支持“预算上限改成 300 元”这类明确赋值，不能声称含糊的“改成三百”一定能区分上下限。

## C03：JSON 如何存 Redis？用户确认又怎么原子生效？

### 源码入口

- [RedisGuideStateStore](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/infrastructure/RedisGuideStateStore.java:50)：状态序列化、读取与版本控制。
- [RedisGuideProposalStore.apply](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/infrastructure/RedisGuideProposalStore.java:92)：原子更新状态及提案。
- [GuideProposalTransactionService.confirm](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/GuideProposalTransactionService.java:110)：归属、显式确认、revision 和目录检查。

### 实际对象和职责

| 对象或工具 | 职责 |
| --- | --- |
| GuideSlots | 已映射的类目、预算、用途、规格等条件 |
| GuideStateSnapshot | revision、轮次、GuideSlots 和初始化标记 |
| GuideProposal | 提案 token、基于的 revision、建议条件、目录指纹、确认结果等 |
| ObjectMapper | Java 对象与 JSON 字符串转换 |
| StringRedisTemplate | Spring 提供的 Redis 操作类 |
| DefaultRedisScript | 封装要在 Redis 执行的 Lua 及返回类型 |

key 由会话 ID 和归属摘要组成，归属区分登录用户与访客。状态 key 和提案 key 不同。读写前还会验证会话访问权限，不能只凭 key 难猜防越权。

### 确认入口先检查什么

```java
// 压缩后的确认逻辑，省略会话归属锁、鉴权及异常转换
GuideProposal proposal = proposals.read(session.id(), owner, proposalToken);
GuideStateSnapshot current = states.read(session.id(), owner);

if (!expectedRevision.equals(proposal.expectedRevision())) {
    throw conflict();
}
if (proposal.appliedState() != null) {
    if (!proposal.appliedState().equals(current)) throw conflict();
    return current;
}
if (!expectedRevision.equals(current.revision())) throw conflict();
if (!proposal.catalogFingerprint().equals(currentCatalogFingerprint(proposal.slots()))) {
    throw conflict();
}
return proposals.apply(session.id(), owner, proposal, current, ttl);
```

重复确认不是再生成一份偏好：提案已经应用且与当前状态一致时，返回已有状态；如果后来状态已经变化，则不能拿旧确认结果覆盖。

### 为什么 Java 比较后，Lua 还要比较一次

Java 检查与 Redis 写入之间可能发生并发变化，因此 Redis 脚本在真正写时再次检查。核心片段如下，省略了解码容错等完整检查：

```lua
-- KEYS[1] 是生效状态，KEYS[2] 是待确认提案
local proposal = redis.call('GET', KEYS[2])
if not proposal or proposal ~= ARGV[2] then return 0 end
local remaining = redis.call('PTTL', KEYS[2])
if remaining <= 0 then return -1 end

local raw = redis.call('GET', KEYS[1])
if not raw then return 0 end
local state = cjson.decode(raw)
if state.revision ~= ARGV[1] then return 0 end

redis.call('SET', KEYS[1], ARGV[3], 'PX', ARGV[5])
redis.call('SET', KEYS[2], ARGV[4], 'PX', remaining)
return 1
```

参数含义：

| 参数 | Java 传入什么 |
| --- | --- |
| ARGV[1] | 本次基于的旧 revision |
| ARGV[2] | 待确认提案当前的完整 JSON |
| ARGV[3] | 带新 UUID revision 的生效状态 JSON |
| ARGV[4] | 已记录 appliedState 的消费后提案 JSON |
| ARGV[5] | 新状态 TTL 的毫秒值 |

Java 用 redis.execute 调用脚本：结果 1 表示应用成功，0 转成 STATE_CONFLICT，其他异常情况按依赖不可用处理。实际脚本还检查状态 TTL 和 JSON 格式。

### 可以口述的代码层答案

后端不是直接把模型原始 JSON 当状态用，而是校验并映射成提案对象，序列化后存 Redis。确认接口检查会话归属、token、旧 revision 和目录指纹，再执行 Lua；脚本再次比较提案和状态，匹配才一起写新状态和已消费提案。这样两个页面都基于旧状态提交时，最多一个能生效，另一个得到冲突。

### 重要边界

- 该原子性覆盖 Redis 脚本中的更新，不是 MySQL 与 Redis 的分布式事务。
- 当前提案会同时使用两个 key，部署针对单机 Redis；迁移 Cluster 需要同槽设计。
- 新状态 revision 是新 UUID；“版本”不一定是从 1、2、3 递增的数字。
- 初始化提案时可能建立轮次为零的空基础状态，不等于用户未确认的条件已经生效。

## C04：继续追问还是展示商品，在哪个 if 判断？

### 源码入口

- [GuideTurnPlanningService.plan](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/GuideTurnPlanningService.java:24)。
- [GuideCandidateService.find](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/GuideCandidateService.java:58)。

### 按源码顺序压缩成伪代码

```java
// 决策顺序示意，函数名做了简化
if (missingCategory) {
    return askOrStop(CATEGORY);
}
checkCurrentCatalogFingerprint();
if (unsupportedMessageLength) {
    return searchFallback();
}

CandidateResult result = findCandidates(confirmedSlots);
if (result.candidateCount() == 0) {
    return askOrStop(CONSTRAINTS);
}
if (missingBudget || missingScenario) {
    return askOrStop(missingTopics);
}
if (result.candidateCount() > 20 || result.windowFull()) {
    return askOrStop(narrowingTopics);
}
return showAtMostThreeProducts(result.candidates());
```

askOrStop 的关键判断就是轮次是否达到配置上限；未到则 CLARIFY，到达则 SEARCH_FALLBACK。它只在“仍需追问”的分支触发，因此达到上限但已有合适结果时，仍然可以展示。

### 候选怎么复核

导购当前先调用 Embedding，再做 ES 带条件的向量查询，拿到最多一百个候选。后端把 ID 列表传给 cards.findGuideEligible，带上类目、预算、规格、排除品牌和库存要求；结果按商品 ID 建 Map，再遍历原 ES 命中列表，把仍符合条件的卡片加回结果，保留召回顺序。

### 可以口述的代码层答案

我在规划服务中显式写了决策分支，先检查缺失条件，再查候选，零候选就问条件，缺预算和用途就补问，候选过多就收窄；需要问时再检查轮次上限。展示结果前会批量回查 MySQL，并按 ES 原顺序重建有效卡片列表，不让模型自己决定绕过预算展示商品。

**注意：** 这条导购候选入口不是两路 RRF；不要把普通商品混合搜索的实现硬套进来。

## C05：双路并行和共享四秒，代码怎么落地？

### 源码入口

- [KnowledgeHybridSearchService.search](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/KnowledgeHybridSearchService.java:62)。
- [ProductSearchExecutionConfiguration](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/infrastructure/ProductSearchExecutionConfiguration.java)。

### 第一层：先提交，再取结果

```java
// 简化示意
long started = System.nanoTime();
long deadline = started + timeout.toNanos();

Future<KeywordResult> keyword = executor.submit(() -> searchKeywordInEs());
Future<SemanticResult> semantic = executor.submit(() -> {
    EmbeddingVector vector = embedQuestion();
    return searchVectorInEs(vector);
});

KeywordResult first = await(keyword, deadline);
SemanticResult second = await(semantic, deadline);
```

不能写成提交关键词后立刻阻塞取完，再提交向量任务，那样这两段没有并行起来。固定线程池只负责提供执行资源，代码里的提交顺序和等待顺序同样重要。

### 第二层：每次只等待剩余预算

```java
// 源码关键逻辑
private <T> T await(Future<T> future, long deadline)
        throws ExecutionException, InterruptedException, TimeoutException {
    long remaining = deadline - System.nanoTime();
    if (remaining <= 0) {
        throw new TimeoutException();
    }
    return future.get(remaining, TimeUnit.NANOSECONDS);
}
```

关键词第三秒返回，第二次等待只剩约一秒；第二路早已完成则直接取到结果。这里使用单调时间计算经过时长，避免系统时钟校正影响时间预算。

### 第三层：用阶段标记区分降级和失败

源码语义任务有 EMBEDDING、VECTOR_SEARCH、TIMED_OUT 状态，保存在 AtomicReference。

```java
// 超时分支的简化示意
try {
    semanticResult = await(semantic, deadline);
} catch (TimeoutException ex) {
    if (!stage.compareAndSet(EMBEDDING, TIMED_OUT)) {
        throw ex;  // 已进入向量 ES 查询等情况，不按 Embedding 失败降级
    }
    semantic.cancel(true);
    semanticResult = embeddingUnavailable();
}
```

向量任务完成 Embedding 后，也要尝试把 EMBEDDING 改成 VECTOR_SEARCH。主线程若已把它改为 TIMED_OUT，后台就不能再进入 ES 查询阶段。这比只看一个普通布尔值更能处理并发交错。

Embedding 调用本身抛异常、返回维度不匹配等，也会返回具体降级原因。进入向量 ES 后的失败、关键词 ES 失败则按检索不可用处理。

### 第四层：finally 收尾

```java
finally {
    if (keyword != null) keyword.cancel(true);
    if (semantic != null) semantic.cancel(true);
}
```

InterruptedException 分支会恢复线程中断标记；任务执行前后复制并恢复 MDC，避免线程池复用时日志上下文串到其他请求。

### 可以口述的代码层答案

我用有界 ThreadPoolExecutor，两个 Callable 先提交得到 Future，再用同一 deadline 取结果，await 每次计算剩余时间。语义任务用 AtomicReference 记录还在 Embedding 还是已进入 ES，超时用 CAS 判断能否按 Embedding 不可用降级，最后取消未完成任务。取消只是尝试中断，不能保证远程请求立即终止。

## C06：RRF 不用现成库，怎样用 Map 写出来？

### 源码入口

[HybridSearchRanker.fuse](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/domain/HybridSearchRanker.java:17)。

### 面试足够用的简化实现

```java
Map<String, Double> scores = new HashMap<>();
addScores(scores, bm25Hits, 60);
addScores(scores, vectorHits, 60);

List<Map.Entry<String, Double>> ranked = scores.entrySet().stream()
    .sorted(Comparator
        .<Map.Entry<String, Double>>comparingDouble(Map.Entry::getValue)
        .reversed()
        .thenComparing(Map.Entry::getKey))
    .limit(limit)
    .toList();

// 辅助函数简化示意
void addScores(Map<String, Double> scores, List<RankedHit> hits, int k) {
    for (int i = 0; i < hits.size(); i++) {
        String chunkId = hits.get(i).documentId();
        double contribution = 1.0 / (k + i + 1);
        scores.merge(chunkId, contribution, Double::sum);
    }
}
```

真实代码还记录每条贡献来自哪一路、原始分数和名次，便于追踪；校验单路结果不能出现重复 ID，避免同一分块在一路里重复加分。

### 可以口述的代码层答案

融合时在一个局部 Map 中按分块 ID 聚合，遍历关键词和向量的有序列表，每一项按 1 除以 k 加排名累加。k 默认六十，排名从一开始。最后总分倒序，同分按 ID 稳定排序，再截取 limit。原始 BM25 和向量分数只保留追踪，不直接相加。

### 常见继续追问

- **Map 要 ConcurrentHashMap 吗？** 当前两个检索任务返回各自结果，融合在主流程顺序执行，局部 HashMap 就可以。
- **算法开销？** 两路累加约 O(n+m)，对去重后的 U 个结果排序约 O(U log U)，Map 空间约 O(U)。当前候选量有边界。
- **RRF 分数能代表回答可信度吗？** 不能，生成前还有独立的证据门槛。

## C07：分块、向量写入与证据校验，代码怎么串？

### 源码入口

- [KnowledgeChunkingService.chunk](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/knowledge/application/KnowledgeChunkingService.java:24)。
- [KnowledgeEmbeddingWorkerService](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/knowledge/application/KnowledgeEmbeddingWorkerService.java)。
- [KnowledgeHybridEvidenceService](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/KnowledgeHybridEvidenceService.java)。
- [KnowledgeEvidenceService.evaluate](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/KnowledgeEvidenceService.java:30)。
- [RagKnowledgeRetrievalAdapter](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/RagKnowledgeRetrievalAdapter.java)。

### 分块怎样循环

```java
// 简化示意
for (ParsedPage page : document.pages()) {
    String text = normalize(page.text());
    int start = 0;
    while (start < text.length()) {
        int end = Math.min(start + 3200, text.length());
        end = chooseNearbySpaceIfSuitable(text, start, end);
        String content = text.substring(start, end).strip();
        addChunk(chunkNo++, page.pageNumber(), content, sha256(content));
        if (end >= text.length()) break;
        start = nextWordBoundary(text, Math.max(start + 1, end - 480));
    }
}
```

实际代码跳过空页和空块；start + 1 保证循环能前进。不是用“切一块就删原文本”的方式，也不是全篇不区分页码地随意截取。页内重叠，不承诺跨页自动重叠。

### 向量写入时要把结果配回哪一块

向量化 worker 把分块按批提交，检查返回数量、结果 index、向量维度等约束，然后将对应分块文本、向量和元数据写入 ES。不是只按返回顺序随便把向量塞到任意块；模型不保存这些知识，持久索引在 ES。

### 证据筛选怎样编码

先按 RRF 结果建立有限窗口，再做门槛。当前默认窗口五个，不是无限向后找直到拼够证据。

```java
// 与当前证据策略对应的简化示意
List<Candidate> window = rrfOrdered.stream().limit(maxChunks).toList();
List<Candidate> eligible = window.stream()
    .filter(Candidate::activeAndVerified)
    .filter(c -> c.score() >= minimumScore)
    .filter(Candidate::locatable)
    .toList();

if (eligible.size() >= minimumEvidence) {
    return allow(boundedQuotes(eligible));
}
return window.stream().anyMatch(Candidate::activeAndVerified)
    ? clarify() : refuse();
```

当前最少一条合格证据，门槛默认 0.72。证据分数来自语义一路对应分块：把 ES 余弦原始分数换算为 `max(0, 2 × rawScore - 1)`；没有语义命中的分块分数为零。RRF 分数不拿来和 0.72 比。

后续适配层还会回查 MySQL 的来源、版本、分块和内容哈希等登记信息，再构造可用于回答的候选。元数据不一致属于异常，不能简单视为“分数低但还能生成”。

### 可以口述的代码层答案

入库时循环每页文本，按固定长度推进窗口，保留重叠并记录页码与哈希，再按批向量化，检查数量和维度后写 ES。问答时先融合检索，再在有限窗口里检查语义分数和原文定位条件，随后核对数据库登记和商品归属；都通过才把证据交给生成模型。

## C08：模型先输出两段，再抛异常，具体怎样收尾？

### 源码入口

[RagChatOrchestrationService](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/RagChatOrchestrationService.java:111)。

### 正常路径和失败路径

```java
// 简化示意
StringBuilder answer = new StringBuilder();
try {
    chat.stream(request, delta -> {
        checkCancelled();
        answer.append(delta.text());
        sendToken(nextSequence(), delta.text());
    });
    completeAnswerAndCitations(answer.toString());
    sendCitations();
    sendDone();
} catch (CancellationException ex) {
    transitionFromStreamingToCancelled();
    throw ex;
} catch (RuntimeException ex) {
    transitionFromStreamingToFailed(sanitizedError(ex));
    if (!bridge.isClosed()) {
        sendTerminalError(isRetryable(ex));
    }
}
```

源码的失败收尾通过 `transitionAssistantMessage` 从 STREAMING 尝试转到 FAILED，避免把已经正常结束的消息无条件覆盖成失败；连接还开着才尝试发送 ERROR，不发送 DONE。普通依赖异常可以标记可重试，日预算或 provider 额度耗尽不会简单提示立即重试。

### 可以口述的代码层答案

流式回调里每次收到 delta 就累积文本并发送带递增序号的 TOKEN。正常结束才持久化完整回答和引用，再发完成事件。上游抛 RuntimeException 则进入统一失败分支，把助手消息从 STREAMING 标成 FAILED，连接还可写就发送 ERROR，让前端知道这不是完整成功答案。取消和额度异常会单独区分。

**边界：** 已经看到的半截内容不会神奇消失；短期 SSE 回放也不等于自动接着生成。网络已断或数据库也故障时，不能保证每个收尾动作都成功。

## C09：商品更新和 Outbox，如何确实进入同一个事务？

### 源码入口

[ProductStatusService.change](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/catalog/application/ProductStatusService.java:67)。这是当前明确可核对的商品状态变更实例；其他修改入口也要按对应实现核对，不能仅凭一个注解推定全项目所有操作完全相同。

### 关键操作顺序

```java
// 根据状态变更源码压缩的示意，省略鉴权、审计和上架就绪检查
@Transactional(
    propagation = Propagation.REQUIRES_NEW,
    isolation = Isolation.READ_COMMITTED,
    timeout = 10)
public ProductStatusChangeResult change(long productId, Command command) {
    LockedProduct current = repository.findForUpdate(productId).orElseThrow();
    if (current.version() != command.expectedVersion()) throw conflict();

    long nextVersion = current.version() + 1;
    boolean changed = repository.updateStatus(
        productId, command.targetStatus(), current.version(), actor, now);
    if (!changed) throw conflict();

    repository.appendOutbox(new ProductOutboxEvent(
        eventId, productId, nextVersion, eventType, payload, now));
    return changedResult(nextVersion);
}
```

### 事务为什么能一起回滚

调用经过 Spring 事务代理，Repository 使用同一事务资源执行商品 UPDATE 和事件 INSERT。如果 UPDATE 影响行数不符合预期，或者 INSERT 失败，异常向外传播，事务不提交，商品和事件都回滚。

事务里没有远程写 ES。它能保证“商品改了，就有可靠待办”，不能保证 ES 与这次数据库提交同时生效。

### 可以口述的代码层答案

商品变更服务是一个经代理调用的事务方法，先锁定读取当前商品并检查 expectedVersion，再更新状态和递增版本，接着用同一个 Repository 事务插入带商品和版本的 Outbox 事件。两条写操作任何一步失败就一起回滚，提交之后由独立后台扫描事件。

### 可能继续问：把 appendOutbox 换成异步线程行不行？

不能直接替换成异步执行还声称原子提交。新线程不会自然加入当前 JDBC 事务，可能发生商品提交但事件没有写入。异步发生在可靠事件已经入库之后。

## C10：领取、续租和过期接管，SQL 怎样写？

### 源码入口

- [ProductOutboxLeaseService.claim](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/ProductOutboxLeaseService.java:23)。
- [JdbcProductOutboxRepository](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/infrastructure/JdbcProductOutboxRepository.java)。
- [ProductOutboxJobExecutor](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/ProductOutboxJobExecutor.java)。

### 第一步：短事务扫描可以处理的事件

```sql
-- 关键查询简化示意，实际还限定 PRODUCT 和支持的事件类型
SELECT id, aggregate_id, aggregate_version, status, retry_count
FROM ops_outbox_event
WHERE status = 'NEW'
   OR (status = 'RETRY_WAIT' AND next_attempt_at <= ?)
   OR (status = 'PROCESSING' AND lease_until <= ?)
ORDER BY id
LIMIT ?
FOR UPDATE SKIP LOCKED;
```

实际源码还处理 PROCESSING 且 lease_until 为空的异常情况。选中记录后，创建或复用配套索引任务，生成新的 lease_token，并更新：

```text
事件 status = PROCESSING
任务 status = RUNNING
lease_owner = 当前 worker
lease_token = 本次领取新生成的 UUID
lease_until = 当前时间 + 60 秒
heartbeat_at = 当前时间
```

这些更新在同一短事务内完成。提交后数据库行锁释放，后续远程处理靠租约登记表示占用，而不是一直持有 FOR UPDATE。

### 第二步：心跳不是无条件延长

续租前，owns 查询会检查事件与任务是否匹配，并锁定相关行：

```sql
-- 展示主要资格条件，省略关联字段完整校验
WHERE event.status = 'PROCESSING'
  AND event.lease_owner = ?
  AND event.lease_token = ?
  AND event.lease_until > ?
  AND event.retry_count = ?
  AND job.status = 'RUNNING'
FOR UPDATE;
```

资格仍有效，才把事件和任务的 lease_until 都延长。已经过期、被新 worker 接手或凭证改变的旧任务不能直接续回去。

### 第三步：Java 定期心跳

```java
// ProductOutboxJobExecutor 的流程简化示意
ScheduledFuture<?> heartbeat = scheduler.scheduleWithFixedDelay(
    monitor::tick,
    heartbeatIntervalMs,
    heartbeatIntervalMs,
    TimeUnit.MILLISECONDS);
try {
    monitor.check();
    worker.process(claim, workerId, monitor::check);
} finally {
    monitor.close();
    heartbeat.cancel(false);
}
```

默认心跳间隔二十秒；监控器还有最大运行时间。续租失败会标记失去处理权并尝试中断工作线程。每个关键处理阶段也调用 check，避免失去租约后仍继续确认。

### 可以口述的代码层答案

领取服务先开短事务，SELECT FOR UPDATE SKIP LOCKED 找可执行事件，设置处理中、worker、随机领取凭证和截止时间后提交。执行器在事务外调用 worker，并定期续租。续租和确认都要比较 owner、token、状态和有效期，服务宕机后心跳停止，租约到期才能接管。旧线程可能没立刻停，所以 ES 还需要版本保护。

## C11：ES 外部版本到底怎样挡住重复和旧写入？

### 源码入口

- [ProductOutboxWorkerService.process](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/ProductOutboxWorkerService.java:35)：重新读当前商品。
- [ElasticsearchProductIndexStore](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/infrastructure/ElasticsearchProductIndexStore.java:50)：带版本写入及核验。
- [ProductOutboxCompletionService.confirm](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/ProductOutboxCompletionService.java)：确认处理权后落任务完成状态。

### 第一步：不直接重放旧 payload

worker 用商品 ID 重新读取 catalog.snapshot，取得当前状态与版本，并检查版本不能低于事件要求的版本。因此旧下架事件晚执行时，可以投影当前重新上架的状态，而不是机械执行历史“删除”。

### 第二步：ES 写入使用严格外部版本

```java
// 源码节选
client.index(request -> request
    .index(contract.physicalIndexName())
    .id(productId)
    .version(targetVersion + 1)
    .versionType(VersionType.External)
    .refresh(Refresh.WaitFor)
    .document(payload));
```

商品 ID 固定，同一个商品更新同一份文档。targetVersion 是从 MySQL 当前快照取得的版本；加一是因为数据库初始版本允许为零，而 ES 外部版本需要为正。严格 External 不接受相同或更低版本。

### 第三步：冲突不等于全部成功

代码捕获可识别的版本冲突后，再 GET 当前 ES 文档核验；即使本次写请求成功，也会读回校验。

| 当前 ES 状态 | 代码结论 |
| --- | --- |
| ES 版本更高 | STALE，本次是旧写入，保留新数据 |
| 版本相同，业务内容等价 | 本次新写为 APPLIED；冲突后核实的重放为 REPLAYED |
| 版本相同，内容不同 | 异常，不能认定重放成功 |
| 文档缺失或读回失败 | 异常，不能确认任务完成 |

### 第四步：下架用墓碑，而不是简单物理删除

当前 delete 方法写入同 ID、带版本的 OFF_SALE 文档。这样保留了新版本，后续迟到的旧上架事件无法复活旧数据。搜索排除下架状态即可。

### 第五步：确认完成再检查租约

completion.confirm 在短事务中调用 lockOwnedClaim 验证本次领取资格。非 STALE 时按真实写入版本确认商品投影，再将事件置为 PUBLISHED、任务置为 SUCCEEDED。STALE 不会凭空把 ES 更高版本当成当前任务已经精确确认的商品版本。

### 可以口述的代码层答案

worker 重新读 MySQL 商品快照，写 ES 使用固定商品 ID、数据库版本加一和严格 External 类型。遇到冲突再读 ES，比版本和业务内容：同版本同内容算重放成功，ES 更高版本就跳过旧写，同版本不同内容报错。确认 Outbox 时还要校验领取凭证和租约，所以不能把“远程写完”直接当“有权改任务状态”。

## C12：失败次数、下次执行时间怎么更新？

### 源码入口

- [ProductOutboxLeaseService.fail](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/ProductOutboxLeaseService.java:42)。
- [JdbcProductOutboxRepository.fail](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/search/infrastructure/JdbcProductOutboxRepository.java)。

### 退避计算

```java
// 源码中的等待时长表达式
long delaySeconds = Math.min(900, 30L << Math.min(claim.retryCount(), 5));
LocalDateTime nextAttemptAt = now.plusSeconds(delaySeconds);
```

初始 retryCount 为零时约三十秒，随后六十秒、一百二十秒，表达式还设了等待上限。它不是让工作线程 sleep 三十秒，而是把下次时间写入数据库，之后扫描到点再领。

### 状态分支

```java
// Repository 处理逻辑简化示意
if (!owns(claim, workerId, now)) {
    return false;
}
int maxRetry = loadJobMaxRetry(claim.jobId());
if (!failure.retryable() || claim.retryCount() >= maxRetry) {
    markEventDeadAndJobFailed(...);
} else {
    markRetryWait(...);
    incrementRetryCount(...);
    setNextAttemptAt(...);
    clearLeaseOwnerTokenAndExpiry(...);
}
```

### 可以口述的代码层答案

失败先验证这次领取还属于自己，再看错误是否可重试以及次数是否达到任务上限。允许重试就把事件和任务一起改为 RETRY_WAIT，增加次数，写下次执行时间并清理租约；不可重试或次数耗尽就终止。当前 maxRetry 在领取创建任务时固定传三，不是后台可配置，任务表会保存这个上限。

**注意：** 租约过期重新领取也会消耗重试预算；重试失败状态更新本身若没成功，可能只能等租约过期后恢复，不能说记录一定写成。

## C13：订单幂等从接口到 Java 异常处理，完整怎样写？

### 源码入口

[OrderCreateService.create](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/trade/application/OrderCreateService.java:90)。

### 第一步：把“同一次请求”定义清楚

数据库唯一范围是 `(user_id, idempotency_key)`。当前用户以后端认证为准，不接受用户随意换 ID。相同键还要比较 request_hash，才能区分真正重试与同键换参数。

request_hash 的真实构造逻辑：

```java
// 源码关键逻辑，省略异常转换
Map<String, String> canonical = new TreeMap<>();
canonical.put("addressId", Long.toUnsignedString(addressId));
canonical.put("previewToken", previewToken);
if (normalizedRemark != null) {
    canonical.put("remark", normalizedRemark);
}
byte[] requestHash = sha256(objectMapper.writeValueAsBytes(canonical));
```

TreeMap 固定字段排序，备注先规范化。摘要比较的是服务端定义的业务参数，不是客户端自报价格。换购物内容会对应另一份服务端预览，预览凭证改变，摘要也不同。

### 第二步：事务外先查已有订单

查到了就检查当前权限并调用 replayOrConflict。只有摘要一致，才返回原单并标记重放，不是发现键存在就无条件返回。

```java
// 对应源码的关键判断
if (!Arrays.equals(existing.requestHash(), requestHash)) {
    throw conflict("Idempotency-Key was reused with a different request payload.");
}
return new OrderCreateResult(existing, true);
```

### 第三步：事务边界明确

```java
// OrderCreateService 构造器中的配置节选
this.transactionTemplate = new TransactionTemplate(transactionManager);
this.transactionTemplate.setPropagationBehavior(
    TransactionDefinition.PROPAGATION_REQUIRES_NEW);
this.transactionTemplate.setIsolationLevel(
    TransactionDefinition.ISOLATION_READ_COMMITTED);
this.transactionTemplate.setTimeout(10);
```

完整事务内部顺序大致是：

```text
检查并锁定当前用户与地址
    → 比对地址版本
    → 批量读取 SKU 并校验价格、状态、归属
    → 插入订单主表
    → 锁定库存行并预占，写库存流水
    → 写明细、地址快照和状态日志
    → 写 ORDER Outbox
    → 清理本次购物车行
    → 注册提交后的预览清理
```

### 第四步：唯一冲突一定要在事务外接

```java
// 基于真实 create 方法压缩，省略鉴权、预览和辅助锁代码
try {
    PlacedOrder created = transactionTemplate.execute(status -> placeOrder(
        actor, key, previewToken, addressId, remark, snapshot, requestHash));
    return new OrderCreateResult(created, false);
} catch (DuplicateKeyException ex) {
    recheck(actor);
    PlacedOrder existing = repository.findByUserAndIdempotencyKey(actor, key)
        .orElseThrow(() -> ex);
    return replayOrConflict(existing, requestHash);
}
```

这里 catch 位于 execute 外，所以失败尝试已经结束、回滚。查回的是另一个请求成功提交的订单。如果查不到，就继续抛原异常，不能把其他唯一约束冲突也当成幂等成功。

### 第五步：Redis 预览在提交后清理

实际使用 TransactionSynchronization 的 afterCommit 回调删除预览，删除异常记录后不撤销已提交订单。后续重试优先查询已有订单，所以不必依赖预览仍然存在才能重放。

### 可以口述的代码层答案

先按认证用户和幂等键查询，命中后比较保存的 SHA-256 请求摘要。未命中则校验预览，用 TransactionTemplate 开新事务执行建单，表上联合唯一索引最终兜底。DuplicateKeyException 在 execute 外捕获，确保本次回滚后再按同一对字段查回；摘要相同返回原订单，不同返回冲突，查不到则保留异常。订单提交后才清理 Redis 预览。

### 再追问时要守住的边界

- 前端防重复点击与 Redis 辅助锁只是减少竞争，正确性不依赖它们。
- 当前 Redis 辅助锁不是这套逻辑的最终互斥证明，不要声称它已提供完整的持有者凭证保护。
- 用户行锁等也可能让请求先等待，不是每个重复请求都会走一次唯一冲突。
- 隔离级别和本地事务不会自动返回另一笔订单，查回必须由 Java 显式完成。

## C14：五百个 SKU 一批，具体 SQL 与 Map 怎么写？

### 源码入口

- [JdbcOrderRepository.findSkuSellableFacts](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/trade/infrastructure/JdbcOrderRepository.java:168)。
- [OrderCreateService](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/trade/application/OrderCreateService.java:190)：按 ID 建 Map 并校验原明细。

### 第一段：去重、排序、分批

```java
// 与 Repository 实际结构一致的简化片段
List<Long> distinctIds = skuIds.stream().distinct().sorted().toList();
List<SkuSellableFacts> all = new ArrayList<>();
for (int start = 0; start < distinctIds.size(); start += 500) {
    List<Long> batch = distinctIds.subList(
        start, Math.min(start + 500, distinctIds.size()));
    all.addAll(findSkuFactsBatch(batch));
}
```

有二十个就查二十个，不会为了凑五百补空 ID。没有 ID 时循环不会执行。正常购物车通常已经按 SKU 合并数量，去重是防御，主要提速来自批量减少往返。

### 第二段：生成占位符，不直接拼用户值

```java
// 简化示意，实际查询还关联商品、分类、有效仓库及快照字段
String placeholders = batch.stream()
    .map(ignored -> "?")
    .collect(Collectors.joining(", "));
String sql = "SELECT id, product_id, sale_price, status FROM mall_sku "
    + "WHERE id IN (" + placeholders + ")";

List<SkuSellableFacts> rows = jdbcTemplate.query(sql, rowMapper, batch.toArray());
```

拼的是受控数量的问号，ID 通过 JDBC 参数绑定。不是把前端字符串原样放进 SQL。

### 第三段：按 SKU ID 建 Map

```java
Map<Long, SkuSellableFacts> factsBySku = new LinkedHashMap<>();
for (SkuSellableFacts facts : repository.findSkuSellableFacts(skuIds)) {
    factsBySku.put(facts.skuId(), facts);
}

for (CheckoutPreviewSnapshot.Item item : snapshot.items()) {
    SkuSellableFacts facts = factsBySku.get(item.skuId());
    if (facts == null) throw conflict("SKU missing");
    if (facts.productId() != item.productId()) throw conflict("Wrong product binding");
    if (!facts.productOnSale() || !facts.skuEnabled()) throw conflict("Not sellable");
    if (facts.salePrice().compareTo(item.unitPrice()) != 0) throw conflict("Price changed");
}
```

### 可以口述的代码层答案

我先把订单预览里的 SKU ID 收集起来，去重排序，每五百个切一批，用参数化 IN 一次取回这一批事实。然后按 SKU ID 建局部 Map，遍历原明细用自己的 ID get，不按列表下标对应；缺失、商品归属不符、状态不可售或价格与预览不同就拒绝建单。库存最终还要进入锁定预占流程。

## C15：最后一件库存，两个人同时买，代码怎么保证？

### 源码入口

- [JdbcOrderRepository.lockInventoryRows](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/trade/infrastructure/JdbcOrderRepository.java:255)。
- [JdbcOrderRepository.reserveInventory](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/trade/infrastructure/JdbcOrderRepository.java:278)。
- [OrderCreateService 库存分配](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/trade/application/OrderCreateService.java:237)。

### 第一步：真正预占前锁定重查

```sql
SELECT i.id, i.warehouse_id, i.sku_id,
       i.on_hand_qty, i.reserved_qty, i.available_qty
FROM mall_inventory i
JOIN mall_warehouse w
  ON w.id = i.warehouse_id AND w.status = 'ENABLED'
WHERE i.sku_id IN (...)
ORDER BY i.warehouse_id, i.sku_id
FOR UPDATE;
```

这条 SQL 在建单事务中执行。A 锁到某条库存后，B 对同一库存的竞争修改或锁定读需要按数据库规则等待，不是两边都拿着旧读数直接写。

### 第二步：把订单需求按 SKU 汇总，跨仓分配

```java
// 简化示意
Map<Long, Integer> remaining = new LinkedHashMap<>();
for (var item : items) {
    remaining.merge(item.skuId(), item.quantity(), Integer::sum);
}

for (InventoryRow row : lockedRows) {
    int need = remaining.getOrDefault(row.skuId(), 0);
    int allocate = Math.min(need, row.availableQty());
    if (allocate <= 0) continue;
    repository.reserveInventory(row.inventoryId(), allocate);
    repository.insertInventoryLog(...);
    remaining.put(row.skuId(), need - allocate);
}
if (remaining.values().stream().anyMatch(n -> n > 0)) {
    throw insufficientStock();
}
```

前一个仓库不够时，可以继续从该 SKU 的后续有效仓库分配；最终仍有需求没满足，就抛异常，已经做过的预占和流水也随着整笔事务回滚。

### 第三步：更新时再次带业务条件

```sql
UPDATE mall_inventory
SET reserved_qty = reserved_qty + ?,
    version = version + 1
WHERE id = ?
  AND available_qty >= ?;
```

代码要求影响一行，否则抛异常。available_qty 根据实物数量与已预占量计算，下单增加预占，不是直接当作仓库已出库。

### 可以口述的代码层答案

库存预占在订单事务里，先用 FOR UPDATE 按固定顺序锁定有效仓库库存，按 SKU 汇总需求，再逐仓分配。更新带 available_qty 大于等于本次预占量的条件，并检查影响行数；最终有任何 SKU 没分配够就抛异常，订单、预占和流水全部回滚。A 买走最后一件后，B 取得锁会看到数量不足，就不会再成功。

### 价格是否也用同样的锁？

当前不是。SKU 价格做了建单重读与预览比较，但没有同样锁住价格行，所以仍有比较后到提交前的并发改价窗口。不能因为库存加了 FOR UPDATE，就声称所有商品字段都被锁住。

## C16：Redis 怎么控制模型预算与同时在线请求？

### 源码入口

- [RedisModelCallBudget.consume](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/bootstrap/model/RedisModelCallBudget.java:71)。
- [RedisRagConcurrencyAdmission.acquire](/Users/ahs/Documents/毕设/backend/smart-mall-app/src/main/java/com/example/smartmall/rag/infrastructure/RedisRagConcurrencyAdmission.java:82)。

### 日预算：Hash 记录日期和计数，Lua 判断后加一

```text
Redis 取服务器时间
    → 计算当天编号
    → 读 Hash 的 day 和 used
    → 跨天则按新一天使用量开始判断
    → 已到上限，返回下次可用等待时间
    → 未到上限，HSET used + 1，并更新过期时间
```

检查和加一在同一脚本中，避免两次请求都看到只剩一次额度后同时通过。Chat 和 Embedding 分开计数，上限来自当前预算设置。

**实际细节：** 当前按 Redis Unix 时间除以 86400 划分日边界，不能没核对就说是北京时间每天零点重置；这是调用次数预算，也不是精确的 token 账单金额限制。

### 并发许可：两个 ZSet 原子检查与占位

每个许可生成随机 token，ZSet 的 member 是 token，score 是到期时间。一个集合约束用户或访客，一个集合约束模型整体准入。

```lua
-- 仅保留核心流程；实际先取 Redis 时间并计算过期和重试时间
redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now)
redis.call('ZREMRANGEBYSCORE', KEYS[2], '-inf', now)

if redis.call('ZCARD', KEYS[1]) >= ownerLimit then return 'LIMIT' end
if redis.call('ZCARD', KEYS[2]) >= modelLimit then return 'LIMIT' end

redis.call('ZADD', KEYS[1], expiresAt, token)
redis.call('ZADD', KEYS[2], expiresAt, token)
return 'ALLOW'
```

上面返回字符串仅为讲解，源码会带是否通过与 retryAfter。任务结束按 token 从两个集合删除；如果进程挂了没有显式释放，到期后可以清理。当前许可 TTL 还结合流式任务超时及额外宽限，不是无限持有。

### 可以口述的代码层答案

日预算是 Redis Hash 加 Lua，原子完成当天计数检查和加一；并发限制用带过期时间的 ZSet，脚本先清理过期许可，再检查用户与模型两个维度的数量，都没满才把同一 token 加入。结束按 token 释放，宕机靠过期兜底。预算管当天成本，并发许可和线程池管同时占用的资源。

## 面试官连续追问时，怎样从业务讲到代码

| 面试官提问层次 | 你应该补充什么 | 订单例子 |
| --- | --- | --- |
| 这个功能干什么 | 业务目标 | 防用户重复提交生成多单 |
| 怎么解决 | 核心机制 | 用户与幂等键唯一约束 |
| 代码具体怎么做 | 方法、SQL、判断、异常 | execute 外捕获 DuplicateKeyException，查回后比摘要 |
| 并发或宕机怎么办 | 失败路径和边界 | 失败事务回滚；响应丢失使用原键重放 |
| 怎么证明 | 对应测试及实际观察 | 同键并发验证与数据库数量、库存变化检查 |

## 先练这六处代码，不必先背所有类名

1. C01：能写出 message.contains(quote) 和 quote 对值的检查，知道为什么还不能证明语义。
2. C03：能说出 Lua 写前比较旧 revision，状态和提案一起更新。
3. C05：能说出两个任务先 submit，Future 每次只等 deadline 剩余时间。
4. C11：能说出 ES 带固定 ID 和版本写，冲突后比较版本与内容。
5. C13：能说出唯一约束、execute 外 catch、查回、摘要比较。
6. C15：能说出事务内 FOR UPDATE、条件更新、影响行数和不足回滚。

不用把每一行语法背下来；先对照源码找到这些判断，能解释“删掉这一判断会出现什么错”，再练不看文档口述。

## 如何验证这些代码，怎么表述自己的经历

| 主题 | 已有源码或测试适合检查什么 |
| --- | --- |
| 提案与确认 | 原话没有的值、伪造 quote、目录不存在、提案过期、旧 revision、重复确认 |
| 增量修改 | 只改预算仍保留用途，修改后金额范围冲突，以及类目变更后的旧规格 |
| 检索与 RRF | 两路都命中、单路命中、同分稳定排序、Embedding 阶段超时与 ES 阶段失败 |
| Outbox | 领取竞争、续租失败、租约过期、远端写成功但确认失败、低版本晚到 |
| 建单 | 同键并发、同键不同参数、SKU 缺失、价格变化、库存不足、多表回滚 |

这是复习与核对清单，不代表上表每项都是你亲自执行过。能指向现有测试的就说“项目测试覆盖”，自己在页面操作过的就讲实际步骤和结果，尚未运行的就不要说成已验证通过。

最后再提醒三个实现边界：Redis Lua 原子执行不等于出错自动回滚；Future 中断不保证远端停止；本地 MySQL 事务不包含 Redis、ES 和模型调用。边界讲清楚，比把所有地方都说成强一致更容易经得住追问。
