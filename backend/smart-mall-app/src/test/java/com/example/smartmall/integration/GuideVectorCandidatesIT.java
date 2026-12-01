package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 核对真实 ES 文档、别名及索引结果。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 GuideCandidateService，从应用服务边界验证实际业务流程。
import com.example.smartmall.search.application.GuideCandidateService;
// 引入搜索索引的领域或应用类型，供本集成场景使用。
import com.example.smartmall.search.domain.*;
// 引入搜索索引的领域或应用类型，供本集成场景使用。
import com.example.smartmall.search.infrastructure.*;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 启动本地合成服务商，控制 HTTP 响应和故障时机。
import com.sun.net.httpserver.HttpServer;
// 精确表达金额、预算或数值偏好，避免浮点误差。
import java.math.BigDecimal;
// 引入 InetSocketAddress，为本场景提供所需的运行或测试能力。
import java.net.InetSocketAddress;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 使用时间类型表达 UTC 时间、超时、TTL 与租约期限。
import java.time.*;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 跨线程统计模型调用、预算或故障发生次数。
import java.util.concurrent.atomic.AtomicInteger;
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 把动态容器地址注册为 Spring 属性。
import org.springframework.test.context.DynamicPropertyRegistry;
// 标记动态属性注册入口。
import org.springframework.test.context.DynamicPropertySource;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 提供隔离的真实 MySQL 数据库。
import org.testcontainers.containers.MySQLContainer;
// 等待容器提供可用接口后再启动测试。
import org.testcontainers.containers.wait.strategy.Wait;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Application integration only: production Embedding HTTP/ES/JDBC; no guide HTTP/controller claim. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=guide-candidates-it",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.max-retries=0",
        "smart-mall.embedding.request-timeout=1s","spring.elasticsearch.socket-timeout=5s",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证向量商品候选必须由同一个 SKU 满足硬条件，并经当前商品目录复核。
class GuideVectorCandidatesIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    static final AtomicInteger CALLS=new AtomicInteger(),MODE=new AtomicInteger();
    // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
    static final ExecutorService THREADS=Executors.newCachedThreadPool();
    // 定义模拟模型 HTTP 服务场景常量，为后续业务输入与断言提供稳定基准。
    static final HttpServer MODEL=model();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("guide_candidates_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 启动隔离的搜索服务容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false")
            .withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 连接本场景 ES 容器。
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        // 将数据源指向当前 MySQL 容器。
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 service 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired GuideCandidateService service;
    // 注入 indexes 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ProductSearchIndexProvisioner indexes;
    // 注入 es 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ElasticsearchClient es;
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> checks=new ArrayList<>();
    // 停止本地模拟模型服务并关闭它的线程池。
    @AfterAll static void closeModel(){MODEL.stop(0);THREADS.shutdownNow();}

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(120)
    // 验证向量商品候选必须由同一个 SKU 满足硬条件，并经当前商品目录复核。
    void vectorHardFiltersRequireOneMatchingSkuAndCurrentCatalogRevalidation() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();var contract=indexes.provision();var writer=new ElasticsearchProductIndexStore(es);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=10;n<=21;n++) writer.upsert(contract,document(n));
        // 断言操作以依赖不可用错误拒绝，确认无法可靠读取依赖时不会放行。
        unavailable("unpublished-alias");
        // Explicit deployment step for a complete synthetic fixture snapshot, never performed by guide reads.
        // 为测试搜索索引设置读取别名，使真实检索查询当前准备的文档。
        indexes.switchReadAlias(null);
        // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
        expect("same-sku-price-spec-and-current-catalog",2,true);
        // 保存调用结果，供后续步骤读取、传递或核对本次业务结果。
        var result=service.find(criteria("black"));
        // 核对调用结果的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(result.candidates()).extracting(c->c.product().id()).containsExactlyInAnyOrder("926010","926021");
        // 核对调用结果的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(result.candidates()).allSatisfy(c->{assertThat(c.matchingPrice()).isEqualByComparingTo("100");
            // 核对c与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(c.product().defaultSkuId()).isEqualTo(Long.toString(Long.parseLong(c.product().id())*10+2));});
        // 核对调用结果与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(result.windowFull()).isFalse();assertThat(result.outcome()).isEqualTo("CANDIDATES");
        // 断言empty为零，确认失败或拒绝路径没有额外副作用。
        var empty=service.find(criteria("green"));assertThat(empty.candidateCount()).isZero();
        // 核对empty与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(empty.outcome()).isEqualTo("NO_CANDIDATES_IN_WINDOW");checks.add(Map.of("case","hard-filter-no-matching-sku","count",0));
        // 直接改变商品的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_product SET status='OFF_SALE',version=version+1 WHERE id=926010");
        // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
        expect("off-sale-before-index-update",1,true);
        // 直接改变商品的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_product SET brand_id=926004 WHERE id=926021");
        // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
        expect("excluded-brand-before-index-update",0,true);
        // 直接改变商品的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_product SET status='ON_SALE' WHERE id=926010");
        // 直接改变商品的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_product SET brand_id=926003 WHERE id=926021");
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        MODE.set(1);try{unavailable("embedding-http-503");}finally{MODE.set(0);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        MODE.set(2);try{unavailable("embedding-dimension-mismatch");}finally{MODE.set(0);}
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(ES.getContainerId()).exec();
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        try{unavailable("es-paused-no-sql-search-fallback");}finally{docker.unpauseContainerCmd(ES.getContainerId()).exec();}
        // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
        expect("dependencies-recovered",2,true);
        // 断言数据库事实：统计商品的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_product WHERE id BETWEEN 926010 AND 926021",Integer.class)).isEqualTo(12);
        // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
        Path output=Path.of(System.getProperty("smartmall.gate.guide-output","target/gates/guide-candidates.json"));
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),
                "scope","Production guide application service, real local synthetic Embedding HTTP, ES/IK published alias and MySQL current-catalog validation",
                "limitations","No guide HTTP, extraction, Redis state, multi-turn, RAG reasons, formal provider/index or UI acceptance",
                "checks",checks,"embeddingHttpCalls",CALLS.get(),"syntheticProducts",12,"finalCandidates",2,
                "candidateCountSemantics","Revalidated bounded kNN top-100 window, never a whole-catalog total"));
    }
    // 构造本场景商品筛选条件，供向量候选的硬过滤与目录复核。
    GuideCandidateCriteria criteria(String color){return new GuideCandidateCriteria("headphones","926001",new BigDecimal("80"),new BigDecimal("120"),"commute",Map.of("color",color),List.of("Excluded"),true);}
    // 执行恢复或检索动作并核对预期错误或候选结果，检查当前业务前提。
    void expect(String name,int count,boolean stale){var result=service.find(criteria("black"));assertThat(result.candidateCount()).as(name).isEqualTo(count);assertThat(result.indexStale()).as(name).isEqualTo(stale);checks.add(Map.of("case",name,"count",count,"indexStale",stale));}
    // 断言操作以依赖不可用错误拒绝，确认无法可靠读取依赖时不会放行。
    void unavailable(String name){assertThatThrownBy(()->service.find(criteria("black"))).as(name).isInstanceOf(ProductSearchUnavailableException.class).hasMessage("Product search is temporarily unavailable.");checks.add(Map.of("case",name,"result","DEPENDENCY_UNAVAILABLE"));}
    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    void fixtures(){
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (926000,'guide_synthetic','unused','Synthetic','ACTIVE')");
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (926001,'GUIDE-C','Synthetic'),(926002,'GUIDE-OTHER','Synthetic other')");
        // 插入品牌夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (926003,'GUIDE-ALLOW','Allowed'),(926004,'GUIDE-EXCLUDE','Excluded')");
        // 插入仓库夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (926005,'GUIDE-W','Synthetic','ENABLED'),(926006,'GUIDE-OFF','Synthetic disabled','DISABLED')");
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=10;n<=21;n++){
            // 保存当前业务标识，供后续步骤读取、传递或核对本次业务结果。
            long id=926000+n;
            // 插入商品夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO mall_product(id,product_no,category_id,brand_id,title,status,created_by,updated_by,deleted_at) VALUES (?,?,?,?,?,?,926000,926000,?)",id,"GUIDE-P-"+n,n==13?926002:926001,n==12||n==17?926004:926003,"Synthetic headphones",n==14?"DRAFT":"ON_SALE",n==20?java.sql.Timestamp.valueOf("2026-01-01 00:00:00"):null);
            // 插入指定价格和属性的 SKU 夹具，覆盖同 SKU 约束与商品状态组合。
            sku(id,1,n==10||n==21?50:100,"white",false);
            // 插入指定价格和属性的 SKU 夹具，覆盖同 SKU 约束与商品状态组合。
            sku(id,2,n==11||n==15?150:100,n==16?"white":"black",n==19);
            // 保存仓库，供后续步骤读取、传递或核对本次业务结果。
            long warehouse=n==18?926006:926005;
            // 插入仓库库存夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO mall_inventory(id,warehouse_id,sku_id,on_hand_qty,reserved_qty) VALUES (?,?,?,?,0)",id*10+3,warehouse,id*10+2,5);
        }
    }
    // 插入指定价格和属性的 SKU 夹具，覆盖同 SKU 约束与商品状态组合。
    void sku(long product,int suffix,int price,String color,boolean disabled){
        // 插入SKU夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (?,?,?,JSON_OBJECT('color',?),UNHEX(SHA2(?,256)),?,?)",product*10+suffix,product,"GUIDE-S-"+product+"-"+suffix,color,"spec-"+suffix,price,disabled?"DISABLED":"ENABLED");
    }
    // 构造合成检索文档，明确商品、SKU、向量与过滤属性的对应关系。
    ProductIndexDocument document(int n){
        // 创建当前业务标识，保存本步骤需要的状态或隔离测试对象。
        String id=""+(926000+n);BigDecimal first=new BigDecimal(n==10||n==21?"50":"100"),second=new BigDecimal(n==11?"150":"100");
        // 返回本场景构造的不可变输入或夹具，绑定当前用户、状态与依赖。
        return new ProductIndexDocument(id,"GUIDE-P-"+n,"Synthetic headphones","",List.of(),"Synthetic",n==12?"926004":"926003",n==12?"Excluded":"Allowed",n==13?"926002":"926001",List.of(n==13?"926002":"926001"),List.of(),
                List.of(new ProductIndexDocument.SkuSummary(""+((926000+n)*10+1),"first",first,Map.of("color","white")),new ProductIndexDocument.SkuSummary(""+((926000+n)*10+2),"second",second,Map.of("color","black"))),first.min(second),first.max(second),true,"ON_SALE",0,LocalDateTime.of(2026,10,24,0,0),List.of(1.0,n/100.0));
    }
    // 启动本地模拟模型 HTTP 路由，返回合成向量或 SSE，并记录实际请求。
    static HttpServer model(){try{
        // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        server.createContext("/v1/embeddings",exchange->{try(exchange){exchange.getRequestBody().readAllBytes();CALLS.incrementAndGet();
            // 调用场景业务接口并保存结果供后续验证。
            byte[] body=JSON.writeValueAsBytes(MODE.get()==1?Map.of("error",Map.of("message","synthetic unavailable")):Map.of("data",List.of(Map.of("index",0,"embedding",MODE.get()==2?List.of(1.0,0.0,0.0):List.of(1.0,0.0)))));
            // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
            exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(MODE.get()==1?503:200,body.length);exchange.getResponseBody().write(body);}});
        // 启动本地模拟服务，真实客户端随后通过回环 HTTP 访问它。
        server.setExecutor(THREADS);server.start();return server;
    // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
    }catch(Exception e){throw new ExceptionInInitializerError(e);}}
}
