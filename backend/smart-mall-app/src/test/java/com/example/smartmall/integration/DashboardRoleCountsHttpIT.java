package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AccessTokenIssuer 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HikariDataSource，为本场景提供所需的运行或测试能力。
import com.zaxxer.hikari.HikariDataSource;
// 构造指向随机端口的本地 HTTP 地址。
import java.net.URI;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 记录 UTC 时间点和校验报告生成时间。
import java.time.Instant;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 获取测试应用随机分配的 HTTP 端口。
import org.springframework.boot.test.web.server.LocalServerPort;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 为合成用户生成与真实认证兼容的密码摘要。
import org.springframework.security.crypto.password.PasswordEncoder;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 把动态容器地址注册为 Spring 属性。
import org.springframework.test.context.DynamicPropertyRegistry;
// 标记动态属性注册入口。
import org.springframework.test.context.DynamicPropertySource;
// 使用测试容器启动真实数据库、Redis、搜索或对象存储依赖。
import org.testcontainers.containers.*;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试验证角色只看到各自工作台计数，撤销仓库分配后同一令牌立即受限。
class DashboardRoleCountsHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticDashboard123!";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("dashboard_counts_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        // 绑定合成容器数据库账号；绑定 Redis 的实际主机与映射端口。
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 passwords 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder passwords;
    // 注入 pool 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired HikariDataSource pool;
    // 注入 issuer 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired AccessTokenIssuer issuer;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> observations=new ArrayList<>();

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(90)
    // 验证角色只看到各自工作台计数，撤销仓库分配后同一令牌立即受限。
    void realDatabaseRolesOnlySeeTheirCountsAndWarehouseRevocationAppliesToSameToken() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();
        // 通过真实登录取得指定参与者身份，后续持续复用该令牌检验授权变化。
        List<String> tokens=new ArrayList<>();for(int i=1;i<=8;i++)tokens.add(login(i));
        // 调用工作台入口并核对不同角色的计数或范围过滤。
        dashboard("anonymous-denied",null,401,"");
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        dashboard("customer-denied",tokens.get(5),403,"");
        // 调用场景业务接口并保存结果供后续验证。
        assertCounts("support",tokens.get(0),Map.of("SUPPORT_ACTIVE",2L));
        // 调用场景业务接口并保存结果供后续验证。
        var product=assertCounts("product",tokens.get(1),Map.of("CATALOG_REVIEW",1L,"PRODUCT_INDEX_FAILURES",2L,"KNOWLEDGE_INDEX_FAILURES",1L));
        // 核对商品的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(product.body()).doesNotContain("synthetic-private","password","orderId","warehouseId","guest_key");
        // 调用场景业务接口并保存结果供后续验证。
        assertCounts("warehouse-a",tokens.get(2),Map.of("FULFILLMENT_WAITING",1L));
        // 调用场景业务接口并保存结果供后续验证。
        assertCounts("warehouse-b",tokens.get(3),Map.of("FULFILLMENT_WAITING",2L));
        // 调用场景业务接口并保存结果供后续验证。
        assertCounts("platform",tokens.get(4),Map.of("PLATFORM_ALERTS",2L));
        // 调用场景业务接口并保存结果供后续验证。
        assertCounts("no-warehouse-grant",tokens.get(6),Map.of("FULFILLMENT_WAITING",0L));
        // 调用场景业务接口并保存结果供后续验证。
        assertCounts("explicit-admin-fulfillment",tokens.get(7),Map.of("FULFILLMENT_WAITING",3L,"PLATFORM_ALERTS",2L));
        // 保存携带伪角色的身份，供后续步骤读取、传递或核对本次业务结果。
        String forged=issuer.issue(925003,"synthetic-dashboard",List.of("PLATFORM_ADMIN")).value();
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertCounts("signed-token-admin-claim-cannot-widen-warehouse",forged,Map.of("FULFILLMENT_WAITING",1L));
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        dashboard("client-scope-rejected",tokens.get(2),400,"?role=PLATFORM_ADMIN&warehouseId=925102");
        // 直接改变sys_user_warehouse的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_user_warehouse SET warehouse_id=925102 WHERE user_id=925003 AND warehouse_id=925101");
        // 调用场景业务接口并保存结果供后续验证。
        assertCounts("same-jwt-current-warehouse-grant",tokens.get(2),Map.of("FULFILLMENT_WAITING",2L));
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var a=pool.getConnection();var b=pool.getConnection()) {
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 200（成功返回业务结果）。
            var unavailable=dashboard("business-database-unavailable",tokens.get(1),200,"");
            // 核对 JSON 中的degraded，确认实际业务数据符合本场景的期望值。
            assertThat(data(unavailable).path("degraded").asBoolean()).isTrue();
            // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
            for(var metric:data(unavailable).path("metrics")) {
                // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
                assertThat(metric.path("status").asText()).isEqualTo("UNAVAILABLE");
                // 核对metric的数量、字段或状态约束，验证当前场景的业务结果。
                assertThat(metric.has("count")).isFalse();
                // 核对 JSON 中的错误编码，确认实际业务数据符合本场景的期望值。
                assertThat(metric.path("errorCode").asText()).isEqualTo("ERR-009");
            }
            // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
            assertThat(unavailable.body()).doesNotContain("jdbc:","synthetic-test","Hikari");
        }
        // 调用场景业务接口并保存结果供后续验证。
        assertCounts("database-recovered",tokens.get(1),Map.of("CATALOG_REVIEW",1L,"PRODUCT_INDEX_FAILURES",2L,"KNOWLEDGE_INDEX_FAILURES",1L));
        // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-output","target/gates/dashboard-counts-http.json"));
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),
                "scope","Real login/HTTP/JWT/database RBAC/MySQL/Redis, synthetic role and business fixtures, signed inflated role claim checked against database roles",
                "limitations","Count projection only; no UI/live health probes, workflow creation or production capacity acceptance",
                "requests",observations,"facts",Map.of("warehouseA",1,"warehouseB",2,"globalWarehouseGroups",3,"catalogReview",1,"productFailures",2,"knowledgeFailures",1,"supportActive",2,"openOrAcknowledgedAlerts",2)));
    }

    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    void fixtures() {
        // 保存测试参与者角色集合，供后续步骤读取、传递或核对本次业务结果。
        String[] roles={"CUSTOMER_SERVICE","PRODUCT_OPERATOR","FULFILLMENT_OPERATOR","FULFILLMENT_OPERATOR","PLATFORM_ADMIN","CUSTOMER","FULFILLMENT_OPERATOR","PLATFORM_ADMIN"};
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int i=1;i<=8;i++) {
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic dashboard','ACTIVE')",925000+i,"dashboard_"+i,passwords.encode(PASSWORD));
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",925000+i,roles[i-1]);
        }
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 925008,id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR'");
        // 插入仓库夹具，建立本场景需要的关联关系和初始状态。
        for(long id=925101;id<=925103;id++)jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (?,?, 'Synthetic warehouse',?)",id,"DASH-W-"+id,id==925103?"DISABLED":"ENABLED");
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id) VALUES (925003,925101),(925004,925102)");
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (925201,'DASH-C','Synthetic')");
        // 插入商品夹具，建立本场景需要的关联关系和初始状态。
        for(long id=925202;id<=925204;id++)jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,deleted_at,created_by,updated_by) VALUES (?,?,925201,'synthetic-private-product',?,?,925002,925002)",
                id,"DASH-P-"+id,id==925204?"DRAFT":"PENDING_REVIEW",id==925203?java.sql.Timestamp.valueOf("2026-10-20 00:00:00"):null);
        // 插入SKU夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (925205,925202,'DASH-S',JSON_OBJECT(),UNHEX(SHA2('synthetic',256)),10,'ENABLED')");
        // 插入知识源夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,status,created_by) VALUES (925301,'DASH-K','MANUAL','synthetic-private-source','ENABLED',925002)");
        // 插入知识版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status) VALUES (925302,925301,1,'synthetic',UNHEX(SHA2('synthetic',256)),'UPLOADED')");
        // 保存索引任务标识Types，供后续步骤读取、传递或核对本次业务结果。
        String[] jobTypes={"PRODUCT_UPSERT","PRODUCT_DELETE","KNOWLEDGE_INDEX","KNOWLEDGE_INDEX"};
        // 插入索引任务夹具，建立本场景需要的关联关系和初始状态。
        for(int i=0;i<4;i++)jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,product_id,knowledge_version_id,status) VALUES (?,?,UNHEX(SHA2(?,256)),?,?,?,?)",
                925310+i,"DASH-J-"+i,"dash-job-"+i,jobTypes[i],i<2?925202L:null,i>=2?925302L:null,i==3?"RETRY_WAIT":"FAILED");
        // 插入聊天会话夹具，建立本场景需要的关联关系和初始状态。
        for(long id=925401;id<=925404;id++)jdbc.update("INSERT INTO ai_chat_session(id,session_no,user_id,title,status,expires_at) VALUES (?,?,925006,'synthetic-private-session',?,?)",
                id,String.format(Locale.ROOT,"%026d",id),id==925403?"CLOSED":"ACTIVE",id==925404?java.sql.Timestamp.valueOf("2026-01-01 00:00:00"):null);
        // 插入ops_alert_event夹具，建立本场景需要的关联关系和初始状态。
        for(int i=0;i<3;i++)jdbc.update("INSERT INTO ops_alert_event(id,alert_code,component,status,summary) VALUES (?,?,'MYSQL',?,'synthetic-private-summary')",925501+i,"DASH-ALERT-"+i,List.of("OPEN","ACKNOWLEDGED","CLOSED").get(i));
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int i=0;i<4;i++) {
            // 保存订单，供后续步骤读取、传递或核对本次业务结果。
            long order=925601+i,warehouse=i==0?925101:i<3?925102:925103;
            // 插入订单夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO mall_order(id,order_no,user_id,status,idempotency_key,request_hash,preview_token_hash,paid_at) VALUES (?,?,925006,'PAID',?,UNHEX(SHA2('synthetic',256)),UNHEX(SHA2('preview',256)),UTC_TIMESTAMP(3))",order,"DASH-O-"+i,"dash-order-"+i);
            // 插入mall_order_address夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO mall_order_address(id,order_id,receiver_cipher,phone_cipher,phone_hash,province_code,city_code,district_code,detail_cipher,snapshot_hash) VALUES (?,?,UNHEX('01'),UNHEX('01'),UNHEX(SHA2('synthetic',256)),'x','x','x',UNHEX('01'),UNHEX(SHA2('synthetic',256)))",925611+i,order);
            // 插入库存流水夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO mall_inventory_log(id,warehouse_id,sku_id,order_id,biz_type,idempotency_key,delta_reserved,before_on_hand,after_on_hand,before_reserved,after_reserved,reason,trace_id) VALUES (?,?,925205,?,'RESERVE',?,1,5,5,0,1,'synthetic',?)",925621+i,warehouse,order,"dash-reserve-"+i,"0".repeat(26));
        }
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_"+n,"password",PASSWORD)))).build();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(req,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login","status",response.statusCode()));
        // 断言 HTTP 200，确认成功返回业务结果。
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    // 核对计数，把接口表现与数据库或事件流中的实际事实相互验证。
    HttpResponse<String> assertCounts(String name,String token,Map<String,Long> expected)throws Exception {
        // 核对 JSON 中的degraded，确认实际业务数据符合本场景的期望值。
        var response=dashboard(name,token,200,"");assertThat(data(response).path("degraded").asBoolean()).isFalse();
        // 核对计数与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(counts(response)).isEqualTo(expected);return response;
    }
    // 调用工作台计数接口并核对目标指标，确认动作后统计与真实业务状态一致。
    Map<String,Long> counts(HttpResponse<String> response)throws Exception {
        // 创建调用结果，保存本步骤需要的状态或隔离测试对象。
        Map<String,Long> result=new TreeMap<>();
        // 核对 JSON 中的状态 / 编码 / 记录数量，确认实际业务数据符合本场景的期望值。
        for(var item:data(response).path("metrics")){assertThat(item.path("status").asText()).isEqualTo("AVAILABLE");result.put(item.path("code").asText(),item.path("count").asLong());}
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return result;
    }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 调用工作台入口并核对不同角色的计数或范围过滤。
    HttpResponse<String> dashboard(String name,String token,int status,String query)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard"+query)).timeout(Duration.ofSeconds(10));
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if(token!=null)req.header("Authorization","Bearer "+token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(req.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(response.statusCode()).as(name).isEqualTo(status);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return response;
    }
}
