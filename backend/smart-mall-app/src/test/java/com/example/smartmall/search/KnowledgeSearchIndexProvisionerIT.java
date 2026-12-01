// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 JUnit 的 assertEquals，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 JUnit 的 assertThrows，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 JUnit 的 assertTrue，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertTrue;

// 引入ES Java 客户端。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 ES 客户端的 JacksonJsonpMapper，用于构造请求或实际响应。
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
// 引入连接临时 ES 的 HTTP 传输层。
import co.elastic.clients.transport.rest_client.RestClientTransport;
// 引入独立测试部署与索引命名空间前缀。
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
// 引入知识索引版本、固定维度和分词器。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProperties;
// 引入知识索引准备和发布别名管理。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 引入集合或可选值工具 Map，组织候选、查询条件和测试数据。
import java.util.Map;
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
// 引入 Spring 的 Document，核对配置、事务、权限或数据访问行为。
import org.springframework.data.elasticsearch.core.document.Document;
// 引入 Spring 的 IndexCoordinates，核对配置、事务、权限或数据访问行为。
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
// 引入隔离的临时 Elasticsearch 测试容器。
import org.testcontainers.containers.GenericContainer;
// 引入 Testcontainers 的 Wait，用于隔离并管理临时 ES 测试容器。
import org.testcontainers.containers.wait.strategy.Wait;
// 引入 Testcontainers 的 Container，用于隔离并管理临时 ES 测试容器。
import org.testcontainers.junit.jupiter.Container;
// 引入 Testcontainers 的 Testcontainers，用于隔离并管理临时 ES 测试容器。
import org.testcontainers.junit.jupiter.Testcontainers;

/** All indices live in a disposable container, never the developer's existing ES volume. */
// 由 Testcontainers 管理临时 ES 容器的测试生命周期。
@Testcontainers
// 在临时 Elasticsearch 中验证知识 mapping、索引代际与读别名约束。
class KnowledgeSearchIndexProvisionerIT {

    // 声明此容器由测试框架统一启动和停止。
    @Container
    // 构造 ES：隔离的临时 Elasticsearch 测试容器，数据由本用例固定。
    private static final GenericContainer<?> ES = new GenericContainer<>(
            "docker.elastic.co/elasticsearch/elasticsearch:8.15.3")
            .withEnv("discovery.type", "single-node")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m")
            .withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

    // 声明 transport，由用例初始化为连接临时 ES 的 HTTP 传输层。
    private static RestClientTransport transport;
    // 声明 operations，由用例初始化为Spring Data 索引与 mapping 操作器。
    private static ElasticsearchTemplate operations;

    // 全部容器用例开始前建立一次 ES 客户端连接。
    @BeforeAll
    // 在临时测试容器就绪后建立 ES 传输层、客户端及需要的 Spring Data 操作对象。
    static void connect() {
        // 保存 rest：RestClient，来自构造HttpHost。
        RestClient rest = RestClient.builder(new HttpHost(ES.getHost(), ES.getMappedPort(9200))).build();
        // 初始化 transport 为连接临时 ES 的 HTTP 传输层，仅连接本测试的受控依赖。
        transport = new RestClientTransport(rest, new JacksonJsonpMapper());
        // 初始化 operations 为Spring Data 索引与 mapping 操作器，仅连接本测试的受控依赖。
        operations = new ElasticsearchTemplate(new ElasticsearchClient(transport));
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
    // 兼容 mapping 可重复准备复用，准备动作本身不发布知识读别名。
    void createsAndReusesRealMappingWithoutPublishingAlias() throws Exception {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner("mapping-valid", 1, 2, "standard");
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 断言provisioner.provision()等于 contract。
        assertEquals(contract, provisioner.provision());
        // 执行取得指定物理索引操作对象并保存indices，后续核对真实返回字段与当前场景预期。
        var indices = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        // 断言indices.exists()为真。
        assertTrue(indices.exists());
        // 断言稳定读别名的值（!new ElasticsearchClient(transport).indices() .existsAlias(request -> request.name(contract.re…）为真。
        assertTrue(!new ElasticsearchClient(transport).indices()
                .existsAlias(request -> request.name(contract.readAlias())).value());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 同代修改向量维度被拒绝，新代可使用新维度并保留旧物理索引。
    void rejectsDimensionChangeAndAllowsNewPhysicalVersion() {
        // 保存 first：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var first = provisioner("mapping-dims", 1, 2, "standard").provision();
        // 断言创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class,
                () -> provisioner("mapping-dims", 1, 3, "standard").provision());
        // 保存 second：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var second = provisioner("mapping-dims", 2, 3, "standard").provision();
        // 断言带代际的物理索引名（operations.indexOps(IndexCoordinates.of(first.physicalIndexName())).exists()）为真。
        assertTrue(operations.indexOps(IndexCoordinates.of(first.physicalIndexName())).exists());
        // 断言业务版本（second.version()）等于 2。
        assertEquals(2, second.version());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 同代已建索引的分析器不能随部署配置改变。
    void rejectsDifferentConfiguredAnalyzer() {
        // 复用测试准备步骤：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        provisioner("mapping-analyzer", 1, 2, "standard").provision();
        // 断言创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class,
                () -> provisioner("mapping-analyzer", 1, 2, "whitespace").provision());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 首次可初始化缺失别名，单文档任务不得把已有读别名切到另一代。
    void initializesMissingAliasAndRefusesPerDocumentGenerationReplacement() {
        // 保存 first：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var first = provisioner("worker-alias", 1, 2, "standard");
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = first.provision();
        // 断言带代际的物理索引名（first.ensureReadAlias(contract.physicalIndexName())）等于 contract。
        assertEquals(contract, first.ensureReadAlias(contract.physicalIndexName()));
        // 断言带代际的物理索引名（first.ensureReadAlias(contract.physicalIndexName())）等于 contract。
        assertEquals(contract, first.ensureReadAlias(contract.physicalIndexName()));
        // 保存 next：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var next = provisioner("worker-alias", 2, 2, "standard");
        // 执行准备并验证物理索引并保存nextContract，后续核对真实返回字段与当前场景预期。
        var nextContract = next.provision();
        // 断言仅在安全首次引导时初始化读别名会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class,
                () -> next.ensureReadAlias(nextContract.physicalIndexName()));
        // 断言带代际的物理索引名的稳定读别名（operations.indexOps(IndexCoordinates.of(contract.physicalIndexName())) .getAliases(contract.re…）等于 java.util.Set.of(contract.physicalIndexName())。
        assertEquals(java.util.Set.of(contract.physicalIndexName()),
                operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()))
                        .getAliases(contract.readAlias()).keySet());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 发布核验检查来源、版本、分块数和正文哈希，正文被篡改时不能通过。
    void publicationReadBackValidatesProvenanceAndRejectsTamperedContent() throws Exception {
        // 保存 provisioner：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var provisioner = provisioner("publication-gate", 1, 2, "standard");
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 用本例的受控依赖组装 client，测试ES Java 客户端的实际实现。
        var client = new ElasticsearchClient(transport);
        // 保存 store：构造ElasticsearchKnowledgeIndexStore。
        var store = new com.example.smartmall.search.infrastructure.ElasticsearchKnowledgeIndexStore(client);
        // 固定 content 的测试输入为 "test knowledge content"，保证边界条件可重复。
        String content = "test knowledge content";
        // 执行按UTF-8正文计算SHA-256完整性摘要并保存hash，后续核对真实返回字段与当前场景预期。
        String hash = com.example.smartmall.search.domain.KnowledgeIndexDocument.sha256(content);
        // 构造 document：正文与 SHA-256 绑定的知识分块及向量，数据由本用例固定。
        var document = new com.example.smartmall.search.domain.KnowledgeIndexDocument("11", "22", null,
                1, 1, 1, hash, content, java.util.List.of(0.1, 0.2));
        // 构造 snapshot：同一知识版本的精确分块快照，数据由本用例固定。
        var snapshot = new com.example.smartmall.search.domain.KnowledgeIndexSnapshot(java.util.List.of(document));
        // 触发写入并回读核验商品或知识索引，随后用真实返回值或依赖交互核对本用例规则。
        store.write(contract, snapshot);
        // 按顺序确认回读核验索引完整性。
        store.verify(contract, snapshot);
        // 触发仅在安全首次引导时初始化读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.ensureReadAlias(contract.physicalIndexName());
        // 用本例的受控依赖组装 verifier，测试KnowledgeVersionIndexVerificationAdapter的实际实现。
        var verifier = new com.example.smartmall.search.application.KnowledgeVersionIndexVerificationAdapter(client, operations, provisioner);
        // 保存 facts：构造KnowledgeChunkProvenance。
        var facts = java.util.List.of(new com.example.smartmall.shared.indexing.KnowledgeChunkProvenance(1, "22:1", hash, 1, 1));
        // 确认发生回读核验索引完整性。
        assertTrue(verifier.verify("11", "22", 1, facts));
        // 确认发生回读核验索引完整性。
        org.junit.jupiter.api.Assertions.assertFalse(verifier.verify("wrong-source", "22", 1, facts));
        // 确认发生回读核验索引完整性。
        org.junit.jupiter.api.Assertions.assertFalse(verifier.verify("11", "22", 2, facts));
        // 故意修改临时索引中的测试文档 client.index(request -> request.index(contract.physicalIndexName()).id("22:1").document(Map.of( "chunkId", "22:1", "sourceId…，验证回读完整性检查可发现篡改。
        client.index(request -> request.index(contract.physicalIndexName()).id("22:1").document(Map.of(
                "chunkId", "22:1", "sourceId", "11", "versionId", "22", "contentHash", hash,
                "pageFrom", 1, "pageTo", 1, "content", "tampered", "embedding", java.util.List.of(0.1, 0.2))));
        // 确认发生回读核验索引完整性。
        org.junit.jupiter.api.Assertions.assertFalse(verifier.verify("11", "22", 1, facts));
    }

    // 对多组边界输入重复验证同一业务约束。
    @ParameterizedTest
    // 列出非法格式或 mapping 缺陷的参数化输入。
    @ValueSource(strings = {"missing", "dynamic", "similarity", "hnsw", "metadata", "search-analyzer"})
    // 已有 mapping 缺字段、类型或向量参数不兼容时拒绝复用，同时保留该索引。
    void rejectsMalformedExistingMappingAndRetainsIt(String defect) {
        // 固定 prefix 的测试输入为 "mapping-defect-" + defect，保证边界条件可重复。
        String prefix = "mapping-defect-" + defect;
        // 保存 contract：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var contract = provisioner(prefix, 1, 2, "standard").provision();
        // 执行取得指定物理索引操作对象并保存original，后续核对真实返回字段与当前场景预期。
        Map<String, Object> original = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()))
                .getMapping();
        // 保存 broken：Document，来自调用 Document.from(original)。
        Document broken = Document.from(original);
        // 对测试 mapping 的显式泛型转换抑制编译警告，不改变运行时检查。
        @SuppressWarnings("unchecked")
        Map<String, Object> fields = (Map<String, Object>) broken.get("properties");
        // 按本例的故障种类选择独立破坏项，逐种验证 mapping 或降级处理。
        switch (defect) {
            // 为 "missing" 构造对应不兼容字段或固定故障。
            case "missing" -> fields.remove("contentHash");
            // 为 "dynamic" 构造对应不兼容字段或固定故障。
            case "dynamic" -> broken.put("dynamic", "true");
            // 为 "similarity" 构造对应不兼容字段或固定故障。
            case "similarity" -> fields.put("embedding", Map.of("type", "dense_vector", "dims", 2,
                    "index", true, "similarity", "dot_product"));
            // 为 "hnsw" 构造对应不兼容字段或固定故障。
            case "hnsw" -> fields.put("embedding", Map.of("type", "dense_vector", "dims", 2,
                    "index", true, "similarity", "cosine", "index_options",
                    Map.of("type", "hnsw", "m", 32, "ef_construction", 100)));
            // 为 "metadata" 构造对应不兼容字段或固定故障。
            case "metadata" -> fields.put("sourceId", Map.of("type", "text"));
            // 为 "search-analyzer" 构造对应不兼容字段或固定故障。
            case "search-analyzer" -> fields.put("content", Map.of("type", "text",
                    "analyzer", "standard", "search_analyzer", "whitespace"));
            // 未定义的测试缺陷直接报错，避免测试默默跳过非法分支。
            default -> throw new IllegalArgumentException("Unknown test defect");
        }
        // A separate index version represents an incompatible index already on the server.
        // 保存 badIndex：String，值为 prefix + "_knowledge_chunk_v2"。
        String badIndex = prefix + "_knowledge_chunk_v2";
        // 断言operations.indexOps(IndexCoordinates.of(badIndex)).create(Map.of( "number_of_shards", 1, "number_of_replicas", 0), brok…为真。
        assertTrue(operations.indexOps(IndexCoordinates.of(badIndex)).create(Map.of(
                "number_of_shards", 1, "number_of_replicas", 0), broken));
        // 断言创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class,
                () -> provisioner(prefix, 2, 2, "standard").provision());
        // 断言operations.indexOps(IndexCoordinates.of(badIndex)).exists()为真。
        assertTrue(operations.indexOps(IndexCoordinates.of(badIndex)).exists());
    }

    // 创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
    private static KnowledgeSearchIndexProvisioner provisioner(String prefix, int version,
            int dimensions, String analyzer) {
        // 返回构造知识索引准备和发布别名管理得到的测试数据或业务结果。
        return new KnowledgeSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", prefix),
                new KnowledgeSearchIndexProperties(version, dimensions, analyzer));
    }
}
