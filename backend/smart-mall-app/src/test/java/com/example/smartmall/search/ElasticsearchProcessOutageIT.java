// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入ES Java 客户端。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 ES 客户端的 JacksonJsonpMapper，用于构造请求或实际响应。
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
// 引入连接临时 ES 的 HTTP 传输层。
import co.elastic.clients.transport.rest_client.RestClientTransport;
// 引入商品索引命名空间、物理代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入单路搜索文本或向量、过滤、排序与分页条件。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入 ProductSearchUnavailableException，模拟或核对失败分支的异常语义。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入 ElasticsearchProductSearchStore，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ElasticsearchProductSearchStore;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 HttpHost，作为本测试使用的业务类型或辅助工具。
import org.apache.http.HttpHost;
// 引入 ES 客户端的 RestClient，用于构造请求或实际响应。
import org.elasticsearch.client.RestClient;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入隔离的临时 Elasticsearch 测试容器。
import org.testcontainers.containers.GenericContainer;
// 引入 Testcontainers 的 Wait，用于隔离并管理临时 ES 测试容器。
import org.testcontainers.containers.wait.strategy.Wait;

// 在临时 Elasticsearch 容器停机后验证搜索失败，不回退为 MySQL 搜索。
class ElasticsearchProcessOutageIT {

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 启动临时 ES 后主动停机，确认商品搜索报统一依赖失败而非返回空页或回退数据库。
    void processUnavailableFailsClosedWithoutFallingBackToMySql() throws Exception {
        // 在受控资源/异常边界内运行测试，确保 ES 客户端或线程池即使断言失败也能释放。
        try (GenericContainer<?> es = new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
                .withEnv("discovery.type", "single-node").withEnv("xpack.security.enabled", "false")
                .withEnv("ES_JAVA_OPTS", "-Xms256m -Xmx256m").withExposedPorts(9200)
                .waitingFor(Wait.forHttp("/").forStatusCode(200)
                        .withStartupTimeout(Duration.ofMinutes(2)))) {
            // 启动本测试的临时 ES 容器，并等待健康检查通过。
            es.start();
            // 在受控资源/异常边界内运行测试，确保 ES 客户端或线程池即使断言失败也能释放。
            try (RestClientTransport transport = new RestClientTransport(
                    RestClient.builder(new HttpHost(es.getHost(), es.getMappedPort(9200))).build(),
                    new JacksonJsonpMapper())) {
                // 用本例的受控依赖组装 client，测试ES Java 客户端的实际实现。
                ElasticsearchClient client = new ElasticsearchClient(transport);
                // 先确认 ES 客户端已成功连接，避免把初始化错误误当成停机验证。
                client.info();
                // 主动停止本测试容器，构造真实 ES 进程不可达场景。
                es.stop();
                // 断言构造ElasticsearchProductSearchStore会抛出异常 ProductSearchUnavailableException。
                assertThatThrownBy(() -> new ElasticsearchProductSearchStore(client).search(
                        new ProductSearchIndexContract("unavailable-it", 1, 2),
                        new ProductSearchQuery("耳机", null, null, null, null, false, 1, 20, List.of())))
                        .isInstanceOf(ProductSearchUnavailableException.class)
                        .hasMessage("Product search is temporarily unavailable.");
            }
        }
    }
}
