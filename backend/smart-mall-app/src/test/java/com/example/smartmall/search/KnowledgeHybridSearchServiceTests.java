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
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 verifyNoInteractions，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入 EmbeddingQuotaExhaustedException，模拟或核对失败分支的异常语义。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入输入批次位置与合成浮点向量。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入已验证范围内的知识双路检索编排。
import com.example.smartmall.search.application.KnowledgeHybridSearchService;
// 引入 KnowledgeHybridSearchQuery，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.KnowledgeHybridSearchQuery;
// 引入 Degradation，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult.Degradation;
// 引入知识来源、版本、分块、正文哈希、页码与检索路分数。
import com.example.smartmall.search.domain.KnowledgeSearchHit;
// 引入知识索引版本、向量维度和分词器契约。
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
// 引入 KnowledgeSearchPage，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.KnowledgeSearchPage;
// 引入知识检索路、生效版本白名单及商品范围。
import com.example.smartmall.search.domain.KnowledgeSearchQuery;
// 引入 KnowledgeSearchRetriever，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.KnowledgeSearchRetriever;
// 引入底层知识搜索端口。
import com.example.smartmall.search.domain.KnowledgeSearchStore;
// 引入 KnowledgeSearchUnavailableException，模拟或核对失败分支的异常语义。
import com.example.smartmall.search.domain.KnowledgeSearchUnavailableException;
// 引入搜索总超时、有界线程数和等待队列容量。
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
// 引入已验证生效知识版本范围端口。
import com.example.smartmall.knowledge.application.KnowledgeRetrievalScopePort;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入并发工具 ExecutorService，确定性控制线程、计数或任务期限。
import java.util.concurrent.ExecutorService;
// 引入并发工具 Executors，确定性控制线程、计数或任务期限。
import java.util.concurrent.Executors;
// 引入并发工具 TimeUnit，确定性控制线程、计数或任务期限。
import java.util.concurrent.TimeUnit;
// 引入 JUnit 的 AfterEach，用于注册测试或表达预期结果。
import org.junit.jupiter.api.AfterEach;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验知识检索在已验证生效版本范围内并发执行 BM25 与 KNN。
class KnowledgeHybridSearchServiceTests {

    // 把 store 设为 Mockito 替身，独立控制底层知识搜索端口的返回、故障和调用次数。
    private final KnowledgeSearchStore store = mock(KnowledgeSearchStore.class);
    // 把 scope 设为 Mockito 替身，独立控制已验证生效知识版本范围端口的返回、故障和调用次数。
    private final KnowledgeRetrievalScopePort scope = mock(KnowledgeRetrievalScopePort.class);
    // 把 embedding 设为 Mockito 替身，独立控制向量模型客户端的返回、故障和调用次数。
    private final com.example.smartmall.embedding.domain.EmbeddingClient embedding = mock(
            com.example.smartmall.embedding.domain.EmbeddingClient.class);
    // 创建本测试专属的有界工作线程数量，供并发检索和取消行为验证。
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    // 构造 contract：知识索引版本、向量维度和分词器契约，数据由本用例固定。
    private final KnowledgeSearchIndexContract contract =
            new KnowledgeSearchIndexContract("test", 1, 2, "standard");
    // 用本例的受控依赖组装 service，测试已验证范围内的知识双路检索编排的实际实现。
    private final KnowledgeHybridSearchService service = new KnowledgeHybridSearchService(store, scope,
            embedding, executor, new ProductSearchExecutionProperties(Duration.ofSeconds(2), 2, 2));

    // 每个用例执行后释放线程或客户端资源。
    @AfterEach
    // 释放本测试创建的 ES 连接或工作线程；并发用例按具体断言检查线程和中断状态。
    void close() throws Exception {
        // 停止本测试创建的执行器并中断未结束任务，释放工作线程。
        executor.shutdownNow();
        // 断言executor.awaitTermination(2, TimeUnit.SECONDS)：为真。
        assertThat(executor.awaitTermination(2, TimeUnit.SECONDS)).isTrue();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 快照中的 BM25 与 KNN TopK 各自传到实际并发查询，不能被同一默认上限覆盖。
    void independentCapturedTopKValuesReachBothActualParallelSearchRoutes() {
        // 预设查询已验证生效知识版本白名单返回 List.of("20")，使本例进入指定业务状态。
        when(scope.findVerifiedActiveVersionIds(null,null,10_000)).thenReturn(List.of("20"));
        // 预设为查询或商品正文生成向量返回 List.of(new EmbeddingVector(0,List.of(1.0,0.0)))，使本例进入指定业务状态。
        when(embedding.embed(List.of("Synthetic"))).thenReturn(List.of(new EmbeddingVector(0,List.of(1.0,0.0))));
        // 保存 limits：构造ConcurrentHashMap。
        var limits=new java.util.concurrent.ConcurrentHashMap<KnowledgeSearchRetriever,Integer>();
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(),any())).thenAnswer(inv->{
            // 保存 q：知识检索路、生效版本白名单及商品范围，来自调用 inv.getArgument(1)。
            KnowledgeSearchQuery q=inv.getArgument(1);
            // 修改测试状态 limits.put(q.retriever(),q.limit());，准备下一条断言所需的投影或观测条件。
            limits.put(q.retriever(),q.limit());
            // 返回构造KnowledgeSearchPage得到的测试数据或业务结果。
            return new KnowledgeSearchPage(List.of(),0,false,q.retriever());});
        // 触发执行检索，随后用真实返回值或依赖交互核对本用例规则。
        service.search(contract,new KnowledgeHybridSearchQuery("Synthetic",null,null),
                new com.example.smartmall.shared.model.KnowledgeRetrievalSettings(new java.math.BigDecimal("0.6"),2,7));
        // 断言limits：包含映射 KnowledgeSearchRetriever.BM25, 2；包含映射 KnowledgeSearchRetriever.KNN, 7；数量为 2。
        assertThat(limits).containsEntry(KnowledgeSearchRetriever.BM25,2).containsEntry(KnowledgeSearchRetriever.KNN,7).hasSize(2);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 两路查询都携带当前已验证生效版本白名单及相同商品范围。
    void runsBothRetrieversOnlyWithinVerifiedActiveScope() {
        // 预设查询已验证生效知识版本白名单返回 List.of("20", "21")，使本例进入指定业务状态。
        when(scope.findVerifiedActiveVersionIds(null, "3", 10_000)).thenReturn(List.of("20", "21"));
        // 预设为查询或商品正文生成向量返回 List.of(new EmbeddingVector(0, List.of(0.9, 0.1)))，使本例进入指定业务状态。
        when(embedding.embed(List.of("耳机"))).thenReturn(List.of(new EmbeddingVector(0, List.of(0.9, 0.1))));
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 保存 query：知识检索路、生效版本白名单及商品范围，来自调用 invocation.getArgument(1)。
            KnowledgeSearchQuery query = invocation.getArgument(1);
            // 断言已验证生效版本白名单（query.activeVersionIds()）：按顺序恰好包含 "20", "21"。
            assertThat(query.activeVersionIds()).containsExactly("20", "21");
            // 断言商品标识（query.productId()）：等于 "3"。
            assertThat(query.productId()).isEqualTo("3");
            // 返回判断当前查询是否使用向量召回得到的测试数据或业务结果。
            return query.vectorQuery()
                    ? new KnowledgeSearchPage(List.of(hit("20", "20:2", 0.92,
                            KnowledgeSearchRetriever.KNN)), 1, false, KnowledgeSearchRetriever.KNN)
                    : new KnowledgeSearchPage(List.of(hit("20", "20:1", 3.1,
                            KnowledgeSearchRetriever.BM25)), 1, true, KnowledgeSearchRetriever.BM25);
        });

        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = service.search(contract, new KnowledgeHybridSearchQuery("耳机", null, "3"));

        // 断言关键词候选（result.keywordHits()）：数量为 1。
        assertThat(result.keywordHits()).hasSize(1);
        // 断言语义候选（result.semanticHits()）：数量为 1。
        assertThat(result.semanticHits()).hasSize(1);
        // 断言有限窗口候选数（result.candidateCount()）：等于 2。
        assertThat(result.candidateCount()).isEqualTo(2);
        // 断言安全降级原因（result.degradation()）：为空。
        assertThat(result.degradation()).isNull();
        // 断言关键词路耗时（result.keywordMillis()）：不小于 0。
        assertThat(result.keywordMillis()).isGreaterThanOrEqualTo(0);
        // 断言语义路耗时（result.semanticMillis()）：不小于 0。
        assertThat(result.semanticMillis()).isGreaterThanOrEqualTo(0);
        // 断言总检索耗时（result.totalMillis()）：不小于 0。
        assertThat(result.totalMillis()).isGreaterThanOrEqualTo(0);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 没有已验证生效知识版本时直接返回合法空候选，不调用模型或 ES。
    void emptyVerifiedScopeStopsBeforeEmbeddingOrElasticsearch() {
        // 预设查询已验证生效知识版本白名单返回 List.of()，使本例进入指定业务状态。
        when(scope.findVerifiedActiveVersionIds(null, null, 10_000)).thenReturn(List.of());

        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = service.search(contract, new KnowledgeHybridSearchQuery("耳机", null, null));

        // 断言关键词候选（result.keywordHits()）：为空集合。
        assertThat(result.keywordHits()).isEmpty();
        // 断言语义候选（result.semanticHits()）：为空集合。
        assertThat(result.semanticHits()).isEmpty();
        // 断言安全降级原因（result.degradation()）：为空。
        assertThat(result.degradation()).isNull();
        // 确认 embedding, store 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(embedding, store);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 模型配额耗尽仍保留已验证范围内的 BM25 候选，并标明固定配额降级原因。
    void quotaFailureKeepsVerifiedKeywordCandidatesAndExposesSafeDegradation() {
        // 预设查询已验证生效知识版本白名单返回 List.of("20")，使本例进入指定业务状态。
        when(scope.findVerifiedActiveVersionIds(null, null, 10_000)).thenReturn(List.of("20"));
        // 预设为查询或商品正文生成向量抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(embedding.embed(List.of("售后"))).thenThrow(new EmbeddingQuotaExhaustedException());
        // 预设执行检索返回 new KnowledgeSearchPage( List.of(hit("20", "20:1", 4.2, KnowledgeSearchRetriever.BM25)), 1, true, KnowledgeSearchRetriever.BM25)，使本例进入指定业务状态。
        when(store.search(any(), any())).thenReturn(new KnowledgeSearchPage(
                List.of(hit("20", "20:1", 4.2, KnowledgeSearchRetriever.BM25)), 1, true,
                KnowledgeSearchRetriever.BM25));

        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = service.search(contract, new KnowledgeHybridSearchQuery("售后", null, null));

        // 断言关键词候选（result.keywordHits()）：数量为 1。
        assertThat(result.keywordHits()).hasSize(1);
        // 断言语义候选（result.semanticHits()）：为空集合。
        assertThat(result.semanticHits()).isEmpty();
        // 断言安全降级原因（result.degradation()）：等于 Degradation.EMBEDDING_QUOTA_EXHAUSTED。
        assertThat(result.degradation()).isEqualTo(Degradation.EMBEDDING_QUOTA_EXHAUSTED);
        // 确认发生执行检索。
        verify(store).search(any(), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 无效模型向量只降级语义路，不能把零向量发给 KNN。
    void invalidProviderVectorDegradesSemanticRouteWithoutCallingKnn() {
        // 预设查询已验证生效知识版本白名单返回 List.of("20")，使本例进入指定业务状态。
        when(scope.findVerifiedActiveVersionIds(null, null, 10_000)).thenReturn(List.of("20"));
        // 预设为查询或商品正文生成向量返回 List.of(new EmbeddingVector(0, List.of(0.0, 0.0)))，使本例进入指定业务状态。
        when(embedding.embed(List.of("售后"))).thenReturn(List.of(new EmbeddingVector(0, List.of(0.0, 0.0))));
        // 预设执行检索返回 new KnowledgeSearchPage(List.of(), 0, true, KnowledgeSearchRetriever.BM25)，使本例进入指定业务状态。
        when(store.search(any(), any())).thenReturn(new KnowledgeSearchPage(List.of(), 0, true,
                KnowledgeSearchRetriever.BM25));

        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = service.search(contract, new KnowledgeHybridSearchQuery("售后", null, null));

        // 断言安全降级原因（result.degradation()）：等于 Degradation.EMBEDDING_UNAVAILABLE。
        assertThat(result.degradation()).isEqualTo(Degradation.EMBEDDING_UNAVAILABLE);
        // 断言语义候选（result.semanticHits()）：为空集合。
        assertThat(result.semanticHits()).isEmpty();
        // 确认发生执行检索。
        org.mockito.Mockito.verify(store).search(any(), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 真实 KNN 索引故障必须整体报知识搜索不可用，不能标成模型降级。
    void physicalVectorSearchFailureIsUnavailableRatherThanAFalseEmbeddingFallback() {
        // 预设查询已验证生效知识版本白名单返回 List.of("20")，使本例进入指定业务状态。
        when(scope.findVerifiedActiveVersionIds(null, null, 10_000)).thenReturn(List.of("20"));
        // 预设为查询或商品正文生成向量返回 List.of(new EmbeddingVector(0, List.of(0.9, 0.1)))，使本例进入指定业务状态。
        when(embedding.embed(any())).thenReturn(List.of(new EmbeddingVector(0, List.of(0.9, 0.1))));
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(any(), any())).thenAnswer(invocation -> {
            // 保存 query：知识检索路、生效版本白名单及商品范围，来自调用 invocation.getArgument(1)。
            KnowledgeSearchQuery query = invocation.getArgument(1);
            // 仅当 query.vectorQuery() 成立时执行本测试的条件分支。
            if (query.vectorQuery()) {
                // 抛出本用例故意设置的异常；若执行到这里，后续断言将核对它被正确中止或映射。
                throw new KnowledgeSearchUnavailableException();
            }
            // 返回构造KnowledgeSearchPage得到的测试数据或业务结果。
            return new KnowledgeSearchPage(List.of(), 0, true, KnowledgeSearchRetriever.BM25);
        });

        // 断言执行检索会抛出异常 KnowledgeSearchUnavailableException。
        assertThatThrownBy(() -> service.search(contract,
                new KnowledgeHybridSearchQuery("售后", null, null)))
                .isInstanceOf(KnowledgeSearchUnavailableException.class)
                .hasMessage("Knowledge search is temporarily unavailable.");
    }

    // 构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
    private static KnowledgeSearchHit hit(String versionId, String chunkId, double score,
            KnowledgeSearchRetriever retriever) {
        // 返回构造知识来源、版本、分块、正文哈希、页码与检索路分数得到的测试数据或业务结果。
        return new KnowledgeSearchHit("10", versionId, chunkId, "3", 1, 1,
                com.example.smartmall.search.domain.KnowledgeIndexDocument.sha256("知识内容"),
                "知识内容", score, retriever);
    }
}
