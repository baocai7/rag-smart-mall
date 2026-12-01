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
// 引入 KnowledgeIndexingService，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.application.KnowledgeIndexingService;
// 引入正文与 SHA-256 绑定的知识分块及向量。
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
// 引入知识索引版本、向量维度和分词器契约。
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
// 引入知识检索路、生效版本白名单及商品范围。
import com.example.smartmall.search.domain.KnowledgeSearchQuery;
// 引入 KnowledgeSearchUnavailableException，模拟或核对失败分支的异常语义。
import com.example.smartmall.search.domain.KnowledgeSearchUnavailableException;
// 引入 ElasticsearchKnowledgeIndexStore，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ElasticsearchKnowledgeIndexStore;
// 引入 ElasticsearchKnowledgeSearchStore，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ElasticsearchKnowledgeSearchStore;
// 引入知识索引版本、固定维度和分词器。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProperties;
// 引入知识索引准备和发布别名管理。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入并发安全的测试计数器。
import java.util.concurrent.atomic.AtomicInteger;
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

/** Synthetic vectors validate the published knowledge read alias; no provider is called. */
// 由 Testcontainers 管理临时 ES 容器的测试生命周期。
@Testcontainers
// 使用合成向量验证已发布知识读别名及生效版本、商品过滤，不调用模型。
class KnowledgeSearchStoreIT {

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
    // 声明 operations，由用例初始化为Spring Data 索引与 mapping 操作器。
    private static ElasticsearchTemplate operations;

    // 全部容器用例开始前建立一次 ES 客户端连接。
    @BeforeAll
    // 在临时测试容器就绪后建立 ES 传输层、客户端及需要的 Spring Data 操作对象。
    static void connect() {
        // 初始化 transport 为连接临时 ES 的 HTTP 传输层，仅连接本测试的受控依赖。
        transport = new RestClientTransport(RestClient.builder(
                new HttpHost(ES.getHost(), ES.getMappedPort(9200))).build(), new JacksonJsonpMapper());
        // 初始化 client 为ES Java 客户端，仅连接本测试的受控依赖。
        client = new ElasticsearchClient(transport);
        // 初始化 operations 为Spring Data 索引与 mapping 操作器，仅连接本测试的受控依赖。
        operations = new ElasticsearchTemplate(client);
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
    // BM25 和 KNN 都只查已发布别名，并应用生效版本与商品过滤。
    void searchesPublishedAliasWithVersionAndProductFiltersOnBothRoutes() {
        // 保存 provisioner：知识索引准备和发布别名管理，来自创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        KnowledgeSearchIndexProvisioner provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        KnowledgeSearchIndexContract contract = provisioner.provision();
        // 保存 writer：构造ElasticsearchKnowledgeIndexStore。
        var writer = new ElasticsearchKnowledgeIndexStore(client);
        // 用本例的受控依赖组装 indexing，测试KnowledgeIndexingService的实际实现。
        var indexing = new KnowledgeIndexingService(provisioner, writer);
        // 触发先写入知识分块再回读核验，随后用真实返回值或依赖交互核对本用例规则。
        indexing.writeAndVerify(List.of(
                document("2", "3", 1, "售后政策支持七天无理由", 0.9, 0.1),
                document("2", "3", 2, "连接方式支持蓝牙", 0.8, 0.2)));
        // 触发先写入知识分块再回读核验，随后用真实返回值或依赖交互核对本用例规则。
        indexing.writeAndVerify(List.of(document("3", "4", 1, "另一商品说明", 0.1, 0.9)));
        // 触发先写入知识分块再回读核验，随后用真实返回值或依赖交互核对本用例规则。
        indexing.writeAndVerify(List.of(document("4", null, 1, "通用退换货说明", 0.7, 0.3)));
        // 触发切换已验证索引的读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.switchReadAlias(null);

        // 保存 store：构造ElasticsearchKnowledgeSearchStore。
        var store = new ElasticsearchKnowledgeSearchStore(client);
        // 执行执行检索并保存keyword，后续核对真实返回字段与当前场景预期。
        var keyword = store.search(contract, KnowledgeSearchQuery.keyword("售后", "1", "3",
                List.of("2"), 10));
        // 执行执行检索并保存vector，后续核对真实返回字段与当前场景预期。
        var vector = store.search(contract, KnowledgeSearchQuery.vector(List.of(0.9, 0.1), null, "3",
                List.of("2", "3", "4"), 10));

        // 断言结果条目（keyword.items()）所提取的 item -> item.chunkId()：按顺序恰好包含 "2:1"。
        assertThat(keyword.items()).extracting(item -> item.chunkId()).containsExactly("2:1");
        // 断言结果条目（vector.items()）所提取的 item -> item.chunkId()：按顺序恰好包含 "2:1", "2:2", "4:1"。
        assertThat(vector.items()).extracting(item -> item.chunkId()).containsExactly("2:1", "2:2", "4:1");
        // 断言结果条目（keyword.items()）：全部条目满足 item -> item.sourceId().equals("1") && item.productId().equals("3")。
        assertThat(keyword.items()).allMatch(item -> item.sourceId().equals("1")
                && item.productId().equals("3"));
        // 断言结果条目（vector.items()）：全部条目满足 item -> item.retriever() == com.example.smartmall.search.domain.KnowledgeSearchRetriever.KNN。
        assertThat(vector.items()).allMatch(item -> item.retriever()
                == com.example.smartmall.search.domain.KnowledgeSearchRetriever.KNN);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 物理索引已有分块也不能绕过生效版本白名单读取。
    void activeVersionWhiteListCannotReadUnpublishedPhysicalDocuments() {
        // 保存 provisioner：知识索引准备和发布别名管理，来自创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        KnowledgeSearchIndexProvisioner provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        KnowledgeSearchIndexContract contract = provisioner.provision();
        // 对临时知识索引执行真实写入与回读核验，准备发布过滤测试的分块集合。
        new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client))
                .writeAndVerify(List.of(document("2", "3", 1, "只有版本二可见", 0.9, 0.1)));
        // 触发切换已验证索引的读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.switchReadAlias(null);

        // 保存 result：构造ElasticsearchKnowledgeSearchStore。
        var result = new ElasticsearchKnowledgeSearchStore(client).search(contract,
                KnowledgeSearchQuery.keyword("版本", "1", "3", List.of("999"), 10));

        // 断言结果条目（result.items()）：为空集合。
        assertThat(result.items()).isEmpty();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 知识读别名缺失时报不可用，不能直接读取未发布物理索引。
    void missingReadAliasFailsWithoutReadingPhysicalIndex() {
        // 保存 provisioner：知识索引准备和发布别名管理，来自创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        KnowledgeSearchIndexProvisioner provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        KnowledgeSearchIndexContract contract = provisioner.provision();
        // 对临时知识索引执行真实写入与回读核验，准备发布过滤测试的分块集合。
        new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client))
                .writeAndVerify(List.of(document("2", "3", 1, "尚未发布的物理索引", 0.9, 0.1)));

        // 断言构造ElasticsearchKnowledgeSearchStore会抛出异常 KnowledgeSearchUnavailableException。
        assertThatThrownBy(() -> new ElasticsearchKnowledgeSearchStore(client).search(contract,
                KnowledgeSearchQuery.keyword("物理", "1", "3", List.of("2"), 10)))
                .isInstanceOf(KnowledgeSearchUnavailableException.class)
                .hasMessage("Knowledge search is temporarily unavailable.");
    }

    // 创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
    private static KnowledgeSearchIndexProvisioner provisioner() {
        // 返回构造知识索引准备和发布别名管理得到的测试数据或业务结果。
        return new KnowledgeSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test",
                        "knowledge-search-it-" + SEQUENCE.incrementAndGet()),
                new KnowledgeSearchIndexProperties(1, 2, "ik_smart"));
    }

    // 构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型。
    private static KnowledgeIndexDocument document(String version, String product, int chunk,
            String content, double first, double second) {
        // 返回构造正文与 SHA-256 绑定的知识分块及向量得到的测试数据或业务结果。
        return new KnowledgeIndexDocument("1", version, product, chunk, 1, 1,
                KnowledgeIndexDocument.sha256(content), content, List.of(first, second));
    }
}
