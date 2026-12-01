// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 JUnit 的 assertEquals，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 JUnit 的 assertTrue，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertTrue;
// 引入 JUnit 的 assertThrows，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertThrows;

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
// 引入 WriteOutcome，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.ProductIndexStore.WriteOutcome;
// 引入 ElasticsearchProductIndexStore，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexStore;
// 引入商品索引版本、固定维度和中文分词策略。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
// 引入商品物理索引准备和读别名管理。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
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

/** Verifies durable tombstones and strict version protection against delayed events. */
// 由 Testcontainers 管理临时 ES 容器的测试生命周期。
@Testcontainers
// 在临时 Elasticsearch 中验证外部版本保护、幂等写入和持久下架墓碑。
class ProductIndexStoreIT {

    // 声明此容器由测试框架统一启动和停止。
    @Container
    // 构造 ES：隔离的临时 Elasticsearch 测试容器，数据由本用例固定。
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

    // 声明 transport，由用例初始化为连接临时 ES 的 HTTP 传输层。
    private static RestClientTransport transport;
    // 声明 client，由用例初始化为ES Java 客户端。
    private static ElasticsearchClient client;

    // 全部容器用例开始前建立一次 ES 客户端连接。
    @BeforeAll
    // 在临时测试容器就绪后建立 ES 传输层、客户端及需要的 Spring Data 操作对象。
    static void connect() {
        // 初始化 transport 为连接临时 ES 的 HTTP 传输层，仅连接本测试的受控依赖。
        transport = new RestClientTransport(RestClient.builder(
                new HttpHost(ES.getHost(), ES.getMappedPort(9200))).build(), new JacksonJsonpMapper());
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
    // 旧上架或删除事件不能覆盖新版本；同版本重放幂等，篡改冲突，墓碑保留版本保护。
    void delayedOlderUpsertAndDeleteCannotOverwriteNewerVersion() throws Exception {
        // 用本例的受控依赖组装 provisioner，测试商品物理索引准备和读别名管理的实际实现。
        ProductSearchIndexProvisioner provisioner = new ProductSearchIndexProvisioner(
                new ElasticsearchTemplate(client),
                new DeploymentResourceProperties("test", "test", "test", "product-store-it"),
                new ProductSearchIndexProperties(1, 2, "ik_smart"));
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 保存 store：构造ElasticsearchProductIndexStore。
        var store = new ElasticsearchProductIndexStore(client);

        // 断言store.upsert(contract, document(5, "新标题"))等于 WriteOutcome.APPLIED。
        assertEquals(WriteOutcome.APPLIED, store.upsert(contract, document(5, "新标题")));
        // 断言store.upsert(contract, document(5, "新标题"))等于 WriteOutcome.REPLAYED。
        assertEquals(WriteOutcome.REPLAYED, store.upsert(contract, document(5, "新标题")));
        // 断言以业务版本保护上架索引文档会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, () -> store.upsert(contract, document(5, "同版本被篡改")));
        // 断言store.upsert(contract, document(6, "更新标题"))等于 WriteOutcome.APPLIED。
        assertEquals(WriteOutcome.APPLIED, store.upsert(contract, document(6, "更新标题")));
        // 断言store.upsert(contract, document(5, "旧标题"))等于 WriteOutcome.STALE。
        assertEquals(WriteOutcome.STALE, store.upsert(contract, document(5, "旧标题")));
        // 断言实际请求的物理索引的带代际的物理索引名的对外标识（client.get(request -> request.index(contract.physicalIndexName()) .id("100"), Map.class).sourc…）等于 "更新标题"。
        assertEquals("更新标题", client.get(request -> request.index(contract.physicalIndexName())
                .id("100"), Map.class).source().get("title"));

        // 断言store.delete(contract, "100", 7)等于 WriteOutcome.APPLIED。
        assertEquals(WriteOutcome.APPLIED, store.delete(contract, "100", 7));
        // 断言store.upsert(contract, document(6, "再次旧标题"))等于 WriteOutcome.STALE。
        assertEquals(WriteOutcome.STALE, store.upsert(contract, document(6, "再次旧标题")));
        // 断言store.delete(contract, "100", 7)等于 WriteOutcome.REPLAYED。
        assertEquals(WriteOutcome.REPLAYED, store.delete(contract, "100", 7));
        // 断言实际请求的物理索引的带代际的物理索引名的对外标识（client.get(request -> request.index(contract.physicalIndexName()).id("100"), Map.class).source…）等于 "OFF_SALE"。
        assertEquals("OFF_SALE", client.get(request -> request.index(contract.physicalIndexName()).id("100"),
                Map.class).source().get("status"));
        // 断言带代际的物理索引名的值的文档数量（client.count(request -> request.index(contract.physicalIndexName()) .query(query -> query.term…）等于 0。
        assertEquals(0, client.count(request -> request.index(contract.physicalIndexName())
                .query(query -> query.term(term -> term.field("status").value("ON_SALE")))).count());
        // 触发切换已验证索引的读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.switchReadAlias(null);
        // 断言实际请求的物理索引的稳定读别名的文档数量（client.count(request -> request.index(contract.readAlias())).count()）等于 0。
        assertEquals(0, client.count(request -> request.index(contract.readAlias())).count());
        // 断言实际请求的物理索引的带代际的物理索引名的值（client.indices().exists(request -> request.index(contract.physicalIndexName())).value()）为真。
        assertTrue(client.indices().exists(request -> request.index(contract.physicalIndexName())).value());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // MySQL 初始零版本正确映射 ES 外部版本，下架后较新版本可重新上架。
    void mapsInitialMysqlVersionAndAllowsLaterRepublish() throws Exception {
        // 用本例的受控依赖组装 provisioner，测试商品物理索引准备和读别名管理的实际实现。
        var provisioner = new ProductSearchIndexProvisioner(new ElasticsearchTemplate(client),
                new DeploymentResourceProperties("test", "test", "test", "product-zero-it"),
                new ProductSearchIndexProperties(1, 2, "ik_smart"));
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 保存 store：构造ElasticsearchProductIndexStore。
        var store = new ElasticsearchProductIndexStore(client);
        // 断言store.upsert(contract, document(0, "首次上架"))等于 WriteOutcome.APPLIED。
        assertEquals(WriteOutcome.APPLIED, store.upsert(contract, document(0, "首次上架")));
        // 断言store.upsert(contract, document(0, "首次上架"))等于 WriteOutcome.REPLAYED。
        assertEquals(WriteOutcome.REPLAYED, store.upsert(contract, document(0, "首次上架")));
        // 断言store.delete(contract, "100", 1)等于 WriteOutcome.APPLIED。
        assertEquals(WriteOutcome.APPLIED, store.delete(contract, "100", 1));
        // 断言store.upsert(contract, document(2, "重新上架"))等于 WriteOutcome.APPLIED。
        assertEquals(WriteOutcome.APPLIED, store.upsert(contract, document(2, "重新上架")));
        // 断言store.delete(contract, "100", 1)等于 WriteOutcome.STALE。
        assertEquals(WriteOutcome.STALE, store.delete(contract, "100", 1));
        // 触发切换已验证索引的读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.switchReadAlias(null);
        // 断言实际请求的物理索引的稳定读别名的文档数量（client.count(request -> request.index(contract.readAlias())).count()）等于 1。
        assertEquals(1, client.count(request -> request.index(contract.readAlias())).count());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 输入向量维度与索引契约不符时拒绝写入，物理索引仍为空。
    void invalidDimensionFailsBeforeWriting() throws Exception {
        // 用本例的受控依赖组装 provisioner，测试商品物理索引准备和读别名管理的实际实现。
        var provisioner = new ProductSearchIndexProvisioner(new ElasticsearchTemplate(client),
                new DeploymentResourceProperties("test", "test", "test", "product-dims-it"),
                new ProductSearchIndexProperties(1, 3, "ik_smart"));
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 断言构造ElasticsearchProductIndexStore会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class,
                () -> new ElasticsearchProductIndexStore(client).upsert(contract, document(1, "非法维度")));
        // 断言实际请求的物理索引的带代际的物理索引名的文档数量（client.count(request -> request.index(contract.physicalIndexName())).count()）等于 0。
        assertEquals(0, client.count(request -> request.index(contract.physicalIndexName())).count());
    }

    // 构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型。
    private static ProductIndexDocument document(long version, String title) {
        // 返回构造公开商品索引字段、SKU 汇总、业务版本与向量得到的测试数据或业务结果。
        return new ProductIndexDocument("100", "P-100", title, "副标题", List.of("卖点"), "说明",
                "9", "品牌", "7", List.of("7"), List.of(), List.of(
                new ProductIndexDocument.SkuSummary("200", "SKU-200", new BigDecimal("99.00"), Map.of())),
                new BigDecimal("99.00"), new BigDecimal("99.00"), true, "ON_SALE", version,
                LocalDateTime.of(2026, 10, 12, 12, 0), List.of(0.1, 0.2));
    }
}
