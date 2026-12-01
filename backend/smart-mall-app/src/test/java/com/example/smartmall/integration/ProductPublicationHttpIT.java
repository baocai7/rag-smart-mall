// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductOutboxLeaseService;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductOutboxWorkerService;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 com.example.smartmall.test.TestAccessTokens，用于本场景的依赖装配。
import com.example.smartmall.test.TestAccessTokens;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.*;
// 引入本地 HTTP 服务，模拟可控模型响应或远程响应丢失。
import com.sun.net.httpserver.HttpServer;
// 引入 Java 标准库类型，支持本场景的基础数据与资源操作。
import java.net.*;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.AtomicInteger;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 随机端口读取支持。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.context.ApplicationContext;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 测试上下文生命周期隔离支持。
import org.springframework.test.annotation.DirtiesContext;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.DockerClientFactory;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.*;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.wait.strategy.Wait;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 覆盖真实 HTTP、JWT、MySQL、Redis、ES 及本地合成向量 HTTP；本类明确直接调用生产工作线程入口。
/** Real HTTP/JWT/MySQL/Redis/ES and local synthetic embedding HTTP; production worker invoked explicitly. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // 关闭测试启动横幅；限制测试日志级别；关闭RAG 恢复任务。
        "spring.main.banner-mode=off", "logging.level.root=WARN", "smart-mall.rag.recovery.enabled=false",
        // 关闭知识索引工作线程；关闭商品增量工作线程。
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        // 关闭订单超时任务；关闭审计导出任务。
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 隔离测试索引命名空间。
        "smart-mall.deployment.elasticsearch-index-prefix=publication-http-it",
        // 固定测试向量维度以匹配索引契约；固定 smart-mall.search.product.analyzer 的测试值为 ik_smart。
        "smart-mall.search.product.embedding-dimensions=2", "smart-mall.search.product.analyzer=ik_smart",
        // 固定测试向量维度以匹配索引契约；固定合成向量模型名称。
        "smart-mall.embedding.dimensions=2", "smart-mall.embedding.model-name=synthetic-embedding",
        // 配置合成上游标识或空值；固定 smart-mall.embedding.max-retries 的测试值为 0。
        "smart-mall.embedding.api-key=synthetic-placeholder", "smart-mall.embedding.max-retries=0",
        // 固定 smart-mall.embedding.request-timeout 的测试值为 2s；固定 spring.elasticsearch.socket-timeout 的测试值为 1s。
        "smart-mall.embedding.request-timeout=2s", "spring.elasticsearch.socket-timeout=1s",
        // 关闭ES 健康检查；关闭Redis 仓储扫描。
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证商品索引发布与别名切换恢复的集成行为。
class ProductPublicationHttpIT {
    // 保存 OPERATOR、CUSTOMER、CATEGORY、商品主键起点、SKU，供本类场景共享。
    private static final long OPERATOR=923001,CUSTOMER=923002,CATEGORY=923003,PRODUCT=923004,SKU=923005,FILE=923006;
    // 创建 JSON 编解码器。
    private static final ObjectMapper JSON=new ObjectMapper();
    // 创建线程安全调用计数器。
    private static final AtomicInteger EMBEDDING_CALLS=new AtomicInteger();
    // 创建场景所需线程池，支持受控并发或心跳调度。
    private static final ExecutorService MODEL_THREADS=Executors.newCachedThreadPool();
    // 启动本地合成模型 HTTP 服务，以可控响应覆盖成功、延迟、重试和配额故障。
    private static final HttpServer MODEL=model();
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("smart_mall_publication_it").withUsername("test").withPassword("synthetic-test");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 声明真实 Elasticsearch 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            // 设置单节点、测试认证或内存等容器环境参数。
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m")
            // 将容器服务端口映射到宿主随机端口；等待真实依赖就绪后再开始用例。
            .withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 注册测试依赖的动态地址及合成安全配置。
    // 参数 r：动态配置注册器或当前响应。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 使用测试 MySQL 容器的 JDBC 地址；使用测试数据库用户名；使用容器合成数据库口令。
        // 使用测试 MySQL 容器的 JDBC 地址。
        // 使用测试数据库用户名。
        // 使用容器合成数据库口令。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 使用 Redis 容器实际宿主地址；使用 Redis 映射到宿主机的端口；配置测试 Redis 认证参数。
        // 使用 Redis 容器实际宿主地址。
        // 使用 Redis 映射到宿主机的端口。
        // 配置测试 Redis 认证参数。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 设置测试 Elasticsearch 地址。
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 指定本地测试上游或空地址。
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 使用测试专用 JWT 私钥进行签名；使用测试专用 JWT 公钥验证令牌。
        // 使用测试专用 JWT 私钥进行签名。
        // 使用测试专用 JWT 公钥验证令牌。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    @LocalServerPort int port;
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    @Autowired JdbcTemplate jdbc;
    // 从测试上下文注入测试应用上下文。
    @Autowired ApplicationContext context;
    // 从测试上下文注入任务租约服务。
    @Autowired ProductOutboxLeaseService leases;
    // 从测试上下文注入实际工作执行器或租约所有者名称。
    @Autowired ProductOutboxWorkerService worker;
    // 从测试上下文注入商品物理索引与别名管理器。
    @Autowired ProductSearchIndexProvisioner indexes;
    // 从测试上下文注入Elasticsearch 客户端。
    @Autowired ElasticsearchClient es;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建可追加的场景结果集合。
    final List<Map<String,Object>> observations=new ArrayList<>();
    // 保存 商品运营访问令牌、顾客访问令牌，供后续测试步骤使用。
    String operator,customer;
    // 关闭测试创建的本地合成模型服务。
    // 停止本用例创建的服务或故障进程。
    // 请求中断测试线程池任务并关闭执行器。
    @AfterAll static void closeModel(){MODEL.stop(0);MODEL_THREADS.shutdownNow();}

    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(120)
    // 验证当前目录发布后可搜索，下架立即隐藏，ES 故障恢复后投影继续收敛。
    void publishesCurrentCatalogThenHidesOffSaleAndRecoversProjectionAfterEsOutage()throws Exception{
        // 写入本场景需要的合成业务数据与权限夹具。
        fixtures();
        // 场景 anonymous-status-denied：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        change("anonymous-status-denied","PENDING_REVIEW",0,null,401);
        // 场景 customer-status-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        change("customer-status-denied","PENDING_REVIEW",0,customer,403);
        // 场景 submit-review：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        change("submit-review","PENDING_REVIEW",0,operator,200);
        // 场景 stale-version-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        change("stale-version-denied","ON_SALE",0,operator,409);
        // 场景 on-sale：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        change("on-sale","ON_SALE",1,operator,200);
        // 场景 mysql-detail-before-index：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        json("mysql-detail-before-index","GET","/products/"+PRODUCT,null,null,200);
        // 场景 missing-alias-search-unavailable：核对缺失资源场景的可见性和错误优先级，预期 503（依赖不可用拒绝）。
        json("missing-alias-search-unavailable","GET","/search/products?q=Publication&mode=bm25",null,null,503);
        // 断言 first的数量为 2。
        // 按当前租约规则领取待处理任务。
        var first=leases.claim("publication-worker",10);assertThat(first).hasSize(2);
        // 断言 worker.process(claim,"publication-worker").status()等于 ProductOutboxWorkerService.Status.CONFIRMED。
        for(var claim:first)assertThat(worker.process(claim,"publication-worker").status()).isEqualTo(ProductOutboxWorkerService.Status.CONFIRMED);
        // 断言 version("search_version")等于 2。
        assertThat(version("search_version")).isEqualTo(2);
        // 保存 physical，供后续测试步骤使用。
        String physical=indexes.configuredContract().physicalIndexName();
        // 按命名空间与代际计算测试物理索引名。
        var source=es.get(r->r.index(physical).id(Long.toString(PRODUCT)),Map.class).source();
        // 断言 状态 字段值等于 "ON_SALE"。
        // 断言 版本 字段值等于 2。
        assertThat(source.get("status")).isEqualTo("ON_SALE");assertThat(((Number)source.get("version")).longValue()).isEqualTo(2);
        // 断言 EMBEDDING_CALLS.get()大于零。
        assertThat(EMBEDDING_CALLS.get()).isPositive();
        // 断言 es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()为假。
        assertThat(es.indices().existsAlias(r->r.name(indexes.configuredContract().readAlias())).value()).isFalse();
        // 场景 worker-did-not-publish-alias：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        json("worker-did-not-publish-alias","GET","/search/products?q=Publication&mode=bm25",null,null,503);
        // 先读回核对完整合成快照，再显式执行部署切换。
        // Deployment action is explicit and follows read-back of the complete synthetic snapshot.
        // 断言 Outbox 事件记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND status<>'PUBLISHED'",Integer.class)).isZero();
        // 设置测试索引读别名的目标代际。
        indexes.switchReadAlias(null);
        // 断言 found中的 结果列表等于 1。
        // 场景 published-search：发送该步骤的真实业务请求并保留响应供后续核对。
        var found=search("published-search");assertThat(found.path("items").size()).isEqualTo(1);
        // 断言 found中的 结果列表、主键等于 Long.toString(PRODUCT)。
        assertThat(found.path("items").get(0).path("id").asText()).isEqualTo(Long.toString(PRODUCT));
        // 场景 off-sale：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        change("off-sale","OFF_SALE",2,operator,200);
        // 场景 off-sale-detail-hidden：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        json("off-sale-detail-hidden","GET","/products/"+PRODUCT,null,null,404);
        // 断言 lag中的 结果列表为零。
        // 场景 stale-index-cannot-expose-off-sale：发送该步骤的真实业务请求并保留响应供后续核对。
        // 断言 lag中的 indexStale为真。
        var lag=search("stale-index-cannot-expose-off-sale");assertThat(lag.path("items").size()).isZero();assertThat(lag.path("indexStale").asBoolean()).isTrue();
        // 从 EMBEDDING_CALLS 读取线程安全的当前值，保存到 操作前状态快照。
        int before=EMBEDDING_CALLS.get();
        // 断言 worker.process(claim,"publication-worker").status()等于 ProductOutboxWorkerService.Status.CONFIRMED。
        for(var claim:leases.claim("publication-worker",10))assertThat(worker.process(claim,"publication-worker").status()).isEqualTo(ProductOutboxWorkerService.Status.CONFIRMED);
        // 断言 EMBEDDING_CALLS.get()等于 before。
        assertThat(EMBEDDING_CALLS.get()).isEqualTo(before);
        // 断言 version("search_version")等于 3。
        assertThat(version("search_version")).isEqualTo(3);
        // 断言 search("off-sale-search-empty")中的 总条数为零。
        assertThat(search("off-sale-search-empty").path("total").asLong()).isZero();
        // 场景 republish-without-review-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 HTTP 422。
        change("republish-without-review-denied","ON_SALE",3,operator,422);
        // 场景 republish-review：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        change("republish-review","PENDING_REVIEW",3,operator,200);
        // 断言 worker.process(claim,"publication-worker").status()等于 ProductOutboxWorkerService.Status.CONFIRMED。
        for(var claim:leases.claim("publication-worker",10))assertThat(worker.process(claim,"publication-worker").status()).isEqualTo(ProductOutboxWorkerService.Status.CONFIRMED);
        // 断言 version("search_version")等于 4。
        assertThat(version("search_version")).isEqualTo(4);
        // 断言 EMBEDDING_CALLS.get()等于 before。
        assertThat(EMBEDDING_CALLS.get()).isEqualTo(before);
        // 场景 republish：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        change("republish","ON_SALE",4,operator,200);
        // 断言 interrupted的数量为 1。
        // 按当前租约规则领取待处理任务。
        var interrupted=leases.claim("publication-worker",10);assertThat(interrupted).hasSize(1);
        // 保存 测试容器的 Docker 控制客户端，供后续测试步骤使用。
        // 绑定本次调用的参数：docker.pauseContainerCmd(ES.getContainerId()).exec(；所属方、记录范围和预期值由当前场景明确给定。
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(ES.getContainerId()).exec();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 按领取的租约处理商品投影工作。
            var outcome=worker.process(interrupted.getFirst(),"publication-worker");
            // 断言 outcome.status()等于 ProductOutboxWorkerService.Status.FAILURE_RECORDED。
            assertThat(outcome.status()).isEqualTo(ProductOutboxWorkerService.Status.FAILURE_RECORDED);
            // 断言 outcome.failure().name()等于 "INDEX_UNAVAILABLE"。
            assertThat(outcome.failure().name()).isEqualTo("INDEX_UNAVAILABLE");
            // 场景 es-outage-search-fails-closed：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
            json("es-outage-search-fails-closed","GET","/search/products?q=Publication&mode=bm25",null,null,503);
            // 场景 es-outage-mysql-detail-available：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            json("es-outage-mysql-detail-available","GET","/products/"+PRODUCT,null,null,200);
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        }finally{docker.unpauseContainerCmd(ES.getContainerId()).exec();}
        // 断言 version("search_version")等于 4。
        assertThat(version("search_version")).isEqualTo(4);
        // 保存 event、索引任务标识或任务记录，供后续测试步骤使用。
        // 保存 event，供后续测试步骤使用。
        // 保存 索引任务标识或任务记录，供后续测试步骤使用。
        long event=interrupted.getFirst().outboxId();long job=interrupted.getFirst().jobId();
        // 断言 Outbox 事件的 status 查询值等于 "RETRY_WAIT"。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_outbox_event WHERE id=?",String.class,event)).isEqualTo("RETRY_WAIT");
        // 断言 Outbox 事件的 retry_count 查询值等于 1。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_outbox_event WHERE id=?",Integer.class,event)).isEqualTo(1);
        // 断言 leases.claim("publication-worker",10)为空集合或空值。
        assertThat(leases.claim("publication-worker",10)).isEmpty();
        // 只推进合成任务的重试时间；领取、令牌隔离和完成确认仍走实际逻辑。
        // Advance only synthetic retry timestamps, preserving the real claim/fencing transitions.
        // 更新Outbox 事件的 next_attempt_at=DATE_SUB(CURRENT_TIMESTAMP(3),INTERVAL 1 SECOND)，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_outbox_event SET next_attempt_at=DATE_SUB(CURRENT_TIMESTAMP(3),INTERVAL 1 SECOND) WHERE id=?",event);
        // 更新索引任务的 next_retry_at=DATE_SUB(CURRENT_TIMESTAMP(3),INTERVAL 1 SECOND)，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE ops_index_job SET next_retry_at=DATE_SUB(CURRENT_TIMESTAMP(3),INTERVAL 1 SECOND) WHERE id=?",job);
        // 断言 retry的数量为 1。
        // 按当前租约规则领取待处理任务。
        var retry=leases.claim("publication-worker",10);assertThat(retry).hasSize(1);
        // 验证该故障路径被拒绝，并抛出 IllegalStateException。
        org.assertj.core.api.Assertions.assertThatThrownBy(()->leases.heartbeat(interrupted.getFirst(),"publication-worker")).isInstanceOf(IllegalStateException.class);
        // 断言 worker.process(retry.getFirst(),"publication-worker").status()等于 ProductOutboxWorkerService.Status.CONFIRMED。
        assertThat(worker.process(retry.getFirst(),"publication-worker").status()).isEqualTo(ProductOutboxWorkerService.Status.CONFIRMED);
        // 断言 version("search_version")等于 5。
        // 断言 version("version")等于 5。
        assertThat(version("search_version")).isEqualTo(5);assertThat(version("version")).isEqualTo(5);
        // 断言 finalSearch中的 结果列表等于 1。
        // 场景 recovered-search：发送该步骤的真实业务请求并保留响应供后续核对。
        var finalSearch=search("recovered-search");assertThat(finalSearch.path("items").size()).isEqualTo(1);
        // 断言 finalSearch中的 结果列表、主键等于 Long.toString(PRODUCT)。
        assertThat(finalSearch.path("items").get(0).path("id").asText()).isEqualTo(Long.toString(PRODUCT));
        // 断言 Outbox 事件记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND status<>'PUBLISHED'",Integer.class)).isZero();
        // 断言 Outbox 事件记录数等于 5。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type='PRODUCT' AND status='PUBLISHED'",Integer.class)).isEqualTo(5);
        // 断言 索引任务的 status 查询值等于 "SUCCEEDED"。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,job)).isEqualTo("SUCCEEDED");
        // 按命名空间与代际计算测试物理索引名。
        var finalSource=es.get(r->r.index(physical).id(Long.toString(PRODUCT)),Map.class).source();
        // 断言 状态 字段值等于 "ON_SALE"。
        assertThat(finalSource.get("status")).isEqualTo("ON_SALE");
        // 断言 版本 字段值等于 5。
        assertThat(((Number)finalSource.get("version")).longValue()).isEqualTo(5);
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output=Path.of("target/gates/product-publication-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("scope","Actual product status HTTP/JWT/MySQL outbox, production indexing worker, real ES/IK and local synthetic embedding HTTP",
                // 设置验证边界等结构化参数或证据字段。
                "limitations","Prepared synthetic draft/SKU/media metadata; alias publication and worker execution explicit. No real model, media upload/download, formal index or production capacity claim",
                // 设置HTTP 请求记录、业务事实、mysqlVersion、搜索确认版本、publishedOutbox等结构化参数或证据字段。
                "requests",observations,"facts",Map.of("mysqlVersion",5,"searchVersion",5,"publishedOutbox",5,"retryCount",1,"oldLeaseRejected",true,"offSaleFilteredBeforeProjection",true,"embeddingHttpCalls",EMBEDDING_CALLS.get())));
    }
    // 读取商品业务版本与搜索确认版本，核对投影进度。
    // 参数 column：本场景传入的 String 类型参数。
    private long version(String column){return jdbc.queryForObject("SELECT "+column+" FROM mall_product WHERE id=?",Long.class,PRODUCT);}
    // 通过公开搜索接口查询，验证发布后的商品可见性。
    // 参数 name：验收步骤名称。
    private JsonNode search(String name)throws Exception{return json(name,"GET","/search/products?q=Publication&mode=bm25",null,null,200);}
    // 通过 HTTP 更改商品状态，以触发真实商品版本和 Outbox 变更。
    // 参数 name：验收步骤名称；status：预期状态或记录的业务状态；version：预期业务版本或配置版本；token：当前身份的 Bearer 令牌，空值表示匿名；expected：预期业务值或 HTTP 状态。
    private void change(String name,String status,int version,String token,int expected)throws Exception{json(name,"PATCH","/admin/products/"+PRODUCT+"/status",token,Map.of("status",status,"version",version),expected);}
    // 发送业务请求并解析统一响应中的 JSON 数据。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    private JsonNode json(String name,String method,String path,String token,Object body,int status)throws Exception{
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(10));
        // 仅在提供身份令牌时添加 Bearer 认证头。
        // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
        if(token!=null)b.header("Authorization",token);if(body!=null)b.header("Content-Type","application/json");
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var response=http.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 断言 HTTP 响应状态码等于 status。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(status);
        // 断言 响应 JSON 根节点中的 code等于 status<400?"0":Map.of(401,"ERR-004",403,"ERR-003",404,"ERR-005",409,"ERR-006",422,"ERR-007",503,"ERR-009"。
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        var root=JSON.readTree(response.body());assertThat(root.path("code").asText()).isEqualTo(status<400?"0":Map.of(401,"ERR-004",403,"ERR-003",404,"ERR-005",409,"ERR-006",422,"ERR-007",503,"ERR-009").get(status));return root.path("data");
    }
    // 写入本场景需要的合成业务数据与权限夹具。
    private void fixtures(){
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user (id,username,password_hash,nickname,status) VALUES (?,'publication_operator','unused','Synthetic operator','ACTIVE'),(?,'publication_customer','unused','Synthetic customer','ACTIVE')",OPERATOR,CUSTOMER);
        // 向用户角色关联授予 PRODUCT_OPERATOR，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role (user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'",OPERATOR);
        // 向用户角色关联授予 CUSTOMER，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role (user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='CUSTOMER'",CUSTOMER);
        // 更新商品运营访问令牌，供当前场景后续步骤读取。
        // 更新顾客访问令牌，供当前场景后续步骤读取。
        operator=TestAccessTokens.bearerWithoutRoleClaims(context,OPERATOR);customer=TestAccessTokens.bearerWithoutRoleClaims(context,CUSTOMER);
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_category (id,category_code,name,level,path,status) VALUES (?,'PUBLICATION','Synthetic category',1,'/','ENABLED')",CATEGORY);
        // 向商品写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_product (id,product_no,category_id,title,status,version,created_by,updated_by) VALUES (?,'PUBLICATION-P',?,'Publication synthetic headphones','DRAFT',0,?,?)",PRODUCT,CATEGORY,OPERATOR,OPERATOR);
        // 向SKU写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_sku (id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (?,?,'PUBLICATION-S',JSON_OBJECT(),UNHEX(SHA2('synthetic',256)),99,'ENABLED')",SKU,PRODUCT);
        // 向文件对象元数据写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_file_object (id,bucket,object_key,original_name,content_type,size_bytes,sha256,biz_type,status,created_by) VALUES (?,'publication-it','cover.png','cover.png','image/png',8,UNHEX(SHA2('synthetic',256)),'PRODUCT_MEDIA','ACTIVE',?)",FILE,OPERATOR);
        // 向商品媒体关联写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_product_media (id,product_id,file_id,media_type,is_main) VALUES (923007,?,?,'IMAGE',1)",PRODUCT,FILE);
        // 向仓库写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_warehouse (id,warehouse_code,name,status) VALUES (923008,'PUBLICATION-W','Synthetic','ENABLED')");
        // 向库存写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_inventory (id,warehouse_id,sku_id,on_hand_qty,reserved_qty) VALUES (923009,923008,?,5,0)",SKU);
    }
    // 启动本地合成模型 HTTP 服务，以可控响应覆盖成功、延迟、重试和配额故障。
    private static HttpServer model(){try{
        // 选择本机回环地址与随机可用端口，隔离合成模型服务。
        // 给本地服务配置测试线程池。
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(MODEL_THREADS);
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        server.createContext("/v1/embeddings",exchange->{try(exchange){EMBEDDING_CALLS.incrementAndGet();var input=JSON.readTree(exchange.getRequestBody()).path("input");var items=new ArrayList<Map<String,Object>>();
            // 遍历返回页中的业务记录，逐项核对可见性或选择符合条件的候选。
            for(int i=0;i<input.size();i++)items.add(Map.of("index",i,"embedding",List.of(0.9,0.1)));
            // 设置本地桩的响应内容类型，让客户端按 JSON 错误或 SSE 流解析。
            // 将合成上游响应编码为 JSON 字节。
            // 写出本地合成服务的 HTTP 状态和响应长度。
            // 把当前合成响应字节写入真实 HTTP 响应体，让客户端读取受控上游结果。
            byte[] bytes=JSON.writeValueAsBytes(Map.of("data",items));exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);}});
        // 启动本地合成服务或独立测试工作进程。
        // 返回本地合成 HTTP 服务，供场景后续操作或断言复用。
        server.start();return server;
    // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
    }catch(Exception failure){throw new ExceptionInInitializerError(failure);}}
}
