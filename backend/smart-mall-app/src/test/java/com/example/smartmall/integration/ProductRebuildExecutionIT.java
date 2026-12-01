// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入部署资源隔离配置相关类型，供当前集成场景装配与验证。
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.application.*;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.infrastructure.*;
// 引入向量模型契约与客户端相关类型，供当前集成场景装配与验证。
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
// 引入向量模型契约与客户端相关类型，供当前集成场景装配与验证。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入向量模型契约与客户端相关类型，供当前集成场景装配与验证。
import com.example.smartmall.embedding.infrastructure.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.*;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.*;
// 引入当前主体、角色与权限边界相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.security.*;
// 引入追踪标识生成相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入本地 HTTP 服务，模拟可控模型响应或远程响应丢失。
import com.sun.net.httpserver.HttpServer;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.transport.rest_client.RestClientTransport;
// 引入 Java 标准库类型，支持本场景的基础数据与资源操作。
import java.net.*;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.HttpClient;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.Connection;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.*;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.*;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import org.apache.http.HttpHost;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import org.elasticsearch.client.RestClient;
// 引入数据库迁移工具，使用项目真实表结构和约束。
import org.flywaydb.core.Flyway;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Spring 事务代理构造支持。
import org.springframework.aop.framework.ProxyFactory;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.core.io.FileSystemResource;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.dao.DataAccessException;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.jdbc.datasource.*;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.interceptor.TransactionInterceptor;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.*;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.wait.strategy.Wait;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 直接调用内部生产服务和调度器，连接真实数据库、ES 与本地模型 HTTP；不把该类视为运营 HTTP、JWT 或别名发布验收。
/** Internal production services/scheduler with real DB/ES and model HTTP; not operator HTTP/JWT or alias publication. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证全量商品索引重建与调用预算的集成行为。
class ProductRebuildExecutionIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON=new ObjectMapper();
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("product_rebuild_execution_it").withUsername("test").withPassword("synthetic-test").withCommand("--log-bin-trust-function-creators=1");
    // 声明真实 Elasticsearch 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(n->false).withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ingest.geoip.downloader.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 保存 直接核对数据库事实的 JDBC 模板、数据库事务管理器、Elasticsearch HTTP 传输层、Elasticsearch 客户端、本地合成模型 HTTP 服务，供本类场景共享。
    // 保存 直接核对数据库事实的 JDBC 模板，供本类场景共享。
    // 保存 数据库事务管理器，供本类场景共享。
    // 保存 Elasticsearch HTTP 传输层，供本类场景共享。
    // 保存 Elasticsearch 客户端，供本类场景共享。
    // 保存 本地合成模型 HTTP 服务，供本类场景共享。
    static JdbcTemplate jdbc;static DataSourceTransactionManager manager;static RestClientTransport transport;static ElasticsearchClient es;static HttpServer provider;
    // 创建线程安全调用计数器。
    // 保存 本地模型 HTTP 工作线程池，供本类场景共享。
    // 创建线程安全故障模式引用。
    // 保存 确认请求已进入阻塞点的信号闩、释放并发阻塞的信号闩，供本类场景共享。
    static ExecutorService PROVIDER_THREADS;static final AtomicInteger REQUESTS=new AtomicInteger(),BUDGET_ATTEMPTS=new AtomicInteger();static final AtomicReference<String> MODE=new AtomicReference<>("SUCCESS");static volatile CountDownLatch entered,release;
    // 创建可追加的场景结果集合。
    static final List<Map<String,Object>> evidence=new ArrayList<>();
    // 创建可切换操作者或计数的原子值。
    // 保存 测试资源命名空间，供后续测试步骤使用。
    // 保存 被测业务服务，供后续测试步骤使用。
    // 保存 任务租约服务，供后续测试步骤使用。
    // 保存 任务轮询调度器，供后续测试步骤使用。
    // 保存 任务执行器，供后续测试步骤使用。
    // 保存 商品物理索引与别名管理器，供后续测试步骤使用。
    // 保存 商品目录快照查询服务，供后续测试步骤使用。
    // 保存 商品投影写入服务，供后续测试步骤使用。
    // 保存 被测持久化仓储，供后续测试步骤使用。
    // 保存 向量契约描述器，供后续测试步骤使用。
    // 保存 测试业务配置，供后续测试步骤使用。
    // 保存 租约心跳调度线程池，供后续测试步骤使用。
    // 创建可追加的场景结果集合。
    // 保存 测试提交的业务命令，供后续测试步骤使用。
    String namespace;final AtomicLong actor=new AtomicLong(950001);ProductRebuildService service;ProductRebuildLeaseService leases;ProductRebuildScheduler scheduler;ProductRebuildExecutor executor;ProductSearchIndexProvisioner indexes;CatalogProductIndexQueryService catalog;ProductIndexingService indexing;ProductRebuildRepository repository;EmbeddingContractDescriptor descriptor;ProductRebuildProperties properties;ScheduledExecutorService heartbeat;final List<ExecutorService> threads=new ArrayList<>();ProductRebuildCommand command;

    // 初始化共享测试依赖、数据库结构和客户端。
    @BeforeAll static void setup()throws Exception{
        // 创建场景所需线程池，支持受控并发或心跳调度。
        // 重置当前测试收集的状态或证据。
        PROVIDER_THREADS=Executors.newCachedThreadPool();evidence.clear();
        // 创建连接测试 MySQL 的数据源。
        // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        // 在独立数据库连接范围内执行操作，结束时自动释放连接。
        try(Connection c=ds.getConnection()){ScriptUtils.executeSqlScript(c,new FileSystemResource(Path.of("../deploy/seed/catalog-demo.sql")));}
        // 创建直接核对数据库事实的 SQL 模板。
        // 创建数据库事务管理器。
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        // 向用户角色关联授予 PRODUCT_OPERATOR，使当前数据库角色成为权限校验依据。
        jdbc=new JdbcTemplate(ds);manager=new DataSourceTransactionManager(ds);jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (950001,'rebuild_admin','synthetic-unused','Synthetic admin','ACTIVE'),(950002,'rebuild_operator','synthetic-unused','Synthetic operator','ACTIVE')");jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 950001,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 950002,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        // 创建 ES HTTP 传输层与 JSON 映射。
        // 创建真实 ES 客户端。
        transport=new RestClientTransport(RestClient.builder(new HttpHost(ES.getHost(),ES.getMappedPort(9200))).build(),new JacksonJsonpMapper());es=new ElasticsearchClient(transport);
        // 读取当前模型故障模式，决定返回成功、配额失败、停滞或提前 EOF。
        // 选择本机回环地址与随机可用端口，隔离合成模型服务。
        // 给本地服务配置测试线程池。
        provider=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);provider.setExecutor(PROVIDER_THREADS);provider.createContext("/v1/embeddings",exchange->{try(exchange){var input=JSON.readTree(exchange.getRequestBody());assertThat(input.path("model").asText()).isEqualTo("synthetic-rebuild");assertThat(input.path("dimensions").asInt()).isEqualTo(2);int n=REQUESTS.incrementAndGet();if("BLOCK".equals(MODE.get())){entered.countDown();try{if(!release.await(15,TimeUnit.SECONDS))throw new java.io.IOException("Synthetic provider barrier timed out");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new java.io.IOException("Synthetic provider interrupted");}}
            // 设置本地桩的响应内容类型，让客户端按 JSON 错误或 SSE 流解析。
            // 读取当前模型故障模式，决定返回成功、配额失败、停滞或提前 EOF。
            // 将合成上游响应编码为 JSON 字节。
            // 写出本地合成服务的 HTTP 状态和响应长度。
            // 把当前合成响应字节写入真实 HTTP 响应体，让客户端读取受控上游结果。
            // 启动本地合成服务或独立测试工作进程。
            boolean fail="DOWN".equals(MODE.get())||("FLAKY".equals(MODE.get())&&n<3);byte[] body=JSON.writeValueAsBytes(fail?Map.of("error",Map.of("message","SYNTHETIC_UPSTREAM_DO_NOT_PERSIST")):Map.of("data",List.of(Map.of("index",0,"embedding",List.of(1.0,0.0)))));exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(fail?503:200,body.length);exchange.getResponseBody().write(body);}});provider.start();
    }
    // 建立当前用例隔离的合成数据与服务依赖。
    @BeforeEach void fixture()throws Exception{
        // 创建并发信号闩以固定测试交错顺序。
        // 设置原子状态或故障模式。
        REQUESTS.set(0);BUDGET_ATTEMPTS.set(0);MODE.set("SUCCESS");entered=new CountDownLatch(1);release=new CountDownLatch(1);actor.set(950001);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        // 更新用户账户的 status='ACTIVE'，构造当前测试需要的状态或故障条件。
        // 更新角色的 status='ACTIVE'，构造当前测试需要的状态或故障条件。
        // 补入角色权限关联，建立本场景需要的当前权限。
        jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id IN (950001,950002)");jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PLATFORM_ADMIN'");jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='maintenance:manage' WHERE r.role_code='PLATFORM_ADMIN'");
        // 更新商品的 status='OFF_SALE',version=2,search_version=0，构造当前测试需要的状态或故障条件。
        // 更新商品的 status='ON_SALE'，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE mall_product SET status='OFF_SALE',version=2,search_version=0");jdbc.update("UPDATE mall_product SET status='ON_SALE' WHERE id=88010001");
        // 构造 ProductSearchIndexProperties 的测试配置，固定功能开关、批量和超时等行为。
        // 更新测试资源命名空间，供当前场景后续步骤读取。
        // 按部署命名空间管理物理索引、映射契约与读别名。
        // 设置测试索引读别名的目标代际。
        namespace="rebuild-exec-"+UUID.randomUUID().toString().substring(0,8);var indexProps=new ProductSearchIndexProperties(1,2,"ik_smart");indexes=new ProductSearchIndexProvisioner(new org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate(es),new DeploymentResourceProperties("test","test","test",namespace),indexProps);indexes.switchReadAlias(null);
        // 组合商品、分类、品牌、属性与投影状态仓储，读取完整目录索引快照。
        catalog=transactional(new CatalogProductIndexQueryService(new JdbcProductAdministrationRepository(jdbc,JSON),new JdbcCategoryRepository(jdbc),new JdbcBrandRepository(jdbc),new JdbcProductIndexAttributeRepository(jdbc),new JdbcProductProjectionStateRepository(jdbc)));
        // 只显式建立旧活跃代际；目标代际与逐商品清单由实际执行器生成。
        // Explicit old-active fixture; target generation and item manifest are produced by the real executor.
        // 创建 ElasticsearchProductIndexStore，操作或观察真实测试物理索引。
        // 取得当前目录或预算快照。
        var old=catalog.snapshot(88010001).orElseThrow();new ElasticsearchProductIndexStore(es).upsert(indexes.configuredContract(),new ProductIndexAssembler(t->List.of(new EmbeddingVector(0,List.of(1.0,0.0)))).assemble(old.product().orElseThrow(),2));
        // 配置本地合成向量模型的地址、名称、维度与超时。
        // 构造 EmbeddingContractDescriptor 测试对象，并传入本场景需要的参数。
        var modelProps=new EmbeddingProperties("http://127.0.0.1:"+provider.getAddress().getPort()+"/v1","synthetic-key","synthetic-rebuild",2,Duration.ofSeconds(3),10,2);descriptor=new EmbeddingContractDescriptor(modelProps);
        // 构造 OpenAiCompatibleEmbeddingClient，将外部调用指向测试专用上游。
        var model=new OpenAiCompatibleEmbeddingClient(modelProps,JSON,HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build(),kind->{assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();BUDGET_ATTEMPTS.incrementAndGet();});
        // 装配从数据库读取活跃及构建代际的路由服务，避免依赖进程内状态。
        // 组合目录组装、代际路由、向量复用与 ES 写入端口，执行实际商品投影。
        // 创建 JdbcProductRebuildRepository，通过真实 SQL 读取或写入相应业务记录。
        // 构造 ProductRebuildProperties 的测试配置，固定功能开关、批量和超时等行为。
        var routing=transactional(new ProductIndexRoutingService(new JdbcProductIndexRoutingRepository(jdbc)));indexing=transactional(new ProductIndexingService(indexes,new ProductIndexAssembler(model),new ElasticsearchProductIndexStore(es),routing,new ElasticsearchProductIndexReuseReader(es)));repository=transactional(new JdbcProductRebuildRepository(jdbc));properties=new ProductRebuildProperties(true,1,1000,0,1000,Duration.ofSeconds(30));
        // 组合当前目录、路由、向量契约与维护权限，处理重建预览及显式准入。
        // 装配重建任务领取、预算预留和检查点服务，拒绝到期或被接管的旧租约。
        // 创建场景所需线程池，支持受控并发或心跳调度。
        // 组合目录扫描、索引写入与租约服务，执行实际全目录构建及心跳。
        // 装配重建轮询入口，按实际命名空间领取并运行任务。
        service=transactional(new ProductRebuildService(repository,catalog,routing,indexes,indexProps,descriptor,properties,()->Optional.of(new CurrentPrincipal(actor.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))),new TraceIdGenerator(),Clock.systemUTC()));leases=transactional(new ProductRebuildLeaseService(repository,Clock.systemUTC()));heartbeat=Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().factory());executor=transactional(new ProductRebuildExecutor(leases,catalog,indexing,indexes,indexProps,descriptor,properties,heartbeat,Clock.systemUTC()));scheduler=new ProductRebuildScheduler(leases,executor,indexes);
        // 断言 preview.products()等于 12。
        // 通过 HTTP 取得人工核对所需的实时物理索引观察结果。
        // 断言 preview.maximumCallReservation()等于 3。
        // 构造 ProductRebuildCommand，显式绑定请求标识、预期版本与操作确认。
        var preview=service.preview();assertThat(preview.products()).isEqualTo(12);assertThat(preview.maximumCallReservation()).isEqualTo(3);command=new ProductRebuildCommand(UUID.randomUUID(),preview.activeGeneration(),preview.contractFingerprint(),12,3,"REBUILD");
    }
    // 释放测试创建的连接、传输层或线程资源。
    // 参数 info：测试方法的名称等元信息。
    // 释放对应信号闩，让等待线程继续处理。
    // 逐个处理 threads){t.shutdownNow()，验证每条记录或等待每个并发结果。
    // 断言 t.awaitTermination(10,TimeUnit.SECONDS)为真。
    // 请求中断测试线程池任务并关闭执行器。
    // 读取商品索引重建任务的实际数据库事实，作为接口返回值之外的核对依据。
    @AfterEach void close(TestInfo info)throws Exception{release.countDown();for(var t:threads){t.shutdownNow();assertThat(t.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}heartbeat.shutdownNow();evidence.add(Map.of("case",info.getTestMethod().orElseThrow().getName(),"modelHttpRequests",REQUESTS.get(),"dailyBudgetAttempts",BUDGET_ATTEMPTS.get(),"jobs",jdbc.queryForList("SELECT status,processed_count,embedding_call_count FROM ops_product_index_rebuild WHERE namespace=? ORDER BY id",namespace),"applicationHttpRequests",0));}
    // 归档共享证据并关闭本地模型服务及客户端资源。
    // 确定当前场景的验收证据或合成资源文件路径。
    // 创建本次验收证据的父目录，供结果写出。
    // 将请求与业务事实以可读 JSON 归档到测试输出目录。
    // 按 (provider!=null) 条件决定是否处理当前请求或退出等待。
    // 请求中断测试线程池任务并关闭执行器。
    // 按 (transport!=null) 条件决定是否处理当前请求或退出等待。
    @AfterAll static void closeAll()throws Exception{Path p=Path.of("target/gates/product-rebuild-execution-db.json");Files.createDirectories(p.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("cases",evidence,"scope","Internal production admission/lease/scheduler/executor with actual MySQL/ES and local retrying model HTTP; catalog and principal fixtures explicit","limitations","Explicit poll invocation, direct synthetic catalog/ACL/lease fault fixtures; not operator HTTP/JWT, automatic scheduling, real model or alias publication"));if(provider!=null)provider.stop(0);PROVIDER_THREADS.shutdownNow();if(transport!=null)transport.close();}
    // 提交当前显式确认或操作请求，并返回任务结果。
    long request(){return Long.parseLong(service.request(command).id());}
    // 读取任务的数据库状态、进度、预算与租约信息。
    // 参数 id：当前操作的业务主键。
    Map job(long id){return jdbc.queryForMap("SELECT status,error_code,processed_count,embedding_call_count,scan_after_id,lease_owner,lease_token FROM ops_product_index_rebuild WHERE id=?",id);}
    // 有界轮询真实重建调度器，直到任务到达可判定的终态。
    // 参数 id：当前操作的业务主键。
    // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
    // 按 ("READY".equals(status) 条件决定是否处理当前请求或退出等待。
    // 轮询实际调度器，使当前可领取任务进入执行。
    // 当前测试前置条件或等待结果不成立，直接报告断言失败。
    void finish(long id){for(int n=0;n<16;n++){String status=service.detail(id).status();if("READY".equals(status)||"FAILED".equals(status)||"CANCELLED".equals(status))return;scheduler.poll();}throw new AssertionError("Synthetic rebuild did not reach a bounded end state");}
    // 核对活跃代际、读别名与搜索确认版本保持不变。
    // 读取 ES 实际别名关联的物理索引集合，核对发布后的真实路由。
    // 断言 商品索引代际路由状态的 active_generation 查询值等于 1。
    // 断言 商品的 search_version 查询值为零。
    void activeUnchanged()throws Exception{assertThat(es.indices().getAlias(r->r.name(namespace+"_product_read")).result().keySet()).containsExactly(namespace+"_product_v1");assertThat(jdbc.queryForObject("SELECT active_generation FROM ops_product_index_state WHERE namespace=?",Integer.class,namespace)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT search_version FROM mall_product WHERE id=88010001",Integer.class)).isZero();}
    // 断言业务调用抛出指定错误码，避免只检查异常类型。
    // 参数 task：待执行的业务操作；expected：预期业务值或 HTTP 状态。
    void code(Runnable task,ErrorCode expected){assertThatThrownBy(task::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(expected));}

    // 验证全目录扫描同时生成商品与墓碑并到达 READY，读别名保持不变。
    @Test void fullCatalogReachesReadyWithTombstonesAndNoAliasChange()throws Exception{
        // 断言 job(id)含有键值 "status","READY"。
        // 提交显式操作确认并申请任务。
        // 按命名空间与代际计算测试物理索引名。
        // 轮询重建工作直到达到有界终态。
        // 断言 REQUESTS.get()等于 1。
        // 断言 BUDGET_ATTEMPTS.get()等于 1。
        // 断言 es.count(r->r.index(namespace+"_product_v2")).count()等于 12。
        // 断言 商品索引重建逐项清单记录数等于 12。
        // 核对当前活跃索引及确认版本保持不变。
        // 断言 es.get(r->r.index(namespace+"_product_v1").id("88010001"),Map.class).seqNo()等于 before.seqNo()。
        // 断言 操作审计记录数等于 1。
        long id=request();var before=es.get(r->r.index(namespace+"_product_v1").id("88010001"),Map.class);finish(id);assertThat(job(id)).containsEntry("status","READY").containsEntry("processed_count",12L).containsEntry("embedding_call_count",3L).containsEntry("lease_owner",null).containsEntry("lease_token",null);assertThat(REQUESTS.get()).isEqualTo(1);assertThat(BUDGET_ATTEMPTS.get()).isEqualTo(1);assertThat(es.count(r->r.index(namespace+"_product_v2")).count()).isEqualTo(12);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,id)).isEqualTo(12);activeUnchanged();assertThat(es.get(r->r.index(namespace+"_product_v1").id("88010001"),Map.class).seqNo()).isEqualTo(before.seqNo());assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_REBUILD' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);
    }
    // 验证模型适配器重试占用预留预算，运行中目录增长不能突破调用限额。
    @Test void adapterRetriesFitReservationAndRuntimeCatalogGrowthCannotOverspend()throws Exception{
        // 断言 job(id)含有键值 "status","BUILDING"。
        // 提交显式操作确认并申请任务。
        // 更新商品的 status='ON_SALE',version=3，构造当前测试需要的状态或故障条件。
        // 设置原子状态或故障模式。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 断言 REQUESTS.get()等于 3。
        // 断言 job(id)含有键值 "status","FAILED"。
        // 核对当前活跃索引及确认版本保持不变。
        // 断言 商品索引代际路由状态的 building_job_id 查询值为空。
        long id=request();jdbc.update("UPDATE mall_product SET status='ON_SALE',version=3 WHERE id=88010002");MODE.set("FLAKY");scheduler.poll();assertThat(job(id)).containsEntry("status","BUILDING").containsEntry("processed_count",1L).containsEntry("embedding_call_count",3L);assertThat(REQUESTS.get()).isEqualTo(3);scheduler.poll();assertThat(job(id)).containsEntry("status","FAILED").containsEntry("error_code","EMBEDDING_LIMIT_REACHED").containsEntry("processed_count",1L).containsEntry("embedding_call_count",3L);assertThat(REQUESTS.get()).isEqualTo(3);activeUnchanged();assertThat(jdbc.queryForObject("SELECT building_job_id FROM ops_product_index_state WHERE namespace=?",Long.class,namespace)).isNull();
    }
    // 验证上游失败保留已预留成本和幂等失败记录，新请求使用新的目标代际。
    @Test void providerFailureKeepsBudgetAndIdempotentFailureButAllocatesFreshNextGeneration()throws Exception{
        // 断言 job(id)含有键值 "status","FAILED"。
        // 提交显式操作确认并申请任务。
        // 设置原子状态或故障模式。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 断言 REQUESTS.get()等于 3。
        // 断言 service.request(command).id()等于 Long.toString(id)。
        // 核对当前活跃索引及确认版本保持不变。
        // 构造 ProductRebuildCommand，显式绑定请求标识、预期版本与操作确认。
        // 断言 service.request(next).targetGeneration()等于 3。
        long id=request();MODE.set("DOWN");scheduler.poll();assertThat(job(id)).containsEntry("status","FAILED").containsEntry("embedding_call_count",3L).containsEntry("processed_count",0L);assertThat(REQUESTS.get()).isEqualTo(3);assertThat(service.request(command).id()).isEqualTo(Long.toString(id));assertThat(REQUESTS.get()).isEqualTo(3);activeUnchanged();var next=new ProductRebuildCommand(UUID.randomUUID(),1,command.expectedContractFingerprint(),12,3,"REBUILD");assertThat(service.request(next).targetGeneration()).isEqualTo(3);
    }
    // 验证数据库当前权限优先于伪造角色声明，撤权会阻止后续模型成本。
    @Test void currentDatabasePermissionOverridesForgedRoleClaimsAndRevocationStopsCost()throws Exception{
        // 断言 job(id)含有键值 "status","FAILED"。
        // 设置原子状态或故障模式。
        // 核对操作被拒绝时的具体业务错误码。
        // 提交显式操作确认并申请任务。
        // 撤销角色的当前权限关联，检验缓存或令牌不能替代数据库授权。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 断言 REQUESTS.get()为零。
        // 核对当前活跃索引及确认版本保持不变。
        actor.set(950002);code(()->service.request(command),ErrorCode.ACCESS_DENIED);actor.set(950001);long id=request();jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='maintenance:manage'");code(()->service.detail(id),ErrorCode.ACCESS_DENIED);scheduler.poll();assertThat(job(id)).containsEntry("status","FAILED").containsEntry("error_code","REQUESTOR_PERMISSION_REVOKED").containsEntry("embedding_call_count",0L);assertThat(REQUESTS.get()).isZero();activeUnchanged();
    }
    // 在模型请求进行中取消任务，验证迟到检查点被拒且已预留预算不退还。
    @Test void cancelDuringActualModelRequestFencesCheckpointAndDoesNotRefundReservation()throws Exception{
        // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
        // 提交显式操作确认并申请任务。
        // 设置原子状态或故障模式。
        // 创建场景所需线程池，支持受控并发或心跳调度。
        // 将本次观察结果加入集合。
        long id=request();MODE.set("BLOCK");var t=Executors.newSingleThreadExecutor();threads.add(t);var future=t.submit(scheduler::poll);
        // 断言 entered.await(10,TimeUnit.SECONDS)含有键值 "embedding_call_count",3L。
        // 断言 entered.await(10,TimeUnit.SECONDS)为真。
        // 断言 job(id)含有键值 "embedding_call_count",3L。
        // 断言 service.cancel(id).status()等于 "CANCELLED"。
        // 无论断言是否成功，都释放阻塞线程。
        try{assertThat(entered.await(10,TimeUnit.SECONDS)).isTrue();assertThat(job(id)).containsEntry("embedding_call_count",3L);assertThat(service.cancel(id).status()).isEqualTo("CANCELLED");assertThat(service.cancel(id).status()).isEqualTo("CANCELLED");}finally{release.countDown();}
        // 断言 job(id)含有键值 "status","CANCELLED"。
        // 在有限超时内取得异步结果，确保并发操作实际完成。
        // 断言 商品索引重建逐项清单记录数为零。
        // 断言 操作审计记录数等于 1。
        // 核对当前活跃索引及确认版本保持不变。
        future.get(15,TimeUnit.SECONDS);assertThat(job(id)).containsEntry("status","CANCELLED").containsEntry("embedding_call_count",3L).containsEntry("processed_count",0L);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,id)).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_REBUILD_CANCELLED' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(1);activeUnchanged();
    }
    // 验证持有租约的重建任务过期后失败，不重复向量化且旧租约不能提交。
    @Test void expiredOwnedRebuildFailsWithoutReembeddingAndOldClaimCannotCommit()throws Exception{
        // 断言 leases.reserve(claim,88010001,3)含有键值 "status","FAILED"。
        // 提交显式操作确认并申请任务。
        // 按当前租约规则领取待处理任务。
        // 断言 leases.reserve(claim,88010001,3)为真。
        // 更新商品索引重建任务的 lease_until=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND，构造当前测试需要的状态或故障条件。
        // 断言 leases.claim(namespace,"replacement")为空集合或空值。
        // 断言 job(id)含有键值 "status","FAILED"。
        // 断言 leases.checkpoint(claim,88010001,2)为假。
        // 断言 REQUESTS.get()为零。
        // 核对当前活跃索引及确认版本保持不变。
        long id=request();var claim=leases.claim(namespace,"lost-worker").orElseThrow();assertThat(leases.reserve(claim,88010001,3)).isTrue();jdbc.update("UPDATE ops_product_index_rebuild SET lease_until=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?",id);assertThat(leases.claim(namespace,"replacement")).isEmpty();assertThat(job(id)).containsEntry("status","FAILED").containsEntry("error_code","WORKER_LEASE_EXPIRED").containsEntry("embedding_call_count",3L);assertThat(leases.checkpoint(claim,88010001,2)).isFalse();assertThat(REQUESTS.get()).isZero();activeUnchanged();
    }
    // 让准入审计失败，验证任务、构建槽位和代际分配整体回滚。
    @Test void admissionAuditFailureRollsBackJobBindingAndGeneration()throws Exception{
        // 断言 商品索引重建任务记录数等于 2。
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        // 核对操作被拒绝时的具体业务错误码。
        // 断言 商品索引重建任务记录数为零。
        // 断言 商品索引代际路由状态记录数为零。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        // 断言 service.request(command).targetGeneration()等于 2。
        // 断言 REQUESTS.get()为零。
        jdbc.execute("CREATE TRIGGER reject_rebuild_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='PRODUCT_INDEX_REBUILD' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic audit rejection'; END IF; END");try{code(()->service.request(command),ErrorCode.DEPENDENCY_UNAVAILABLE);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE namespace=?",Integer.class,namespace)).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_state WHERE namespace=?",Integer.class,namespace)).isZero();}finally{jdbc.execute("DROP TRIGGER reject_rebuild_audit");}assertThat(service.request(command).targetGeneration()).isEqualTo(2);assertThat(REQUESTS.get()).isZero();
    }
    // 验证限额不足或同幂等键负载改变均不会额外创建任务。
    // 构造 ProductRebuildCommand，显式绑定请求标识、预期版本与操作确认。
    // 核对操作被拒绝时的具体业务错误码。
    // 提交显式操作确认并申请任务。
    // 断言 商品索引重建任务记录数等于 1。
    // 断言 service.request(command).id()等于 Long.toString(id)。
    @Test void insufficientLimitsAndChangedRequestDoNotCreateAnotherJob(){var tooSmall=new ProductRebuildCommand(command.requestId(),1,command.expectedContractFingerprint(),11,3,"REBUILD");code(()->service.request(tooSmall),ErrorCode.VALIDATION_FAILED);long id=request();code(()->service.request(new ProductRebuildCommand(command.requestId(),1,command.expectedContractFingerprint(),12,4,"REBUILD")),ErrorCode.STATE_CONFLICT);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE namespace=?",Integer.class,namespace)).isEqualTo(1);assertThat(service.request(command).id()).isEqualTo(Long.toString(id));}
    // 并发提交同一请求，要求只落一条任务与一条审计。
    @Test void concurrentSameRequestCreatesOneJobAndOneAudit()throws Exception{
        // 创建并发信号闩以固定测试交错顺序。
        // 创建场景所需线程池，支持受控并发或心跳调度。
        // 将本次观察结果加入集合。
        // 在指定超时内等待并发屏障或业务条件成立。
        // 返回service.request(command).id()，供场景后续操作或断言复用。
        // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
        // 释放对应信号闩，让等待线程继续处理。
        // 在有限超时内取得异步结果，确保并发操作实际完成。
        // 断言 b.get(10,TimeUnit.SECONDS)等于 id。
        // 断言 商品索引重建任务记录数等于 1。
        // 断言 操作审计记录数等于 1。
        var start=new CountDownLatch(1);var t=Executors.newFixedThreadPool(2);threads.add(t);Callable<String> create=()->{start.await();return service.request(command).id();};var a=t.submit(create);var b=t.submit(create);start.countDown();String id=a.get(10,TimeUnit.SECONDS);assertThat(b.get(10,TimeUnit.SECONDS)).isEqualTo(id);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE namespace=?",Integer.class,namespace)).isEqualTo(1);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_REBUILD' AND target_id=?",Integer.class,id)).isEqualTo(1);
    }
    // 让逐商品检查点写入失败，验证扫描游标不推进且已预留成本仍保留。
    @Test void itemCheckpointRejectionCannotAdvanceCursorOrLoseReservedCost()throws Exception{
        // 断言 job(id)含有键值 "status","FAILED"。
        // 提交显式操作确认并申请任务。
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        // 轮询实际调度器，使当前可领取任务进入执行。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        // 断言 商品索引重建任务的 scan_after_id 查询值为零。
        // 断言 商品索引重建逐项清单记录数为零。
        // 核对当前活跃索引及确认版本保持不变。
        long id=request();jdbc.execute("CREATE TRIGGER reject_rebuild_item BEFORE INSERT ON ops_product_index_rebuild_item FOR EACH ROW BEGIN IF NEW.job_id="+id+" THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic checkpoint rejection'; END IF; END");try{scheduler.poll();}finally{jdbc.execute("DROP TRIGGER reject_rebuild_item");}assertThat(job(id)).containsEntry("status","FAILED").containsEntry("processed_count",0L).containsEntry("embedding_call_count",3L);assertThat(jdbc.queryForObject("SELECT scan_after_id FROM ops_product_index_rebuild WHERE id=?",Long.class,id)).isZero();assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=?",Integer.class,id)).isZero();activeUnchanged();
    }
    // 通过 Spring 代理添加生产事务拦截器，使直接构造的服务仍执行真实事务边界。
    // 参数 target：被附加事务边界的服务实例。
    // 创建服务代理工厂以安装生产事务拦截器。
    // 使用类代理以保留被测服务类型。
    // 创建读取事务注解的 Spring 拦截器。
    // 返回(T)proxy.getProxy()，供场景后续操作或断言复用。
    @SuppressWarnings("unchecked")static <T>T transactional(T target){var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);proxy.addAdvice(new TransactionInterceptor(manager,new AnnotationTransactionAttributeSource()));return (T)proxy.getProxy();}
}
