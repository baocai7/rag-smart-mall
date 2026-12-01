// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入数据库主键生成器，避免并发夹具主键冲突。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入部署资源隔离配置相关类型，供当前集成场景装配与验证。
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.application.*;
// 引入向量模型契约与客户端相关类型，供当前集成场景装配与验证。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.*;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.transport.rest_client.RestClientTransport;
// 引入 Java 金额的精确十进制表示工具。
import java.math.BigDecimal;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.*;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.AtomicInteger;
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
import org.springframework.dao.DataIntegrityViolationException;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.jdbc.datasource.*;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.interceptor.TransactionInterceptor;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.*;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.*;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.wait.strategy.Wait;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 本类验证合成路由夹具下的代际行为；重建准入、全量扫描和真实别名发布由各自验收场景覆盖。
/** Synthetic routing fixtures; admission, full scan and actual alias publication are separate acceptance work. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证商品索引代际路由与双写的集成行为。
class ProductIndexRoutingIT {
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false)
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令；设置容器启动参数。
            .withDatabaseName("product_routing_it").withUsername("test").withPassword("synthetic-test").withCommand("--log-bin-trust-function-creators=1");
    // 声明真实 Elasticsearch 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(n->false)
            // 设置单节点、测试认证或内存等容器环境参数。
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ingest.geoip.downloader.enabled","false")
            // 将容器服务端口映射到宿主随机端口；设置单节点、测试认证或内存等容器环境参数；等待真实依赖就绪后再开始用例。
            .withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 保存 直接核对数据库事实的 JDBC 模板、数据库事务管理器、Elasticsearch HTTP 传输层、Elasticsearch 客户端，供本类场景共享。
    // 保存 直接核对数据库事实的 JDBC 模板，供本类场景共享。
    // 保存 数据库事务管理器，供本类场景共享。
    // 保存 Elasticsearch HTTP 传输层，供本类场景共享。
    // 保存 Elasticsearch 客户端，供本类场景共享。
    static JdbcTemplate jdbc;static DataSourceTransactionManager manager;static RestClientTransport transport;static ElasticsearchClient es;
    // 保存 测试资源命名空间、索引任务标识或任务记录、商品物理索引与别名管理器、索引代际路由服务、被测持久化仓储，供后续测试步骤使用。
    // 保存 测试资源命名空间，供后续测试步骤使用。
    // 保存 索引任务标识或任务记录，供后续测试步骤使用。
    // 保存 商品物理索引与别名管理器，供后续测试步骤使用。
    // 保存 索引代际路由服务，供后续测试步骤使用。
    // 保存 被测持久化仓储，供后续测试步骤使用。
    // 保存 商品投影写入服务，供后续测试步骤使用。
    // 保存 外部端口调用计数器，供后续测试步骤使用。
    String namespace;long job;ProductSearchIndexProvisioner indexes;ProductIndexRoutingService routes;JdbcProductIndexRoutingRepository repository;ProductIndexingService indexing;AtomicInteger calls;
    // 初始化共享测试依赖、数据库结构和客户端。
    @BeforeAll static void setup(){
        // 创建连接测试 MySQL 的数据源。
        // 按项目真实迁移路径配置测试表结构，并禁用占位替换以保留 SQL 内容。
        // 创建直接核对数据库事实的 SQL 模板。
        // 创建数据库事务管理器。
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();jdbc=new JdbcTemplate(ds);manager=new DataSourceTransactionManager(ds);
        // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (950001,'routing_fixture','synthetic-unused','Synthetic','ACTIVE')");
        // 创建 ES HTTP 传输层与 JSON 映射。
        // 创建真实 ES 客户端。
        transport=new RestClientTransport(RestClient.builder(new HttpHost(ES.getHost(),ES.getMappedPort(9200))).build(),new JacksonJsonpMapper());es=new ElasticsearchClient(transport);
    }
    // 释放测试创建的连接、传输层或线程资源。
    @AfterAll static void close()throws Exception{if(transport!=null)transport.close();}
    // 建立当前用例隔离的合成数据与服务依赖。
    @BeforeEach void fixture(){
        // 插入具有指定代际和状态的索引重建夹具。
        // 更新测试资源命名空间，供当前场景后续步骤读取。
        // 更新索引任务标识或任务记录，供当前场景后续步骤读取。
        namespace="routing-it-"+UUID.randomUUID().toString().substring(0,8);job=IdWorker.getId();insertJob(job,2,"BUILDING");
        // 向商品索引代际路由状态写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,building_job_id) VALUES (?,1,2,2,?)",namespace,job);
        // 按部署命名空间管理物理索引、映射契约与读别名。
        indexes=new ProductSearchIndexProvisioner(new ElasticsearchTemplate(es),new DeploymentResourceProperties("test","test","test",namespace),new ProductSearchIndexProperties(1,2,"ik_smart"));
        // 创建 JdbcProductIndexRoutingRepository，通过真实 SQL 读取或写入相应业务记录。
        // 装配从数据库读取活跃及构建代际的路由服务，避免依赖进程内状态。
        // 创建线程安全调用计数器。
        repository=new JdbcProductIndexRoutingRepository(jdbc);routes=transactional(new ProductIndexRoutingService(repository));calls=new AtomicInteger();
        // 组合目录组装、代际路由、向量复用与 ES 写入端口，执行实际商品投影。
        indexing=new ProductIndexingService(indexes,new ProductIndexAssembler(text->{assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();calls.incrementAndGet();return List.of(new EmbeddingVector(0,List.of(1.0,0.0)));}),new ElasticsearchProductIndexStore(es),routes,new ElasticsearchProductIndexReuseReader(es));
    }
    // 插入具有指定代际和状态的索引重建夹具。
    // 参数 id：当前操作的业务主键；generation：待观察或操作的索引代际；status：预期状态或记录的业务状态。
    void insertJob(long id,int generation,String status){jdbc.update("""
            INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,
                source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status)
            VALUES (?,?,?,950001,UNHEX(REPLACE(?, '-', '')),UNHEX(SHA2(?,256)),1,?,2,100,100,?)
            """,id,"RI-"+id,namespace,UUID.randomUUID().toString(),"request-"+id,generation,status);}
    // 构造指定版本和标题的合成商品目录快照。
    // 参数 version：预期业务版本或配置版本；title：用于版本冲突或投影核对的商品标题。
    CatalogProductProjectionSnapshot product(long version,String title){
        // 构造商品版本及其当前目录事实，区分正常商品与删除墓碑，并返回该测试对象。
        return new CatalogProductProjectionSnapshot(100,version,Optional.of(new CatalogProductIndexView(100,"P-100",title,"",null,"",7,List.of("7"),List.of(),"Synthetic description",List.of(),List.of(new CatalogProductIndexView.Sku(200,"S-200",new BigDecimal("99.00"),Map.of(),1)),"ON_SALE",version,LocalDateTime.of(2026,10,26,12,0))));
    }
    // 从指定物理索引读回商品文档内容。
    // 参数 generation：待观察或操作的索引代际。
    Map source(int generation)throws Exception{return es.get(r->r.index(namespace+"_product_v"+generation).id("100"),Map.class).source();}
    // 建立映射不匹配的构建中物理索引，模拟目标索引契约错误。
    void invalidBuilding()throws Exception{es.indices().create(r->r.index(namespace+"_product_v2").mappings(m->m.properties("wrong",f->f.keyword(k->k))));}

    // 验证增量投影同时写入活跃和构建代际，重建服务实例后仍读取持久化的活跃代际。
    @Test void actualDualWriteAndPersistedGenerationSurviveNewServiceInstance()throws Exception{
        // 断言 calls.get()等于 1。
        // 将当前商品事实写入索引代际。
        // 断言 版本 字段值等于 4。
        indexing.write(product(4,"Synthetic headphones"));assertThat(calls.get()).isEqualTo(1);assertThat(source(1).get("version")).isEqualTo(4);assertThat(source(2).get("version")).isEqualTo(4);
        // 这里直接切换数据库夹具状态，只验证持久化路由，不能作为真实别名发布的证明。
        // Fixture transition only: this test does not claim actual alias publication.
        // 更新商品索引代际路由状态的 active_generation=2,building_job_id=NULL,revision=revision+1，构造当前测试需要的状态或故障条件。
        new TransactionTemplate(manager).executeWithoutResult(s->{jdbc.update("UPDATE ops_product_index_state SET active_generation=2,building_job_id=NULL,revision=revision+1 WHERE namespace=?",namespace);jdbc.update("UPDATE ops_product_index_rebuild SET status='PUBLISHED' WHERE id=?",job);});
        // 装配从数据库读取活跃及构建代际的路由服务，避免依赖进程内状态。
        // 组合目录组装、代际路由、向量复用与 ES 写入端口，执行实际商品投影。
        var restarted=transactional(new ProductIndexRoutingService(new JdbcProductIndexRoutingRepository(jdbc)));var writer=new ProductIndexingService(indexes,new ProductIndexAssembler(text->{calls.incrementAndGet();return List.of(new EmbeddingVector(0,List.of(1.0,0.0)));}),new ElasticsearchProductIndexStore(es),restarted,new ElasticsearchProductIndexReuseReader(es));
        // 断言 restarted.resolve(indexes.configuredContract()).activeGeneration()等于 2。
        // 将当前商品事实写入索引代际。
        // 断言 版本 字段值等于 4。
        // 断言 版本 字段值等于 5。
        // 断言 calls.get()等于 2。
        writer.write(product(5,"New version"));assertThat(restarted.resolve(indexes.configuredContract()).activeGeneration()).isEqualTo(2);assertThat(source(1).get("version")).isEqualTo(4);assertThat(source(2).get("version")).isEqualTo(5);assertThat(calls.get()).isEqualTo(2);
    }
    // 验证未发布构建索引失效时原子清除构建绑定，活跃索引仍可接受更新。
    @Test void invalidUnpublishedBuildingFailsAtomicallyAndActiveStillAcceptsUpdate()throws Exception{
        // 断言 商品标题 字段值等于 "Valid active"。
        // 建立映射不匹配的构建中物理索引，模拟目标索引契约错误。
        // 将当前商品事实写入索引代际。
        // 断言 calls.get()等于 1。
        invalidBuilding();indexing.write(product(4,"Valid active"));assertThat(source(1).get("title")).isEqualTo("Valid active");assertThat(calls.get()).isEqualTo(1);
        // 断言 商品索引重建任务的 status,error_code 查询值含有键值 "status","FAILED"。
        // 断言 routes.resolve(indexes.configuredContract()).buildingJobId()为空。
        // 断言 商品索引代际路由状态的 last_allocated_generation 查询值等于 2。
        assertThat(jdbc.queryForMap("SELECT status,error_code FROM ops_product_index_rebuild WHERE id=?",job)).containsEntry("status","FAILED").containsEntry("error_code","BUILDING_INDEX_UNAVAILABLE");assertThat(routes.resolve(indexes.configuredContract()).buildingJobId()).isNull();assertThat(jdbc.queryForObject("SELECT last_allocated_generation FROM ops_product_index_state WHERE namespace=?",Integer.class,namespace)).isEqualTo(2);
        // 验证该故障路径被拒绝，并抛出 DataIntegrityViolationException。
        assertThatThrownBy(()->insertJob(IdWorker.getId(),2,"PENDING")).isInstanceOf(DataIntegrityViolationException.class);
        // 断言 routes.resolve(indexes.configuredContract()).buildingGeneration()等于 3。
        // 保存 下一时点或下一轮结果，供后续测试步骤使用。
        // 插入具有指定代际和状态的索引重建夹具。
        // 更新商品索引代际路由状态的 building_job_id=?,last_allocated_generation=3，构造当前测试需要的状态或故障条件。
        long next=IdWorker.getId();insertJob(next,3,"PENDING");jdbc.update("UPDATE ops_product_index_state SET building_job_id=?,last_allocated_generation=3 WHERE namespace=?",next,namespace);assertThat(routes.resolve(indexes.configuredContract()).buildingGeneration()).isEqualTo(3);
    }
    // 验证发布中的代际不可被自动放弃，也不能仅推进旧索引。
    @Test void publishingGenerationCannotBeAbandonedOrAdvanceOnlyOldIndex()throws Exception{
        // 验证该故障路径被拒绝，并抛出 ProductIndexExecutionException。
        // 更新商品索引重建任务的 status='PUBLISHING'，构造当前测试需要的状态或故障条件。
        // 建立映射不匹配的构建中物理索引，模拟目标索引契约错误。
        // 断言 calls.get()为零。
        // 断言 商品索引重建任务的 status 查询值等于 "PUBLISHING"。
        // 断言 routes.resolve(indexes.configuredContract()).buildingJobId()等于 job。
        jdbc.update("UPDATE ops_product_index_rebuild SET status='PUBLISHING' WHERE id=?",job);invalidBuilding();assertThatThrownBy(()->indexing.write(product(4,"Hold both"))).isInstanceOf(ProductIndexExecutionException.class);assertThat(calls.get()).isZero();assertThat(jdbc.queryForObject("SELECT status FROM ops_product_index_rebuild WHERE id=?",String.class,job)).isEqualTo("PUBLISHING");assertThat(routes.resolve(indexes.configuredContract()).buildingJobId()).isEqualTo(job);
        // 验证该故障路径被拒绝，并抛出 DataIntegrityViolationException。
        // 断言 es.count(r->r.index(namespace+"_product_v1")).count()为零。
        assertThat(es.count(r->r.index(namespace+"_product_v1")).count()).isZero();assertThatThrownBy(()->insertJob(IdWorker.getId(),3,"PENDING")).isInstanceOf(DataIntegrityViolationException.class);
    }
    // 制造同版本不同内容的构建文档，验证放弃冲突构建但活跃索引仍使用当前目录事实。
    @Test void sameVersionDifferentBuildingContentIsAbandonedWhileActiveGetsCurrentFacts()throws Exception{
        // 把商品目录事实组装为索引文档，并接入本场景可控的向量客户端。
        // 初始化指定代际的物理索引。
        // 构造指定版本和标题的合成商品目录快照。
        // 创建 ElasticsearchProductIndexStore，操作或观察真实测试物理索引。
        var contract=indexes.provisionVersion(2);var different=product(4,"Conflicting synthetic title");var doc=new ProductIndexAssembler(t->List.of(new EmbeddingVector(0,List.of(1.0,0.0)))).assemble(different.product().orElseThrow(),2);new ElasticsearchProductIndexStore(es).upsert(contract,doc);
        // 断言 商品标题 字段值等于 "Current catalog title"。
        // 将当前商品事实写入索引代际。
        // 断言 商品标题 字段值等于 "Conflicting synthetic title"。
        // 断言 calls.get()等于 1。
        // 断言 routes.resolve(indexes.configuredContract()).buildingJobId()为空。
        indexing.write(product(4,"Current catalog title"));assertThat(source(1).get("title")).isEqualTo("Current catalog title");assertThat(source(2).get("title")).isEqualTo("Conflicting synthetic title");assertThat(calls.get()).isEqualTo(1);assertThat(routes.resolve(indexes.configuredContract()).buildingJobId()).isNull();
    }
    // 让清除构建绑定的 SQL 失败，验证任务与路由行一起回滚并继续占用构建槽位。
    @Test void rejectedStateClearRollsBackBothRowsAndKeepsActiveSlot()throws Exception{
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        jdbc.execute("CREATE TRIGGER reject_route_clear BEFORE UPDATE ON ops_product_index_state FOR EACH ROW BEGIN IF NEW.namespace='"+namespace+"' AND NEW.building_job_id IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic route rejection'; END IF; END");
        // 验证该故障路径被拒绝，并抛出 RuntimeException。
        // 断言 商品索引重建任务的 status 查询值等于 "BUILDING"。
        // 断言 routes.resolve(indexes.configuredContract()).buildingJobId()等于 job。
        // 验证该故障路径被拒绝，并抛出 DataIntegrityViolationException。
        try{assertThatThrownBy(()->routes.abandonUnpublishedBuilding(indexes.configuredContract(),routes.resolve(indexes.configuredContract()))).isInstanceOf(RuntimeException.class);assertThat(jdbc.queryForObject("SELECT status FROM ops_product_index_rebuild WHERE id=?",String.class,job)).isEqualTo("BUILDING");assertThat(routes.resolve(indexes.configuredContract()).buildingJobId()).isEqualTo(job);assertThatThrownBy(()->insertJob(IdWorker.getId(),3,"PENDING")).isInstanceOf(DataIntegrityViolationException.class);}
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        finally{jdbc.execute("DROP TRIGGER reject_route_clear");}
        // 断言 routes.abandonUnpublishedBuilding(indexes.configuredContract(),routes.resolve(indexes.configur…为真。
        // 断言 routes.resolve(indexes.configuredContract()).buildingJobId()为空。
        assertThat(routes.abandonUnpublishedBuilding(indexes.configuredContract(),routes.resolve(indexes.configuredContract()))).isTrue();assertThat(routes.resolve(indexes.configuredContract()).buildingJobId()).isNull();
    }
    // 通过 Spring 代理添加生产事务拦截器，使直接构造的服务仍执行真实事务边界。
    // 参数 target：被附加事务边界的服务实例。
    // 创建服务代理工厂以安装生产事务拦截器。
    // 使用类代理以保留被测服务类型。
    // 创建读取事务注解的 Spring 拦截器。
    // 返回(T)proxy.getProxy()，供场景后续操作或断言复用。
    @SuppressWarnings("unchecked") static <T>T transactional(T target){var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);proxy.addAdvice(new TransactionInterceptor(manager,new AnnotationTransactionAttributeSource()));return (T)proxy.getProxy();}
}
