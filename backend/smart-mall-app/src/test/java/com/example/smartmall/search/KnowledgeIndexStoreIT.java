// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 JUnit 的 assertEquals，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 JUnit 的 assertFalse，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertFalse;
// 引入 JUnit 的 assertThrows，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 JUnit 的 assertTrue，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertTrue;

// 引入ES Java 客户端。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 ES 客户端的 Refresh，用于构造请求或实际响应。
import co.elastic.clients.elasticsearch._types.Refresh;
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
// 引入同一知识版本的精确分块快照。
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
// 引入 ElasticsearchKnowledgeIndexStore，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ElasticsearchKnowledgeIndexStore;
// 引入知识索引版本、固定维度和分词器。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProperties;
// 引入知识索引准备和发布别名管理。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入 Jackson 的 JsonNode，构造或读取测试 JSON 投影。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入集合或可选值工具 Map，组织候选、查询条件和测试数据。
import java.util.Map;
// 引入并发安全的测试计数器。
import java.util.concurrent.atomic.AtomicInteger;
// 引入集合或可选值工具 IntStream，组织候选、查询条件和测试数据。
import java.util.stream.IntStream;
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
// 引入 JUnit 的 ParameterizedTest，用于注册测试或表达预期结果。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 JUnit 的 ValueSource，用于注册测试或表达预期结果。
import org.junit.jupiter.params.provider.ValueSource;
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

/** Synthetic vectors verify the ES pipeline only; these are not real provider acceptance tests. */
// 由 Testcontainers 管理临时 ES 容器的测试生命周期。
@Testcontainers
// 使用合成向量验证知识索引批量写入、幂等和完整性回读，不调用真实模型。
class KnowledgeIndexStoreIT {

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
        transport = new RestClientTransport(RestClient.builder(new HttpHost(ES.getHost(),
                ES.getMappedPort(9200))).build(), new JacksonJsonpMapper());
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
            transport.close(); } }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 多批写入分块后可幂等重放，不产生重复文档且不自动发布读别名。
    void writesMultipleBatchesAndReplaysWithoutDuplicatesOrPublishing() throws Exception {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 用本例的受控依赖组装 service，测试KnowledgeIndexingService的实际实现。
        var service = new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client));
        // 保存 documents：调用 IntStream.rangeClosed(1, 205).mapToObj(KnowledgeIndexStoreIT::document).toList()。
        var documents = IntStream.rangeClosed(1, 205).mapToObj(KnowledgeIndexStoreIT::document).toList();
        // 执行先写入知识分块再回读核验并保存first，后续核对真实返回字段与当前场景预期。
        var first = service.writeAndVerify(documents);
        // 断言service.writeAndVerify(documents)等于 first。
        assertEquals(first, service.writeAndVerify(documents));
        // 断言文档数量的实际请求的物理索引的文档数量（client.count(request -> request.index(first.physicalIndex())).count()）等于 205。
        assertEquals(205, client.count(request -> request.index(first.physicalIndex())).count());
        // 断言稳定读别名的值（client.indices().existsAlias(request -> request.name(provisioner.configuredContract().readAlia…）为假。
        assertFalse(client.indices().existsAlias(request -> request.name(provisioner.configuredContract().readAlias())).value());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 已验证物理索引支持中文 BM25 与 KNN 读取，核对写入后实际搜索链路。
    void chineseBm25AndKnnCanReadVerifiedPhysicalIndex() throws Exception {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 保存 store：构造ElasticsearchKnowledgeIndexStore。
        var store = new ElasticsearchKnowledgeIndexStore(client);
        // 用本例的受控依赖组装 write，测试KnowledgeIndexingService的实际实现。
        var write = new KnowledgeIndexingService(provisioner, store).writeAndVerify(List.of(document(1)));
        // 执行执行检索并保存keywords，后续核对真实返回字段与当前场景预期。
        var keywords = client.search(request -> request.index(write.physicalIndex())
                .query(query -> query.match(match -> match.field("content").query("售后"))), JsonNode.class);
        // 断言每页上限（keywords.hits().hits().size()）等于 1。
        assertEquals(1, keywords.hits().hits().size());
        // 执行执行检索并保存vectors，后续核对真实返回字段与当前场景预期。
        var vectors = client.search(request -> request.index(write.physicalIndex()).knn(knn -> knn
                .field("embedding").queryVector(List.of(0.1f, 0.2f)).k(1).numCandidates(10)), JsonNode.class);
        // 断言对外标识（vectors.hits().hits().getFirst().id()）等于 "2:1"。
        assertEquals("2:1", vectors.hits().hits().getFirst().id());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 不可变分块 ID 已有不同正文时核验失败，不能覆盖旧内容。
    void immutableIdConflictWithDifferentContentFailsVerificationWithoutOverwriting() throws Exception {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 用本例的受控依赖组装 service，测试KnowledgeIndexingService的实际实现。
        var service = new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client));
        // 执行先写入知识分块再回读核验并保存write，后续核对真实返回字段与当前场景预期。
        var write = service.writeAndVerify(List.of(document(1)));
        // 固定 replacement 的测试输入为 "不应该覆盖原始知识"，保证边界条件可重复。
        String replacement = "不应该覆盖原始知识";
        // 构造 changed：正文与 SHA-256 绑定的知识分块及向量，数据由本用例固定。
        var changed = new KnowledgeIndexDocument("1", "2", "3", 1, 1, 1,
                KnowledgeIndexDocument.sha256(replacement), replacement, List.of(0.1, 0.2));
        // 断言先写入知识分块再回读核验会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, () -> service.writeAndVerify(List.of(changed)));
        // 断言实际请求的物理索引的对外标识（client.get(request -> request.index(write.physicalIndex()) .id("2:1"), JsonNode.class).source(…）等于 document(1).content()。
        assertEquals(document(1).content(), client.get(request -> request.index(write.physicalIndex())
                .id("2:1"), JsonNode.class).source().path("content").textValue());
    }

    // 对多组边界输入重复验证同一业务约束。
    @ParameterizedTest
    // 列出非法格式或 mapping 缺陷的参数化输入。
    @ValueSource(strings = {"contentHash", "content", "pageFrom", "sourceId", "embedding"})
    // 回读正文、元数据或向量被篡改时核验失败，不能给出成功收据。
    void rejectsReadBackCorruption(String field) throws Exception {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 保存 store：构造ElasticsearchKnowledgeIndexStore。
        var store = new ElasticsearchKnowledgeIndexStore(client);
        // 构造 snapshot：同一知识版本的精确分块快照，数据由本用例固定。
        var snapshot = new KnowledgeIndexSnapshot(List.of(document(1)));
        // 触发写入并回读核验商品或知识索引，随后用真实返回值或依赖交互核对本用例规则。
        store.write(contract, snapshot);
        // 保存 value：值，来自调用 switch (field) {。
        Object value = switch (field) {
            // 为 "pageFrom" 构造对应不兼容字段或固定故障。
            case "pageFrom" -> 9;
            // 为 "embedding" 构造对应不兼容字段或固定故障。
            case "embedding" -> List.of(0.3, 0.4);
            // 未定义的测试缺陷直接报错，避免测试默默跳过非法分支。
            default -> "tampered";
        };
        // 故意修改临时索引中的测试文档 client.update(request -> request.index(contract.physicalIndexName()).id("2:1") .doc(Map.of(field, value)).refresh(Refresh.Tr…，验证回读完整性检查可发现篡改。
        client.update(request -> request.index(contract.physicalIndexName()).id("2:1")
                .doc(Map.of(field, value)).refresh(Refresh.True), JsonNode.class);
        // 确认发生回读核验索引完整性。
        assertThrows(IllegalStateException.class, () -> store.verify(contract, snapshot));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 核验要求某知识版本的分块集合精确匹配，缺块和多块都不能通过。
    void rejectsMissingAndExtraVersionChunks() throws Exception {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 保存 store：构造ElasticsearchKnowledgeIndexStore。
        var store = new ElasticsearchKnowledgeIndexStore(client);
        // 触发写入并回读核验商品或知识索引，随后用真实返回值或依赖交互核对本用例规则。
        store.write(contract, new KnowledgeIndexSnapshot(List.of(document(1), document(2))));
        // 确认发生回读核验索引完整性。
        assertThrows(IllegalStateException.class,
                () -> store.verify(contract, new KnowledgeIndexSnapshot(List.of(document(1)))));
        // 删除临时索引中的指定测试分块，构造知识版本缺块以验证精确集合核验。
        client.delete(request -> request.index(contract.physicalIndexName()).id("2:2").refresh(Refresh.True));
        // 确认发生回读核验索引完整性。
        assertThrows(IllegalStateException.class, () -> store.verify(contract,
                new KnowledgeIndexSnapshot(List.of(document(1), document(2)))));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 输入向量维度不匹配时在建索引前失败。
    void wrongDimensionFailsBeforeCreatingIndex() throws Exception {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 固定 content 的测试输入为 "商品说明"，保证边界条件可重复。
        String content = "商品说明";
        // 构造 invalid：正文与 SHA-256 绑定的知识分块及向量，数据由本用例固定。
        var invalid = new KnowledgeIndexDocument("1", "2", null, 1, null, null,
                KnowledgeIndexDocument.sha256(content), content, List.of(0.1));
        // 断言构造KnowledgeIndexingService会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeIndexingService(provisioner,
                new ElasticsearchKnowledgeIndexStore(client)).writeAndVerify(List.of(invalid)));
        // 断言实际请求的物理索引的带代际的物理索引名的值（client.indices().exists(request -> request.index(provisioner.configuredContract() .physicalInd…）为假。
        assertFalse(client.indices().exists(request -> request.index(provisioner.configuredContract()
                .physicalIndexName())).value());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 知识分块允许没有商品绑定和页码，合法可选字段不妨碍写入核验。
    void optionalProductAndPagesAreSupported() {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner();
        // 保存 original：构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型。
        var original = document(1);
        // 构造 doc：正文与 SHA-256 绑定的知识分块及向量，数据由本用例固定。
        var doc = new KnowledgeIndexDocument("1", "2", null, 1, null, null,
                original.contentHash(), original.content(), original.embedding());
        // 断言已核验分块数（new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client)) .write…）等于 1。
        assertEquals(1, new KnowledgeIndexingService(provisioner, new ElasticsearchKnowledgeIndexStore(client))
                .writeAndVerify(List.of(doc)).chunkCount());
    }

    // 创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
    private static KnowledgeSearchIndexProvisioner provisioner() {
        // 返回构造知识索引准备和发布别名管理得到的测试数据或业务结果。
        return new KnowledgeSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", "bulk-it-" + SEQUENCE.incrementAndGet()),
                new KnowledgeSearchIndexProperties(1, 2, "ik_smart"));
    }

    // 构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型。
    private static KnowledgeIndexDocument document(int no) {
        // 固定 content 的测试输入为 "智能商城商品售后政策说明 " + no，保证边界条件可重复。
        String content = "智能商城商品售后政策说明 " + no;
        // 返回构造正文与 SHA-256 绑定的知识分块及向量得到的测试数据或业务结果。
        return new KnowledgeIndexDocument("1", "2", "3", no, 1, 1,
                KnowledgeIndexDocument.sha256(content), content, List.of(0.1, 0.2));
    }
}
