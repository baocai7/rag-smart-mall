// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 JUnit 的 assertEquals，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 JUnit 的 assertTrue，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertTrue;
// 引入 JUnit 的 assertFalse，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertFalse;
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
// 引入商品索引版本、固定维度和中文分词策略。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
// 引入商品物理索引准备和读别名管理。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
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

/** Verifies the product mapping and alias contract against a disposable ES container. */
// 由 Testcontainers 管理临时 ES 容器的测试生命周期。
@Testcontainers
// 在临时 Elasticsearch 中验证商品中文分词 mapping 与保留旧代的别名切换。
class ProductSearchIndexProvisionerIT {

    // 声明此容器由测试框架统一启动和停止。
    @Container
    // 构造 ES：隔离的临时 Elasticsearch 测试容器，数据由本用例固定。
    private static final GenericContainer<?> ES = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type", "single-node")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m")
            .withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));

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
    // 校验真实 IK mapping 与向量维度，发布读别名后验证中文分词。
    void createsIkMappingAndPublishesReadAlias() throws Exception {
        // 保存 provisioner：商品物理索引准备和读别名管理，来自创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        ProductSearchIndexProvisioner provisioner = provisioner("product-contract");
        // 执行准备并验证物理索引并保存contract，后续核对真实返回字段与当前场景预期。
        var contract = provisioner.provision();
        // 执行取得指定物理索引操作对象并保存mapping，后续核对真实返回字段与当前场景预期。
        var mapping = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName())).getMapping();
        // 断言mapping.get("dynamic")等于 "strict"。
        assertEquals("strict", mapping.get("dynamic"));
        // 对测试 mapping 的显式泛型转换抑制编译警告，不改变运行时检查。
        @SuppressWarnings("unchecked")
        var fields = (java.util.Map<String, Object>) mapping.get("properties");
        // 对测试 mapping 的显式泛型转换抑制编译警告，不改变运行时检查。
        @SuppressWarnings("unchecked")
        var embedding = (java.util.Map<String, Object>) fields.get("embedding");
        // 断言embedding.get("dims")等于 2。
        assertEquals(2, embedding.get("dims"));
        // 对测试 mapping 的显式泛型转换抑制编译警告，不改变运行时检查。
        @SuppressWarnings("unchecked")
        var title = (java.util.Map<String, Object>) fields.get("title");
        // 断言title.get("analyzer")等于 "ik_smart"。
        assertEquals("ik_smart", title.get("analyzer"));

        // 触发切换已验证索引的读别名，随后用真实返回值或依赖交互核对本用例规则。
        provisioner.switchReadAlias(null);
        // 断言稳定读别名的值（client.indices().existsAlias(request -> request.name(contract.readAlias())).value()）为真。
        assertTrue(client.indices().existsAlias(request -> request.name(contract.readAlias())).value());
        // 保存 analyzed：调用实际中文分析器。
        var analyzed = client.indices().analyze(request -> request.index(contract.physicalIndexName())
                .analyzer("ik_smart").text("智能购物商城商品"));
        // 断言analyzed.tokens().stream().anyMatch(token -> "购物".equals(token.token()))为真。
        assertTrue(analyzed.tokens().stream().anyMatch(token -> "购物".equals(token.token())));
    }

    // 创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
    private static ProductSearchIndexProvisioner provisioner(String prefix) {
        // 返回构造商品物理索引准备和读别名管理得到的测试数据或业务结果。
        return new ProductSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", prefix),
                new ProductSearchIndexProperties(1, 2, "ik_smart"));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 维度等不可变 mapping 必须新建物理代，别名切换保留旧索引。
    void immutableMappingRequiresNewVersionAndAliasSwitchRetainsOldIndex() throws Exception {
        // 保存 first：创建使用独立测试索引前缀和固定维度的准备器，隔离不同用例的索引。
        var first = provisioner("product-rebuild");
        // 执行切换已验证索引的读别名并保存old，后续核对真实返回字段与当前场景预期。
        var old = first.switchReadAlias(null);
        // 断言构造商品物理索引准备和读别名管理会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, () -> new ProductSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", "product-rebuild"),
                new ProductSearchIndexProperties(1, 3, "ik_smart")).provision());
        // 用本例的受控依赖组装 second，测试商品物理索引准备和读别名管理的实际实现。
        var second = new ProductSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", "product-rebuild"),
                new ProductSearchIndexProperties(2, 3, "ik_smart"));
        // 执行切换已验证索引的读别名并保存next，后续核对真实返回字段与当前场景预期。
        var next = second.switchReadAlias(old.physicalIndexName());
        // 断言实际请求的物理索引的带代际的物理索引名的值（client.indices().exists(request -> request.index(old.physicalIndexName())).value()）为真。
        assertTrue(client.indices().exists(request -> request.index(old.physicalIndexName())).value());
        // 断言带代际的物理索引名的稳定读别名的值（client.indices().existsAlias(request -> request.index(old.physicalIndexName()) .name(old.readA…）为假。
        assertFalse(client.indices().existsAlias(request -> request.index(old.physicalIndexName())
                .name(old.readAlias())).value());
        // 断言带代际的物理索引名的稳定读别名的值（client.indices().existsAlias(request -> request.index(next.physicalIndexName()) .name(next.rea…）为真。
        assertTrue(client.indices().existsAlias(request -> request.index(next.physicalIndexName())
                .name(next.readAlias())).value());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 切换分词策略必须使用新物理代，旧索引保留且新代不能自动发布。
    void changingTokenizerRequiresNewPhysicalIndexAndRetainsTheOldOne() throws Exception {
        // 构造 deployment：独立测试部署与索引命名空间前缀，数据由本用例固定。
        var deployment = new DeploymentResourceProperties("test", "test", "test", "product-tokenizer-it");
        // 用本例的受控依赖组装 old，测试商品物理索引准备和读别名管理的实际实现。
        var old = new ProductSearchIndexProvisioner(operations, deployment,
                new ProductSearchIndexProperties(1, 2, "ik_smart")).switchReadAlias(null);
        // 断言构造商品物理索引准备和读别名管理会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, () -> new ProductSearchIndexProvisioner(operations, deployment,
                new ProductSearchIndexProperties(1, 2, null)).provision());
        // 用本例的受控依赖组装 next，测试商品物理索引准备和读别名管理的实际实现。
        var next = new ProductSearchIndexProvisioner(operations, deployment,
                new ProductSearchIndexProperties(2, 2, null)).provision();
        // 保存 fields：读取服务器实际 mapping。
        var fields = client.indices().getMapping(request -> request.index(next.physicalIndexName()))
                .result().get(next.physicalIndexName()).mappings().properties();
        // 断言查询正文（fields.get("title").text().analyzer()）等于 "ik_max_word"。
        assertEquals("ik_max_word", fields.get("title").text().analyzer());
        // 断言查询正文（fields.get("title").text().searchAnalyzer()）等于 "ik_smart"。
        assertEquals("ik_smart", fields.get("title").text().searchAnalyzer());
        // 断言实际请求的物理索引的带代际的物理索引名的值（client.indices().exists(request -> request.index(old.physicalIndexName())).value()）为真。
        assertTrue(client.indices().exists(request -> request.index(old.physicalIndexName())).value());
        // 断言带代际的物理索引名的稳定读别名的值（client.indices().existsAlias(request -> request.index(next.physicalIndexName()) .name(next.rea…）为假。
        assertFalse(client.indices().existsAlias(request -> request.index(next.physicalIndexName())
                .name(next.readAlias())).value());
    }
}
