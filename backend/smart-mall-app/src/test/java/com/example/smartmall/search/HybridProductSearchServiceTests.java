// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 doThrow，用于模拟依赖或核对交互。
import static org.mockito.Mockito.doThrow;
// 引入 Mockito 的 doReturn，用于模拟依赖或核对交互。
import static org.mockito.Mockito.doReturn;
// 引入 Mockito 的 verifyNoInteractions，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入向量模型客户端。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入 EmbeddingDimensionMismatchException，模拟或核对失败分支的异常语义。
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
// 引入 EmbeddingQuotaExhaustedException，模拟或核对失败分支的异常语义。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入输入批次位置与合成浮点向量。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入BM25 与 KNN 双路商品检索编排。
import com.example.smartmall.search.application.HybridProductSearchService;
// 引入双路搜索文本、相同过滤条件和最终分页。
import com.example.smartmall.search.domain.HybridProductSearchQuery;
// 引入融合商品、双路候选统计、降级及耗时。
import com.example.smartmall.search.domain.HybridProductSearchResult;
// 引入 Degradation，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.HybridProductSearchResult.Degradation;
// 引入ES 商品命中、价格、库存、状态、版本和分数。
import com.example.smartmall.search.domain.ProductSearchHit;
// 引入商品索引命名空间、物理代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入候选命中页及总量精确性。
import com.example.smartmall.search.domain.ProductSearchPage;
// 引入单路搜索文本或向量、过滤、排序与分页条件。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入 ProductSearchSort，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.ProductSearchSort;
// 引入底层商品搜索端口。
import com.example.smartmall.search.domain.ProductSearchStore;
// 引入 ProductSearchUnavailableException，模拟或核对失败分支的异常语义。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入 ProductSearchExecutionConfiguration，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ProductSearchExecutionConfiguration;
// 引入搜索总超时、有界线程数和等待队列容量。
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
// 引入 BigDecimal，支持测试所需的标准库操作。
import java.math.BigDecimal;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入控制异步测试先后时序的门闩。
import java.util.concurrent.CountDownLatch;
// 引入并发工具 ExecutorService，确定性控制线程、计数或任务期限。
import java.util.concurrent.ExecutorService;
// 引入并发工具 Executors，确定性控制线程、计数或任务期限。
import java.util.concurrent.Executors;
// 引入并发工具 TimeUnit，确定性控制线程、计数或任务期限。
import java.util.concurrent.TimeUnit;
// 引入跨回调保存观测值、任务或可推进时间的原子容器。
import java.util.concurrent.atomic.AtomicReference;
// 引入 JUnit 的 AfterEach，用于注册测试或表达预期结果。
import org.junit.jupiter.api.AfterEach;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入 JUnit 的 ParameterizedTest，用于注册测试或表达预期结果。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 JUnit 的 EnumSource，用于注册测试或表达预期结果。
import org.junit.jupiter.params.provider.EnumSource;
// 引入线程追踪上下文。
import org.slf4j.MDC;

// 校验商品双路并发检索、RRF 融合、分页排序、降级及线程取消行为。
class HybridProductSearchServiceTests {
    // 把 store 设为 Mockito 替身，独立控制底层商品搜索端口的返回、故障和调用次数。
    private final ProductSearchStore store = mock(ProductSearchStore.class);
    // 把 embedding 设为 Mockito 替身，独立控制向量模型客户端的返回、故障和调用次数。
    private final EmbeddingClient embedding = mock(EmbeddingClient.class);
    // 构造 contract：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    private final ProductSearchIndexContract contract = new ProductSearchIndexContract("test", 1, 2);
    // 创建本测试专属的有界工作线程数量，供并发检索和取消行为验证。
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    // 构造 properties：搜索总超时、有界线程数和等待队列容量，数据由本用例固定。
    private final ProductSearchExecutionProperties properties =
            new ProductSearchExecutionProperties(Duration.ofSeconds(2), 2, 2);
    // 用本例的受控依赖组装 service，测试BM25 与 KNN 双路商品检索编排的实际实现。
    private final HybridProductSearchService service =
            new HybridProductSearchService(store, embedding, executor, properties);

    // 每个用例执行后释放线程或客户端资源。
    @AfterEach
    // 释放本测试创建的 ES 连接或工作线程；并发用例按具体断言检查线程和中断状态。
    void close() throws Exception {
        // 读取并清除测试遗留的中断标记，避免影响下一用例。
        Thread.interrupted();
        // 停止本测试创建的执行器并中断未结束任务，释放工作线程。
        executor.shutdownNow();
        // 断言executor.awaitTermination(2, TimeUnit.SECONDS)：为真。
        assertThat(executor.awaitTermination(2, TimeUnit.SECONDS)).isTrue();
        // 清除本测试线程的追踪上下文，防止 traceId 串入下一用例。
        MDC.clear();
        // 读取并清除测试遗留的中断标记，避免影响下一用例。
        Thread.interrupted();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 用双向门闩证明两路并发，复核同样的过滤条件，再按 RRF 融合并保留较新商品投影。
    void runsKeywordAndSemanticRoutesConcurrentlyWithIdenticalFiltersAndFusesByRank() throws Exception {
        // 构造 keywordStarted：控制异步测试先后时序的门闩，数据由本用例固定。
        var keywordStarted = new CountDownLatch(1);
        // 构造 embeddingStarted：控制异步测试先后时序的门闩，数据由本用例固定。
        var embeddingStarted = new CountDownLatch(1);
        // 拦截为查询或商品正文生成向量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(embedding.embed(List.of("耳机"))).thenAnswer(invocation -> {
            // 释放一格门闩，通知另一检索路或等待线程当前阶段已到达。
            embeddingStarted.countDown();
            // 断言keywordStarted.await(1, TimeUnit.SECONDS)：为真。
            assertThat(keywordStarted.await(1, TimeUnit.SECONDS)).isTrue();
            // 返回构造输入批次位置与合成浮点向量得到的测试数据或业务结果。
            return List.of(new EmbeddingVector(0, List.of(0.9, 0.1)));
        });
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 保存 query：单路搜索文本或向量、过滤、排序与分页条件，来自调用 invocation.getArgument(1)。
            ProductSearchQuery query = invocation.getArgument(1);
            // 断言分类 ID（query.categoryId()）：等于 "7"。
            assertThat(query.categoryId()).isEqualTo("7");
            // 断言品牌 ID（query.brandId()）：等于 "9"。
            assertThat(query.brandId()).isEqualTo("9");
            // 断言最低价格过滤（query.minPrice()）：数值等于 "50"。
            assertThat(query.minPrice()).isEqualByComparingTo("50");
            // 断言最高价格过滤（query.maxPrice()）：数值等于 "120"。
            assertThat(query.maxPrice()).isEqualByComparingTo("120");
            // 断言仅有库存过滤（query.onlyInStock()）：为真。
            assertThat(query.onlyInStock()).isTrue();
            // 断言页码（query.page()）：等于 1。
            assertThat(query.page()).isEqualTo(1);
            // 断言候选窗口大小（query.pageSize()）：等于 100。
            assertThat(query.pageSize()).isEqualTo(100);
            // 按查询是否带文字区分 BM25 与 KNN 桩返回，保证两路走各自的验证分支。
            if (!query.text().isEmpty()) {
                // 释放一格门闩，通知另一检索路或等待线程当前阶段已到达。
                keywordStarted.countDown();
                // 断言embeddingStarted.await(1, TimeUnit.SECONDS)：为真。
                assertThat(embeddingStarted.await(1, TimeUnit.SECONDS)).isTrue();
                // 返回生成有界 ES 候选页，同时保留总数与是否精确的标记得到的测试数据或业务结果。
                return page(List.of(hit("100", 1, 900), hit("101", 1, 800)), 400, true);
            }
            // 断言向量（query.embedding()）：按顺序恰好包含 0.9, 0.1。
            assertThat(query.embedding()).containsExactly(0.9, 0.1);
            // 返回生成有界 ES 候选页，同时保留总数与是否精确的标记得到的测试数据或业务结果。
            return page(List.of(hit("101", 2, 0.99), hit("102", 1, 0.98)), 2, false);
        });
        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = service.search(contract, query(1, 20));
        // 断言实际检索模式（result.mode()）：等于 HybridProductSearchResult.Mode.HYBRID。
        assertThat(result.mode()).isEqualTo(HybridProductSearchResult.Mode.HYBRID);
        // 断言安全降级原因（result.degradation()）：为空。
        assertThat(result.degradation()).isNull();
        // 断言结果条目（result.items()）所提取的 item -> item.product().productId()：按顺序恰好包含 "101", "100", "102"。
        assertThat(result.items()).extracting(item -> item.product().productId()).containsExactly("101", "100", "102");
        // 断言结果条目的业务版本（result.items().getFirst().product().version()）：等于 2。
        assertThat(result.items().getFirst().product().version()).isEqualTo(2);
        // 断言结果条目的融合排名分数（result.items().getFirst().rrfScore()）：等于 1.0 / 62 + 1.0 / 61。
        assertThat(result.items().getFirst().rrfScore()).isEqualTo(1.0 / 62 + 1.0 / 61);
        // 断言结果条目的RRF 排名贡献（result.items().getFirst().contributions()）所提取的 item -> item.retriever()：按顺序恰好包含 "BM25", "KNN"。
        assertThat(result.items().getFirst().contributions()).extracting(item -> item.retriever())
                .containsExactly("BM25", "KNN");
        // 断言关键词路全匹配计数（result.bm25Total()）：等于 400。
        assertThat(result.bm25Total()).isEqualTo(400);
        // 断言融合窗口候选总数（result.candidateTotal()）：等于 3。
        assertThat(result.candidateTotal()).isEqualTo(3);
        // 断言总数精确标记（result.totalIsExact()）：为假。
        assertThat(result.totalIsExact()).isFalse();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 先融合同一候选窗口再分页，翻页保持候选总数一致，不在两路各自提前分页。
    void pagesTheSameCandidateWindowAfterFusionRatherThanPagingEachRetriever() {
        // 复用测试准备步骤：让模型返回固定合法二维向量，后续用例专注检索而非真实模型网络。
        stubEmbedding();
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 保存 query：单路搜索文本或向量、过滤、排序与分页条件，来自调用 invocation.getArgument(1)。
            ProductSearchQuery query = invocation.getArgument(1);
            // 返回生成有界 ES 候选页，同时保留总数与是否精确的标记得到的测试数据或业务结果。
            return page(List.of(hit("100", 1, 3), hit("101", 1, 2), hit("102", 1, 1)),
                    query.text().isEmpty() ? 3 : 1000, !query.text().isEmpty());
        });
        // 执行执行检索并保存first，后续核对真实返回字段与当前场景预期。
        var first = service.search(contract, query(1, 1));
        // 执行执行检索并保存second，后续核对真实返回字段与当前场景预期。
        var second = service.search(contract, query(2, 1));
        // 断言结果条目的商品标识（first.items().getFirst().product().productId()）：等于 "100"。
        assertThat(first.items().getFirst().product().productId()).isEqualTo("100");
        // 断言结果条目的商品标识（second.items().getFirst().product().productId()）：等于 "101"。
        assertThat(second.items().getFirst().product().productId()).isEqualTo("101");
        // 断言融合窗口候选总数（first.candidateTotal()）：等于 second.candidateTotal()；等于 3。
        assertThat(first.candidateTotal()).isEqualTo(second.candidateTotal()).isEqualTo(3);
        // 断言是否还有下一页（first.hasNext()）：为真。
        assertThat(first.hasNext()).isTrue();
        // 断言结果条目（service.search(contract, query(4, 1)).items()）：为空集合。
        assertThat(service.search(contract, query(4, 1)).items()).isEmpty();
    }

    // 对多组边界输入重复验证同一业务约束。
    @ParameterizedTest
    // 逐个覆盖固定降级原因枚举，避免漏掉不同模型故障。
    @EnumSource(Degradation.class)
    // 向量服务、配额或维度故障允许保留 BM25 结果，降级只暴露固定枚举原因。
    void embeddingFailurePreservesKeywordSearchAndReportsSafeDegradation(Degradation reason) {
        // 保存 failure：固定失败类型，来自调用 switch (reason) {。
        RuntimeException failure = switch (reason) {
            // 为 EMBEDDING_UNAVAILABLE 构造对应不兼容字段或固定故障。
            case EMBEDDING_UNAVAILABLE -> new IllegalStateException("SECRET provider body");
            // 为 EMBEDDING_QUOTA_EXHAUSTED 构造对应不兼容字段或固定故障。
            case EMBEDDING_QUOTA_EXHAUSTED -> new EmbeddingQuotaExhaustedException();
            // 为 EMBEDDING_DIMENSION_MISMATCH 构造对应不兼容字段或固定故障。
            case EMBEDDING_DIMENSION_MISMATCH -> new EmbeddingDimensionMismatchException("SECRET body");
        };
        // 预设为查询或商品正文生成向量抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(embedding.embed(any())).thenThrow(failure);
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 保存 query：单路搜索文本或向量、过滤、排序与分页条件，来自调用 invocation.getArgument(1)。
            ProductSearchQuery query = invocation.getArgument(1);
            // 断言向量（query.embedding()）：为空集合。
            assertThat(query.embedding()).isEmpty();
            // 返回生成有界 ES 候选页，同时保留总数与是否精确的标记得到的测试数据或业务结果。
            return page(List.of(hit("100", 1, 8)), 1, true);
        });
        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = service.search(contract, query(1, 20));
        // 断言实际检索模式（result.mode()）：等于 HybridProductSearchResult.Mode.BM25_FALLBACK。
        assertThat(result.mode()).isEqualTo(HybridProductSearchResult.Mode.BM25_FALLBACK);
        // 断言安全降级原因（result.degradation()）：等于 reason。
        assertThat(result.degradation()).isEqualTo(reason);
        // 断言结果条目（result.items()）：数量为 1。
        assertThat(result.items()).hasSize(1);
        // 断言result.toString()：不包含 "SECRET"。
        assertThat(result.toString()).doesNotContain("SECRET");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 维度错误、零向量和错位批次不得进入 KNN，仍保留合法关键词搜索。
    void rejectsMalformedAndMismatchedVectorsBeforeKnnWhileRetainingKeywordHits() {
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 断言向量（((ProductSearchQuery) invocation.getArgument(1)).embedding()）：为空集合。
            assertThat(((ProductSearchQuery) invocation.getArgument(1)).embedding()).isEmpty();
            // 返回生成有界 ES 候选页，同时保留总数与是否精确的标记得到的测试数据或业务结果。
            return page(List.of(), 0, true);
        });
        // 预设为查询或商品正文生成向量返回 List.of(new EmbeddingVector(0, List.of(1.0)))，使本例进入指定业务状态。
        when(embedding.embed(any())).thenReturn(List.of(new EmbeddingVector(0, List.of(1.0))));
        // 断言安全降级原因（service.search(contract, query(1, 20)).degradation()）：等于 Degradation.EMBEDDING_DIMENSION_MISMATCH。
        assertThat(service.search(contract, query(1, 20)).degradation())
                .isEqualTo(Degradation.EMBEDDING_DIMENSION_MISMATCH);
        // 预设为查询或商品正文生成向量返回 List.of(new EmbeddingVector(0, List.of(0.0, 0.0)))，使本例进入指定业务状态。
        when(embedding.embed(any())).thenReturn(List.of(new EmbeddingVector(0, List.of(0.0, 0.0))));
        // 断言安全降级原因（service.search(contract, query(1, 20)).degradation()）：等于 Degradation.EMBEDDING_UNAVAILABLE。
        assertThat(service.search(contract, query(1, 20)).degradation()).isEqualTo(Degradation.EMBEDDING_UNAVAILABLE);
        // 预设为查询或商品正文生成向量返回 List.of(new EmbeddingVector(1, List.of(0.9, 0.1)))，使本例进入指定业务状态。
        when(embedding.embed(any())).thenReturn(List.of(new EmbeddingVector(1, List.of(0.9, 0.1))));
        // 断言安全降级原因（service.search(contract, query(1, 20)).degradation()）：等于 Degradation.EMBEDDING_UNAVAILABLE。
        assertThat(service.search(contract, query(1, 20)).degradation()).isEqualTo(Degradation.EMBEDDING_UNAVAILABLE);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 任一 Elasticsearch 检索路故障都使搜索整体失败，不能以另一条路包装成功的部分结果。
    void esFailureInEitherRouteIsUnavailableAndNeverSuccessfulPartialResults() {
        // 复用测试准备步骤：让模型返回固定合法二维向量，后续用例专注检索而非真实模型网络。
        stubEmbedding();
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 保存 query：单路搜索文本或向量、过滤、排序与分页条件，来自调用 invocation.getArgument(1)。
            ProductSearchQuery query = invocation.getArgument(1);
            // 按查询是否带文字区分 BM25 与 KNN 桩返回，保证两路走各自的验证分支。
            if (query.text().isEmpty()) {
                // 抛出本用例故意设置的异常；若执行到这里，后续断言将核对它被正确中止或映射。
                throw new IllegalStateException("SECRET ES body"); }
            // 返回生成有界 ES 候选页，同时保留总数与是否精确的标记得到的测试数据或业务结果。
            return page(List.of(hit("100", 1, 2)), 1, true);
        });
        // 执行执行检索并核对约定的安全异常。
        assertUnavailable(() -> service.search(contract, query(1, 20)));
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        doThrow(new IllegalStateException("SECRET transport")).when(store).search(any(), any());
        // 执行执行检索并核对约定的安全异常。
        assertUnavailable(() -> service.search(contract, query(1, 20)));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 向量生成超时只降级语义路，并中断尚未完成的模型任务。
    void embeddingDeadlinePreservesBm25AndCancelsTheOutstandingTask() throws Exception {
        // 构造 started：控制异步测试先后时序的门闩，数据由本用例固定。
        var started = new CountDownLatch(1);
        // 构造 cancelled：控制异步测试先后时序的门闩，数据由本用例固定。
        var cancelled = new CountDownLatch(1);
        // 预设执行检索返回 page(List.of(), 0, true)，使本例进入指定业务状态。
        when(store.search(any(), any())).thenReturn(page(List.of(), 0, true));
        // 拦截为查询或商品正文生成向量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(embedding.embed(any())).thenAnswer(invocation -> {
            // 释放一格门闩，通知另一检索路或等待线程当前阶段已到达。
            started.countDown();
            // 在受控资源/异常边界内运行测试，确保 ES 客户端或线程池即使断言失败也能释放。
            try {
                // 等待另一阶段门闩；测试用来证明并发执行或观察任务被取消。
                new CountDownLatch(1).await(); }
            // 捕获测试故意触发的中断或算法异常，按本例要求继续传播或转成断言失败。
            catch (InterruptedException exception) {
                // 释放一格门闩，通知另一检索路或等待线程当前阶段已到达。
                cancelled.countDown();
                // 抛出本用例故意设置的异常；若执行到这里，后续断言将核对它被正确中止或映射。
                throw exception; }
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();
        });
        // 用本例的受控依赖组装 limited，测试BM25 与 KNN 双路商品检索编排的实际实现。
        var limited = new HybridProductSearchService(store, embedding, executor,
                new ProductSearchExecutionProperties(Duration.ofMillis(200), 2, 2));
        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = limited.search(contract, query(1, 20));
        // 断言实际检索模式（result.mode()）：等于 HybridProductSearchResult.Mode.BM25_FALLBACK。
        assertThat(result.mode()).isEqualTo(HybridProductSearchResult.Mode.BM25_FALLBACK);
        // 断言安全降级原因（result.degradation()）：等于 Degradation.EMBEDDING_UNAVAILABLE。
        assertThat(result.degradation()).isEqualTo(Degradation.EMBEDDING_UNAVAILABLE);
        // 断言门闩剩余计数（started.getCount()）：为零。
        assertThat(started.getCount()).isZero();
        // 断言cancelled.await(1, TimeUnit.SECONDS)：为真。
        assertThat(cancelled.await(1, TimeUnit.SECONDS)).isTrue();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // KNN 的 ES 调用超时属于索引不可用，不能混同模型失败而降级成功。
    void vectorEsDeadlineIsUnavailableInsteadOfBeingMistakenForEmbeddingFailure() throws Exception {
        // 复用测试准备步骤：让模型返回固定合法二维向量，后续用例专注检索而非真实模型网络。
        stubEmbedding();
        // 构造 started：控制异步测试先后时序的门闩，数据由本用例固定。
        var started = new CountDownLatch(1);
        // 构造 cancelled：控制异步测试先后时序的门闩，数据由本用例固定。
        var cancelled = new CountDownLatch(1);
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 保存 query：单路搜索文本或向量、过滤、排序与分页条件，来自调用 invocation.getArgument(1)。
            ProductSearchQuery query = invocation.getArgument(1);
            // 仅当 query.embedding().isEmpty() 成立时执行本测试的条件分支。
            if (query.embedding().isEmpty()) {
                // 返回生成有界 ES 候选页，同时保留总数与是否精确的标记得到的测试数据或业务结果。
                return page(List.of(), 0, true); }
            // 释放一格门闩，通知另一检索路或等待线程当前阶段已到达。
            started.countDown();
            // 在受控资源/异常边界内运行测试，确保 ES 客户端或线程池即使断言失败也能释放。
            try {
                // 等待另一阶段门闩；测试用来证明并发执行或观察任务被取消。
                new CountDownLatch(1).await(); }
            // 捕获测试故意触发的中断或算法异常，按本例要求继续传播或转成断言失败。
            catch (InterruptedException exception) {
                // 释放一格门闩，通知另一检索路或等待线程当前阶段已到达。
                cancelled.countDown();
                // 抛出本用例故意设置的异常；若执行到这里，后续断言将核对它被正确中止或映射。
                throw exception; }
            // 返回生成有界 ES 候选页，同时保留总数与是否精确的标记得到的测试数据或业务结果。
            return page(List.of(), 0, false);
        });
        // 用本例的受控依赖组装 limited，测试BM25 与 KNN 双路商品检索编排的实际实现。
        var limited = new HybridProductSearchService(store, embedding, executor,
                new ProductSearchExecutionProperties(Duration.ofMillis(200), 2, 2));
        // 执行执行检索并核对约定的安全异常。
        assertUnavailable(() -> limited.search(contract, query(1, 20)));
        // 断言门闩剩余计数（started.getCount()）：为零。
        assertThat(started.getCount()).isZero();
        // 断言cancelled.await(1, TimeUnit.SECONDS)：为真。
        assertThat(cancelled.await(1, TimeUnit.SECONDS)).isTrue();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 占满有界线程池后拒绝新搜索，不把检索依赖放到调用者线程执行。
    void boundedPoolRejectsOverloadWithoutRunningDependenciesOnTheCaller() throws Exception {
        // 构造 configured：搜索总超时、有界线程数和等待队列容量，数据由本用例固定。
        var configured = new ProductSearchExecutionProperties(Duration.ofSeconds(1), 2, 0);
        // 保存 bounded：ExecutorService，来自构造ProductSearchExecutionConfiguration。
        ExecutorService bounded = new ProductSearchExecutionConfiguration().productSearchExecutor(configured);
        // 构造 occupied：控制异步测试先后时序的门闩，数据由本用例固定。
        var occupied = new CountDownLatch(2);
        // 构造 release：控制异步测试先后时序的门闩，数据由本用例固定。
        var release = new CountDownLatch(1);
        // 在受控资源/异常边界内运行测试，确保 ES 客户端或线程池即使断言失败也能释放。
        try {
            // 遍历 int i = 0; i < 2; i++，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
            for (int i = 0; i < 2; i++) {
                // 提交阻塞于门闩的占位任务，填满工作线程以验证过载拒绝。
                bounded.submit(() -> {
                    // 释放一格门闩，通知另一检索路或等待线程当前阶段已到达。
                    occupied.countDown();
                    // 等待另一阶段门闩；测试用来证明并发执行或观察任务被取消。
                    release.await();
                    // 结束测试回调并返回空值，不额外生成业务对象。
                    return null; });
            }
            // 断言occupied.await(1, TimeUnit.SECONDS)：为真。
            assertThat(occupied.await(1, TimeUnit.SECONDS)).isTrue();
            // 用本例的受控依赖组装 overloaded，测试BM25 与 KNN 双路商品检索编排的实际实现。
            var overloaded = new HybridProductSearchService(store, embedding, bounded, configured);
            // 执行执行检索并核对约定的安全异常。
            assertUnavailable(() -> overloaded.search(contract, query(1, 20)));
            // 确认 store, embedding 完全未被调用，证明在前置失败处已停止后续依赖访问。
            verifyNoInteractions(store, embedding);
        }
        // 无论测试成功或失败都解除门闩并关闭执行器，防止测试线程悬挂。
        finally {
            // 释放一格门闩，通知另一检索路或等待线程当前阶段已到达。
            release.countDown();
            // 停止本测试创建的执行器并中断未结束任务，释放工作线程。
            bounded.shutdownNow();
            // 断言bounded.awaitTermination(1, TimeUnit.SECONDS)：为真。
            assertThat(bounded.awaitTermination(1, TimeUnit.SECONDS)).isTrue();
        }
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 调用线程已有中断必须被保留，返回统一无上游 cause 的搜索异常。
    void interruptIsPreservedAndFailureHasNoUpstreamCause() {
        // 复用测试准备步骤：让模型返回固定合法二维向量，后续用例专注检索而非真实模型网络。
        stubEmbedding();
        // 预设执行检索返回 page(List.of(), 0, true)，使本例进入指定业务状态。
        when(store.search(any(), any())).thenReturn(page(List.of(), 0, true));
        // 设置当前线程中断，验证业务不会吞掉调用方已有的取消信号。
        Thread.currentThread().interrupt();
        // 执行执行检索并核对约定的安全异常。
        assertUnavailable(() -> service.search(contract, query(1, 20)));
        // 断言当前线程中断标记（Thread.currentThread().isInterrupted()）：为真。
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // traceId 能传到检索线程，任务结束后清除工作线程上下文并保留调用者上下文。
    void propagatesTraceContextAndClearsItFromPooledThreads() throws Exception {
        // 复用测试准备步骤：让模型返回固定合法二维向量，后续用例专注检索而非真实模型网络。
        stubEmbedding();
        // 构造 workerTrace：跨回调保存观测值、任务或可推进时间的原子容器，数据由本用例固定。
        var workerTrace = new AtomicReference<String>();
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 修改测试状态 workerTrace.set(MDC.get("traceId"));，准备下一条断言所需的投影或观测条件。
            workerTrace.set(MDC.get("traceId"));
            // 返回生成有界 ES 候选页，同时保留总数与是否精确的标记得到的测试数据或业务结果。
            return page(List.of(), 0, true);
        });
        // 在调用线程设置安全 traceId，验证异步传播与回收。
        MDC.put("traceId", "safe-trace");
        // 触发执行检索，随后用真实返回值或依赖交互核对本用例规则。
        service.search(contract, query(1, 20));
        // 断言workerTrace.get()：等于 "safe-trace"。
        assertThat(workerTrace.get()).isEqualTo("safe-trace");
        // 断言executor.submit(() -> MDC.get("traceId")).get(1, TimeUnit.SECONDS)：为空。
        assertThat(executor.submit(() -> MDC.get("traceId")).get(1, TimeUnit.SECONDS)).isNull();
        // 断言MDC.get("traceId")：等于 "safe-trace"。
        assertThat(MDC.get("traceId")).isEqualTo("safe-trace");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 融合窗口先按价格排序再分页，同价按稳定规则排列且保留双路排名贡献。
    void priceSortingIsAppliedToTheFusedWindowBeforePagingAndKeepsRankContributions() {
        // 复用测试准备步骤：让模型返回固定合法二维向量，后续用例专注检索而非真实模型网络。
        stubEmbedding();
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 保存 retriever：召回路，来自调用 invocation.getArgument(1)。
            ProductSearchQuery retriever = invocation.getArgument(1);
            // 断言排序方式（retriever.sort()）：等于 ProductSearchSort.RELEVANCE。
            assertThat(retriever.sort()).isEqualTo(ProductSearchSort.RELEVANCE);
            // 返回生成有界 ES 候选页，同时保留总数与是否精确的标记得到的测试数据或业务结果。
            return page(List.of(pricedHit("100", 1, 3, "120"), pricedHit("101", 1, 2, "50"),
                    pricedHit("102", 1, 1, "50")), 3, retriever.embedding().isEmpty());
        });
        // 执行执行检索并保存first，后续核对真实返回字段与当前场景预期。
        var first = service.search(contract, pricedQuery(1, 1, ProductSearchSort.PRICE_ASC));
        // 执行执行检索并保存second，后续核对真实返回字段与当前场景预期。
        var second = service.search(contract, pricedQuery(2, 1, ProductSearchSort.PRICE_ASC));
        // 执行执行检索并保存descending，后续核对真实返回字段与当前场景预期。
        var descending = service.search(contract, pricedQuery(1, 20, ProductSearchSort.PRICE_DESC));
        // 断言结果条目的商品标识（first.items().getFirst().product().productId()）：等于 "101"。
        assertThat(first.items().getFirst().product().productId()).isEqualTo("101");
        // 断言结果条目的商品标识（second.items().getFirst().product().productId()）：等于 "102"。
        assertThat(second.items().getFirst().product().productId()).isEqualTo("102");
        // 断言结果条目的RRF 排名贡献（first.items().getFirst().contributions()）：数量为 2。
        assertThat(first.items().getFirst().contributions()).hasSize(2);
        // 断言融合窗口候选总数（first.candidateTotal()）：等于 3；等于 second.candidateTotal()。
        assertThat(first.candidateTotal()).isEqualTo(3).isEqualTo(second.candidateTotal());
        // 断言是否还有下一页（first.hasNext()）：为真。
        assertThat(first.hasNext()).isTrue();
        // 断言结果条目（descending.items()）所提取的 item -> item.product().productId()：按顺序恰好包含 "100", "101", "102"。
        assertThat(descending.items()).extracting(item -> item.product().productId())
                .containsExactly("100", "101", "102");
        // 断言结果条目（service.search(contract, query(1, 20)).items()）所提取的 item -> item.product().productId()：按顺序恰好包含 "100", "101", "102"。
        assertThat(service.search(contract, query(1, 20)).items()).extracting(item -> item.product().productId())
                .containsExactly("100", "101", "102");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 价格降级仍限于原候选窗口；双路重复商品用较新版本投影中的价格排序。
    void priceFallbackKeepsTheSameBoundedCandidateScopeAndUsesTheNewestDuplicateProjection() {
        // 预设为查询或商品正文生成向量抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(embedding.embed(any())).thenThrow(new EmbeddingQuotaExhaustedException());
        // 预设执行检索返回 page(List.of(pricedHit("100", 1, 3, "120"), pricedHit("101", 1, 2, "50")), 400, true)，使本例进入指定业务状态。
        when(store.search(any(), any())).thenReturn(page(List.of(pricedHit("100", 1, 3, "120"),
                pricedHit("101", 1, 2, "50")), 400, true));
        // 执行执行检索并保存fallback，后续核对真实返回字段与当前场景预期。
        var fallback = service.search(contract, pricedQuery(1, 1, ProductSearchSort.PRICE_ASC));
        // 断言实际检索模式（fallback.mode()）：等于 HybridProductSearchResult.Mode.BM25_FALLBACK。
        assertThat(fallback.mode()).isEqualTo(HybridProductSearchResult.Mode.BM25_FALLBACK);
        // 断言结果条目的商品标识（fallback.items().getFirst().product().productId()）：等于 "101"。
        assertThat(fallback.items().getFirst().product().productId()).isEqualTo("101");
        // 断言关键词路全匹配计数（fallback.bm25Total()）：等于 400。
        assertThat(fallback.bm25Total()).isEqualTo(400);
        // 断言融合窗口候选总数（fallback.candidateTotal()）：等于 2。
        assertThat(fallback.candidateTotal()).isEqualTo(2);
        // 断言总数精确标记（fallback.totalIsExact()）：为假。
        assertThat(fallback.totalIsExact()).isFalse();

        // 复用测试准备步骤：让模型返回固定合法二维向量，后续用例专注检索而非真实模型网络。
        stubEmbedding();
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 保存 query：单路搜索文本或向量、过滤、排序与分页条件，来自调用 invocation.getArgument(1)。
            ProductSearchQuery query = invocation.getArgument(1);
            // 返回读取页码得到的测试数据或业务结果。
            return query.embedding().isEmpty()
                    ? page(List.of(pricedHit("100", 1, 3, "120"), pricedHit("101", 1, 2, "80")), 2, true)
                    : page(List.of(pricedHit("100", 2, 1, "60")), 1, false);
        });
        // 执行执行检索并保存hybrid，后续核对真实返回字段与当前场景预期。
        var hybrid = service.search(contract, pricedQuery(1, 1, ProductSearchSort.PRICE_ASC));
        // 断言结果条目的商品标识（hybrid.items().getFirst().product().productId()）：等于 "100"。
        assertThat(hybrid.items().getFirst().product().productId()).isEqualTo("100");
        // 断言结果条目的业务版本（hybrid.items().getFirst().product().version()）：等于 2。
        assertThat(hybrid.items().getFirst().product().version()).isEqualTo(2);
        // 断言结果条目的商品最低价（hybrid.items().getFirst().product().priceMin()）：数值等于 "60"。
        assertThat(hybrid.items().getFirst().product().priceMin()).isEqualByComparingTo("60");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 纯关键词入口与禁用混合检索后的入口不调用模型，后者明确标记 BM25 降级。
    void keywordAndDisabledHybridEntryPointsNeverCallEmbedding() {
        // 预设执行检索返回 page(List.of(hit("100", 1, 1)), 1, true)，使本例进入指定业务状态。
        when(store.search(any(), any())).thenReturn(page(List.of(hit("100", 1, 1)), 1, true));
        // 执行执行纯关键词检索并保存keywords，后续核对真实返回字段与当前场景预期。
        var keywords = service.searchKeywords(contract, query(1, 20).keywordCandidates());
        // 断言总命中数（keywords.total()）：等于 1。
        assertThat(keywords.total()).isEqualTo(1);
        // 执行执行禁用混合后的关键词回退并保存fallback，后续核对真实返回字段与当前场景预期。
        var fallback = service.searchKeywordOnly(contract, query(1, 20));
        // 断言实际检索模式（fallback.mode()）：等于 HybridProductSearchResult.Mode.BM25_FALLBACK。
        assertThat(fallback.mode()).isEqualTo(HybridProductSearchResult.Mode.BM25_FALLBACK);
        // 断言安全降级原因（fallback.degradation()）：等于 Degradation.EMBEDDING_UNAVAILABLE。
        assertThat(fallback.degradation()).isEqualTo(Degradation.EMBEDDING_UNAVAILABLE);
        // 确认 embedding 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(embedding);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 非法页码、空查询和未锁定维度在调用任何检索或模型依赖前被拒绝。
    void validatesQueryAndDimensionGateBeforeAnyDependencyCalls() {
        // 断言执行 SQL 查询或生成查询指纹会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> query(6, 20)).isInstanceOf(IllegalArgumentException.class);
        // 断言构造双路搜索文本、相同过滤条件和最终分页会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new HybridProductSearchQuery(" ", null, null, null, null, false, 1, 20))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言执行检索会抛出异常 IllegalStateException。
        assertThatThrownBy(() -> service.search(new ProductSearchIndexContract("test", 1, null), query(1, 20)))
                .isInstanceOf(IllegalStateException.class);
        // 确认 store, embedding 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(store, embedding);
    }

    // 让模型返回固定合法二维向量，后续用例专注检索而非真实模型网络。
    private void stubEmbedding() {
        // 覆盖已有依赖桩的返回值，进入本用例下一组状态。
        doReturn(List.of(new EmbeddingVector(0, List.of(0.9, 0.1)))).when(embedding).embed(any());
    }

    // 统一断言搜索返回固定不可用异常，不带上游私有 cause。
    private static void assertUnavailable(Runnable action) {
        // 断言执行传入的测试动作会抛出异常 ProductSearchUnavailableException，并保证上游异常 cause 不外泄。
        assertThatThrownBy(action::run).isInstanceOf(ProductSearchUnavailableException.class)
                .hasMessage("Product search is temporarily unavailable.").hasNoCause();
    }

    // 生成双路检索条件，绑定分类、品牌、价格和库存以及请求分页。
    private static HybridProductSearchQuery query(int page, int size) {
        // 返回构造双路搜索文本、相同过滤条件和最终分页得到的测试数据或业务结果。
        return new HybridProductSearchQuery(" 耳机 ", " 7 ", "9", new BigDecimal("50"),
                new BigDecimal("120"), true, page, size);
    }

    // 构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
    private static ProductSearchHit hit(String id, long version, double score) {
        // 返回按指定最低价和版本生成命中，区分价格排序与重复商品版本选择得到的测试数据或业务结果。
        return pricedHit(id, version, score, "99");
    }

    // 按指定最低价和版本生成命中，区分价格排序与重复商品版本选择。
    private static ProductSearchHit pricedHit(String id, long version, double score, String price) {
        // 返回构造ES 商品命中、价格、库存、状态、版本和分数得到的测试数据或业务结果。
        return new ProductSearchHit(id, "耳机", "品牌", "7", new BigDecimal(price),
                new BigDecimal(price), true, "ON_SALE", version, score);
    }

    // 生成带指定价格排序的双路检索请求，其余过滤与预算边界保持一致。
    private static HybridProductSearchQuery pricedQuery(int page, int size, ProductSearchSort sort) {
        // 返回构造双路搜索文本、相同过滤条件和最终分页得到的测试数据或业务结果。
        return new HybridProductSearchQuery("耳机", "7", "9", new BigDecimal("50"),
                new BigDecimal("120"), true, page, size, sort);
    }

    // 生成有界 ES 候选页，同时保留总数与是否精确的标记。
    private static ProductSearchPage page(List<ProductSearchHit> hits, long total, boolean exact) {
        // 返回构造候选命中页及总量精确性得到的测试数据或业务结果。
        return new ProductSearchPage(hits, total, exact, 1, 100);
    }
}
