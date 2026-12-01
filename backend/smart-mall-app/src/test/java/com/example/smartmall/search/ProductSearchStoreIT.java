// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入ES Java 客户端。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 ES 客户端的 JacksonJsonpMapper，用于构造请求或实际响应。
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
// 引入连接临时 ES 的 HTTP 传输层。
import co.elastic.clients.transport.rest_client.RestClientTransport;
// 引入独立测试部署与索引命名空间前缀。
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
// 引入公开商品索引字段、SKU 汇总、业务版本与向量。
import com.example.smartmall.search.domain.ProductIndexDocument;
// 引入输入批次位置与合成浮点向量。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入BM25 与 KNN 双路商品检索编排。
import com.example.smartmall.search.application.HybridProductSearchService;
// 引入双路搜索文本、相同过滤条件和最终分页。
import com.example.smartmall.search.domain.HybridProductSearchQuery;
// 引入融合商品、双路候选统计、降级及耗时。
import com.example.smartmall.search.domain.HybridProductSearchResult;
// 引入单路搜索文本或向量、过滤、排序与分页条件。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入 ProductSearchSort，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.ProductSearchSort;
// 引入 ProductSearchUnavailableException，模拟或核对失败分支的异常语义。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入 ElasticsearchProductIndexStore，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexStore;
// 引入 ElasticsearchProductSearchStore，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ElasticsearchProductSearchStore;
// 引入商品索引版本、固定维度和中文分词策略。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
// 引入商品物理索引准备和读别名管理。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入搜索总超时、有界线程数和等待队列容量。
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
// 引入 BigDecimal，支持测试所需的标准库操作。
import java.math.BigDecimal;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 引入 LocalDateTime 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDateTime;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入集合或可选值工具 Map，组织候选、查询条件和测试数据。
import java.util.Map;
// 引入并发安全的测试计数器。
import java.util.concurrent.atomic.AtomicInteger;
// 引入并发工具 Executors，确定性控制线程、计数或任务期限。
import java.util.concurrent.Executors;
// 引入 HttpHost，作为本测试使用的业务类型或辅助工具。
import org.apache.http.HttpHost;
// 引入 ES 客户端的 RestClient，用于构造请求或实际响应。
import org.elasticsearch.client.RestClient;
// 引入 JUnit 的 AfterAll，用于注册测试或表达预期结果。
import org.junit.jupiter.api.AfterAll;
// 引入 JUnit 的 BeforeAll，用于注册测试或表达预期结果。
import org.junit.jupiter.api.BeforeAll;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入Spring Data 索引与 mapping 操作器。
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
// 引入隔离的临时 Elasticsearch 测试容器。
import org.testcontainers.containers.GenericContainer;
// 引入 Testcontainers 的 Wait，用于隔离并管理临时 ES 测试容器。
import org.testcontainers.containers.wait.strategy.Wait;
// 引入 Testcontainers 的 Container，用于隔离并管理临时 ES 测试容器。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers 的 Testcontainers，用于隔离并管理临时 ES 测试容器。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Synthetic vectors validate the search read model; no external model is called. */
// 由 Testcontainers 管理临时 ES 容器的测试生命周期。
@Testcontainers
// 在临时 Elasticsearch 中验证 BM25、KNN、融合与价格排序；使用合成向量。
class ProductSearchStoreIT {
    // 声明此容器由测试框架统一启动和停止。
    @Container
    // 构造 ES：隔离的临时 Elasticsearch 测试容器，数据由本用例固定。
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 构造 SEQUENCE：并发安全的测试计数器，数据由本用例固定。
    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    // 声明 transport，由用例初始化为连接临时 ES 的 HTTP 传输层。
    private static RestClientTransport transport;
    // 声明 client，由用例初始化为ES Java 客户端。
    private static ElasticsearchClient client;

    // 全部容器用例开始前建立一次 ES 客户端连接。
    @BeforeAll
    // 在临时测试容器就绪后建立 ES 传输层、客户端及需要的 Spring Data 操作对象。
    static void connect() {
        // 初始化 transport 为连接临时 ES 的 HTTP 传输层，仅连接本测试的受控依赖。
        transport = new RestClientTransport(RestClient.builder(new HttpHost(ES.getHost(), ES.getMappedPort(9200)))
                .build(), new JacksonJsonpMapper());
        // 初始化 client 为ES Java 客户端，仅连接本测试的受控依赖。
        client = new ElasticsearchClient(transport);
    }

    // 全部容器用例结束后关闭本测试的传输层。
    @AfterAll
    // 释放本测试创建的 ES 连接或工作线程；并发用例按具体断言检查线程和中断状态。
    static void close() throws Exception {
        // 只有传输层已成功创建才关闭它，避免初始化失败后的空引用。
        if (transport != null) {
            // 关闭本测试创建的 ES 传输层或资源，释放底层 HTTP 连接。
            transport.close();
        }
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 真实 BM25 查询走发布读别名，核对分类祖先、品牌、价格、库存和下架过滤。
    void bm25SearchAppliesPublishedAliasAndStructuredFilters() {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 保存 writer：构造ElasticsearchProductIndexStore。
        var writer = new ElasticsearchProductIndexStore(client);
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("100", "无线耳机", "7", "9", true, 0.1, 0.2));
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("101", "有线耳机", "8", "9", false, 0.2, 0.1));
        // 触发切换已验证索引的读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.switchReadAlias(null);
        // 保存 result：构造ElasticsearchProductSearchStore。
        var result = new ElasticsearchProductSearchStore(client).search(contract,
                new ProductSearchQuery("耳机", "1", "9", new BigDecimal("50"), new BigDecimal("120"), true,
                        1, 20, List.of()));
        // 断言总命中数（result.total()）：等于 1。
        assertThat(result.total()).isEqualTo(1);
        // 断言总数精确标记（result.totalIsExact()）：为真。
        assertThat(result.totalIsExact()).isTrue();
        // 断言结果条目（result.items()）所提取的 item -> item.productId()：按顺序恰好包含 "100"。
        assertThat(result.items()).extracting(item -> item.productId()).containsExactly("100");
        // 保存 search：构造ElasticsearchProductSearchStore。
        var search = new ElasticsearchProductSearchStore(client);
        // 断言结果条目（search.search(contract, new ProductSearchQuery("耳机", null, null, null, new BigDecimal("98"), f…）：为空集合。
        assertThat(search.search(contract, new ProductSearchQuery("耳机", null, null,
                null, new BigDecimal("98"), false, 1, 20, List.of())).items()).isEmpty();
        // 断言结果条目（search.search(contract, new ProductSearchQuery("耳机", null, "8", null, null, false, 1, 20, List…）：为空集合。
        assertThat(search.search(contract, new ProductSearchQuery("耳机", null, "8",
                null, null, false, 1, 20, List.of())).items()).isEmpty();
        // 断言总命中数（search.search(contract, new ProductSearchQuery("耳机", null, null, null, null, false, 1, 20, Lis…）：等于 2。
        assertThat(search.search(contract, new ProductSearchQuery("耳机", null, null,
                null, null, false, 1, 20, List.of(), ProductSearchSort.RELEVANCE, "品牌")).total()).isEqualTo(2);
        // 断言结果条目（search.search(contract, new ProductSearchQuery("耳机", null, null, null, null, false, 1, 20, Lis…）：为空集合。
        assertThat(search.search(contract, new ProductSearchQuery("耳机", null, null,
                null, null, false, 1, 20, List.of(), ProductSearchSort.RELEVANCE, "不存在的品牌")).items()).isEmpty();
        // 向临时物理索引写入下架墓碑，供后续真实搜索过滤与排序断言。
        writer.delete(contract, "100", 2);
        // 断言结果条目（search.search(contract, new ProductSearchQuery("耳机", "1", null, null, null, true, 1, 20, List.…）：为空集合。
        assertThat(search.search(contract, new ProductSearchQuery("耳机", "1", null,
                null, null, true, 1, 20, List.of())).items()).isEmpty();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 真实 KNN 搜索复用在售与库存过滤，候选总量不宣称精确全库计数。
    void knnSearchUsesTheSameOnSaleAndStockFilters() {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 保存 writer：构造ElasticsearchProductIndexStore。
        var writer = new ElasticsearchProductIndexStore(client);
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("200", "蓝牙音箱", "10", "11", true, 0.9, 0.1));
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("201", "蓝牙音箱停产", "10", "11", false, 0.1, 0.9));
        // 触发切换已验证索引的读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.switchReadAlias(null);
        // 保存 result：构造ElasticsearchProductSearchStore。
        var result = new ElasticsearchProductSearchStore(client).search(contract,
                new ProductSearchQuery("", "1", "11", new BigDecimal("99"), new BigDecimal("99"), true,
                        1, 20, List.of(0.9, 0.1)));
        // 断言总命中数（result.total()）：等于 1。
        assertThat(result.total()).isEqualTo(1);
        // 断言总数精确标记（result.totalIsExact()）：为假。
        assertThat(result.totalIsExact()).isFalse();
        // 断言结果条目（result.items()）所提取的 item -> item.productId()：按顺序恰好包含 "200"。
        assertThat(result.items()).extracting(item -> item.productId()).containsExactly("200");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 关键词和向量翻页保持候选总量稳定且页面商品不重复。
    void keywordAndVectorPagesKeepStableTotalsAndDistinctItems() {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 保存 writer：构造ElasticsearchProductIndexStore。
        var writer = new ElasticsearchProductIndexStore(client);
        // 遍历 int id = 300; id < 303; id++，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for (int id = 300; id < 303; id++) {
            // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
            writer.upsert(contract, document(Integer.toString(id), "无线耳机", "7", "9", true, 0.1, 0.2));
        }
        // 触发切换已验证索引的读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.switchReadAlias(null);
        // 保存 search：构造ElasticsearchProductSearchStore。
        var search = new ElasticsearchProductSearchStore(client);
        // 执行执行检索并保存first，后续核对真实返回字段与当前场景预期。
        var first = search.search(contract, new ProductSearchQuery("耳机", null, null,
                null, null, false, 1, 1, List.of()));
        // 执行执行检索并保存second，后续核对真实返回字段与当前场景预期。
        var second = search.search(contract, new ProductSearchQuery("耳机", null, null,
                null, null, false, 2, 1, List.of()));
        // 断言总命中数（first.total()）：等于 3。
        assertThat(first.total()).isEqualTo(3);
        // 断言总命中数（second.total()）：等于 3。
        assertThat(second.total()).isEqualTo(3);
        // 断言结果条目的商品标识（first.items().getFirst().productId()）：等于 "300"。
        assertThat(first.items().getFirst().productId()).isEqualTo("300");
        // 断言结果条目的商品标识（second.items().getFirst().productId()）：等于 "301"。
        assertThat(second.items().getFirst().productId()).isEqualTo("301");
        // 执行执行检索并保存vectors，后续核对真实返回字段与当前场景预期。
        var vectors = search.search(contract, new ProductSearchQuery("", null, null,
                null, null, false, 2, 1, List.of(0.1, 0.2)));
        // 断言总命中数（vectors.total()）：等于 3。
        assertThat(vectors.total()).isEqualTo(3);
        // 断言结果条目的商品标识（vectors.items().getFirst().productId()）：等于 "301"。
        assertThat(vectors.items().getFirst().productId()).isEqualTo("301");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 真实 ES 两路召回从读别名融合，排除无货商品并保留双路排名贡献。
    void hybridOrchestrationFusesRealKeywordAndKnnResultsFromThePublishedAlias() throws Exception {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 保存 writer：构造ElasticsearchProductIndexStore。
        var writer = new ElasticsearchProductIndexStore(client);
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("500", "无线耳机", "7", "9", true, 0.9, 0.1));
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("501", "有线耳机", "7", "9", true, 0.1, 0.9));
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("502", "降噪头戴设备", "7", "9", true, 0.8, 0.2));
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("503", "无线耳机无货", "7", "9", false, 0.9, 0.1));
        // 触发切换已验证索引的读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.switchReadAlias(null);
        // 在受控资源/异常边界内运行测试，确保 ES 客户端或线程池即使断言失败也能释放。
        try (var executor = Executors.newFixedThreadPool(2)) {
            // 用本例的受控依赖组装 service，测试BM25 与 KNN 双路商品检索编排的实际实现。
            var service = new HybridProductSearchService(new ElasticsearchProductSearchStore(client),
                    texts -> List.of(new EmbeddingVector(0, List.of(0.9, 0.1))), executor,
                    new ProductSearchExecutionProperties(Duration.ofSeconds(4), 2, 2));
            // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
            var result = service.search(contract, new HybridProductSearchQuery("耳机", "1", "9",
                    new BigDecimal("99"), new BigDecimal("99"), true, 1, 20));
            // 断言实际检索模式（result.mode()）：等于 HybridProductSearchResult.Mode.HYBRID。
            assertThat(result.mode()).isEqualTo(HybridProductSearchResult.Mode.HYBRID);
            // 断言关键词路全匹配计数（result.bm25Total()）：等于 2。
            assertThat(result.bm25Total()).isEqualTo(2);
            // 断言融合窗口候选总数（result.candidateTotal()）：等于 3。
            assertThat(result.candidateTotal()).isEqualTo(3);
            // 断言结果条目（result.items()）所提取的 hit -> hit.product().productId()：忽略顺序恰好包含 "500", "501", "502"。
            assertThat(result.items()).extracting(hit -> hit.product().productId())
                    .containsExactlyInAnyOrder("500", "501", "502");
            // 断言结果条目的商品标识（result.items().getFirst().product().productId()）：等于 "500"。
            assertThat(result.items().getFirst().product().productId()).isEqualTo("500");
            // 断言结果条目的RRF 排名贡献（result.items().getFirst().contributions()）：数量为 2。
            assertThat(result.items().getFirst().contributions()).hasSize(2);
            // 断言总数精确标记（result.totalIsExact()）：为假。
            assertThat(result.totalIsExact()).isFalse();
        }
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 关键词价格排序对完整匹配集合先按最低价排序再分页，同价结果稳定。
    void keywordPriceOrderUsesMinimumPriceOverTheWholeMatchSetBeforePagination() {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 保存 writer：构造ElasticsearchProductIndexStore。
        var writer = new ElasticsearchProductIndexStore(client);
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("600", "无线耳机", "7", "9", true, 0.9, 0.1,
                new BigDecimal("120.00")));
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("601", "无线耳机", "7", "9", true, 0.9, 0.1,
                new BigDecimal("50.00")));
        // 向临时物理索引写入带版本保护的公开商品夹具，供后续真实搜索过滤与排序断言。
        writer.upsert(contract, document("602", "无线耳机", "7", "9", true, 0.9, 0.1,
                new BigDecimal("50.00")));
        // 触发切换已验证索引的读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.switchReadAlias(null);
        // 保存 store：构造ElasticsearchProductSearchStore。
        var store = new ElasticsearchProductSearchStore(client);
        // 执行执行检索并保存first，后续核对真实返回字段与当前场景预期。
        var first = store.search(contract, new ProductSearchQuery("耳机", null, null, null, null,
                false, 1, 1, List.of(), ProductSearchSort.PRICE_ASC));
        // 执行执行检索并保存second，后续核对真实返回字段与当前场景预期。
        var second = store.search(contract, new ProductSearchQuery("耳机", null, null, null, null,
                false, 2, 1, List.of(), ProductSearchSort.PRICE_ASC));
        // 执行执行检索并保存descending，后续核对真实返回字段与当前场景预期。
        var descending = store.search(contract, new ProductSearchQuery("耳机", null, null, null, null,
                false, 1, 20, List.of(), ProductSearchSort.PRICE_DESC));
        // 断言总命中数（first.total()）：等于 3；等于 second.total()。
        assertThat(first.total()).isEqualTo(3).isEqualTo(second.total());
        // 断言总数精确标记（first.totalIsExact()）：为真。
        assertThat(first.totalIsExact()).isTrue();
        // 断言结果条目的商品标识（first.items().getFirst().productId()）：等于 "601"。
        assertThat(first.items().getFirst().productId()).isEqualTo("601");
        // 断言结果条目的商品标识（second.items().getFirst().productId()）：等于 "602"。
        assertThat(second.items().getFirst().productId()).isEqualTo("602");
        // 断言结果条目的商品最低价（first.items().getFirst().priceMin()）：数值等于 "50.00"。
        assertThat(first.items().getFirst().priceMin()).isEqualByComparingTo("50.00");
        // 断言结果条目（descending.items()）所提取的 item -> item.productId()：按顺序恰好包含 "600", "601", "602"。
        assertThat(descending.items()).extracting(item -> item.productId()).containsExactly("600", "601", "602");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 商品读别名未发布时报告搜索不可用，不能直接读取物理索引。
    void missingReadAliasFailsWithoutReadingUnpublishedPhysicalIndex() {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 向临时物理商品索引写入公开夹具，但不发布别名，以验证未发布索引不可被搜索入口读取。
        new ElasticsearchProductIndexStore(client).upsert(contract,
                document("400", "无线耳机", "7", "9", true, 0.1, 0.2));
        // 断言构造ElasticsearchProductSearchStore会抛出异常 ProductSearchUnavailableException。
        assertThatThrownBy(() -> new ElasticsearchProductSearchStore(client).search(contract,
                new ProductSearchQuery("耳机", null, null, null, null, false, 1, 20, List.of())))
                .isInstanceOf(ProductSearchUnavailableException.class)
                .hasMessage("Product search is temporarily unavailable.");
    }

    // 创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
    private static ProductSearchIndexProvisioner provisioner() {
        // 返回构造商品物理索引准备和读别名管理得到的测试数据或业务结果。
        return new ProductSearchIndexProvisioner(new ElasticsearchTemplate(client),
                new DeploymentResourceProperties("test", "test", "test", "product-search-it-" + SEQUENCE.incrementAndGet()),
                new ProductSearchIndexProperties(1, 2, null));
    }

    // 构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型。
    private static ProductIndexDocument document(String id, String title, String category, String brand,
            boolean stock, double first, double second) {
        // 返回构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型得到的测试数据或业务结果。
        return document(id, title, category, brand, stock, first, second, new BigDecimal("99.00"));
    }

    // 构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型。
    private static ProductIndexDocument document(String id, String title, String category, String brand,
            boolean stock, double first, double second, BigDecimal price) {
        // 返回构造公开商品索引字段、SKU 汇总、业务版本与向量得到的测试数据或业务结果。
        return new ProductIndexDocument(id, "P-" + id, title, "副标题", List.of("高品质"), "商品说明",
                brand, "品牌", category, List.of("1", category), List.of(), List.of(new ProductIndexDocument.SkuSummary(
                        id, "SKU-" + id, price, Map.of())), price,
                price, stock, "ON_SALE", 1, LocalDateTime.of(2026, 10, 12, 12, 0),
                List.of(first, second));
    }
}
