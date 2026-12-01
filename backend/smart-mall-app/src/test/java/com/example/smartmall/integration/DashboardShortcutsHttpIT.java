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
        "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=",
        "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试验证当前数据库角色的并集仅产生固定快捷入口，撤权后旧令牌及时失去入口。
class DashboardShortcutsHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticDashboard123!";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("dashboard_shortcuts_it").withUsername("test").withPassword("synthetic-test");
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
    // 验证当前数据库角色的并集仅产生固定快捷入口，撤权后旧令牌及时失去入口。
    void currentDatabaseRolesStableUnionAndRevocationDriveOnlyFixedShortcuts() throws Exception {
        // 保存测试参与者角色集合，供后续步骤读取、传递或核对本次业务结果。
        String[] roles={"PRODUCT_OPERATOR","CUSTOMER_SERVICE","FULFILLMENT_OPERATOR","PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PRODUCT_OPERATOR","PRODUCT_OPERATOR"};
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=8;n++) {
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic shortcut','ACTIVE')",935000+n,"dashboard_shortcuts_"+n,passwords.encode(PASSWORD));
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",935000+n,roles[n-1]);
        }
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        for(String role:List.of("CUSTOMER_SERVICE","FULFILLMENT_OPERATOR","PLATFORM_ADMIN"))jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 935006,id FROM sys_role WHERE role_code=?",role);
        // 通过真实登录取得指定参与者身份，后续持续复用该令牌检验授权变化。
        List<String> tokens=new ArrayList<>();for(int n=1;n<=7;n++)tokens.add(login(n));
        // 读取工作台快捷入口并核对当前身份可见的固定入口集合。
        shortcuts("anonymous-denied",null,"",401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        shortcuts("customer-denied",tokens.get(4),"",403);
        // 调用场景业务接口并保存结果供后续验证。
        assertCodes("product",tokens.get(0),"CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS","KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS");
        // 调用场景业务接口并保存结果供后续验证。
        assertCodes("support",tokens.get(1),"SUPPORT_CONVERSATIONS","FAQ_REVIEW");
        // 调用场景业务接口并保存结果供后续验证。
        assertCodes("fulfillment",tokens.get(2),"FULFILLMENT_QUEUE","INVENTORY_ADJUSTMENTS");
        // 调用场景业务接口并保存结果供后续验证。
        assertCodes("single-admin-does-not-borrow-other-work-roles",tokens.get(3),"PLATFORM_HEALTH","AUDIT_LOGS","RBAC_ASSIGNMENTS");
        // 调用场景业务接口并保存结果供后续验证。
        var combined=assertCodes("multi-role-unique-union",tokens.get(5),"CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS","KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS","SUPPORT_CONVERSATIONS","FAQ_REVIEW","FULFILLMENT_QUEUE","INVENTORY_ADJUSTMENTS","PLATFORM_HEALTH","AUDIT_LOGS","RBAC_ASSIGNMENTS");
        // 核对 JSON 中的业务明细 / route，确认实际业务数据符合本场景的期望值。
        Set<String> routes=new TreeSet<>();for(var item:data(combined).path("items"))routes.add(item.path("route").asText());assertThat(routes).hasSize(11);
        // 保存携带伪角色的身份，供后续步骤读取、传递或核对本次业务结果。
        String forged=issuer.issue(935005,"synthetic-shortcut-forged",List.of("PLATFORM_ADMIN","PRODUCT_OPERATOR")).value();
        // 读取工作台快捷入口并核对当前身份可见的固定入口集合。
        shortcuts("signed-high-role-claim-cannot-expand",forged,"",403);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        shortcuts("client-role-is-not-accepted",tokens.get(0),"&role=PLATFORM_ADMIN",400);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        shortcuts("client-user-scope-is-not-accepted",tokens.get(0),"&userId=935006",400);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        shortcuts("client-warehouse-scope-is-not-accepted",tokens.get(2),"&warehouseId=999",400);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        shortcuts("duplicate-view-is-not-accepted",tokens.get(0),"&view=shortcuts",400);
        // 调用场景业务接口并保存结果供后续验证。
        assertCodes("target-before-revocation",tokens.get(6),"CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS","KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS");
        // 调用场景业务接口并保存结果供后续验证。
        replaceRoles("revoke-via-real-role-api",tokens.get(3),List.of("CUSTOMER"));
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        shortcuts("same-jwt-after-revocation",tokens.get(6),"",403);
        // 恢复授权或依赖后重试，确认正常业务能力恢复。
        replaceRoles("restore-via-real-role-api",tokens.get(3),List.of("PRODUCT_OPERATOR"));
        // 调用场景业务接口并保存结果供后续验证。
        assertCodes("same-jwt-after-restoration",tokens.get(6),"CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS","KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS");
        // 保存未预热身份，供后续步骤读取、传递或核对本次业务结果。
        String cold=issuer.issue(935008,"synthetic-shortcut-cold",List.of("PLATFORM_ADMIN")).value();
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var one=pool.getConnection();var two=pool.getConnection()) {
            // 读取工作台快捷入口并核对当前身份可见的固定入口集合。
            shortcuts("cold-role-lookup-db-failure-is-503",cold,"",503);
        }
        // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
        assertCodes("authorization-db-recovered",cold,"CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS","KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS");
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard"))
                .header("Authorization","Bearer "+tokens.get(3)).GET().build();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var counts=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","default-count-view-still-selected","status",counts.statusCode()));
        // 断言 HTTP 200，确认成功返回业务结果。
        assertThat(counts.statusCode()).isEqualTo(200);assertThat(data(counts).has("metrics")).isTrue();assertThat(data(counts).has("items")).isFalse();
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var healthRequest=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=health"))
                .header("Authorization","Bearer "+tokens.get(3)).GET().build();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var health=http.send(healthRequest,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","health-view-still-selected","status",health.statusCode()));
        // 断言 HTTP 200，确认成功返回业务结果。
        assertThat(health.statusCode()).isEqualTo(200);assertThat(data(health).has("infrastructure")).isTrue();assertThat(data(health).has("items")).isFalse();
        // 断言数据库事实：统计聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-shortcuts-output","target/gates/dashboard-shortcuts.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"routes",routes,
                "facts",Map.of("catalogLinks",4,"supportLinks",2,"fulfillmentLinks",2,"platformLinks",3,"combinedUniqueLinks",11,"sameJwtRevocationAndRestore",true,"coldAuthFailureStatus",503,"chatMessageRows",0),
                "scope","Real login/HTTP/JWT/database work roles and per-link permissions; existing synthetic role replacement API and cache invalidation; static local navigation only",
                "limitations","No frontend navigation/UI integration or business task details; returning a route does not authorize destination actions or widen warehouse scope; no P1 handoff/quality/MCP execution acceptance"));
    }
    // 直接替换用户的数据库角色，验证同一 JWT 的工作台入口随当前角色变化。
    void replaceRoles(String name,String token,List<String> roles)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/users/935007/roles"))
                .header("Authorization","Bearer "+token).header("Content-Type","application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("roleCodes",roles)))).build();
        // 断言 HTTP 200，确认成功返回业务结果。
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(200);
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_shortcuts_"+n,"password",PASSWORD)))).build();
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));
        // 断言 HTTP 200，确认成功返回业务结果。
        assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 核对Codes，把接口表现与数据库或事件流中的实际事实相互验证。
    HttpResponse<String> assertCodes(String name,String token,String... codes)throws Exception {
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        var response=shortcuts(name,token,"",200);var values=new ArrayList<String>();for(var item:data(response).path("items"))values.add(item.path("code").asText());
        // 核对values的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(values).as(name).containsExactly(codes);return response;
    }
    // 读取工作台快捷入口并核对当前身份可见的固定入口集合。
    HttpResponse<String> shortcuts(String name,String token,String query,int status)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=shortcuts"+query)).timeout(Duration.ofSeconds(10));
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if(token!=null)request.header("Authorization","Bearer "+token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if(status==200) {
            // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
            assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
            // 核对 JSON 中的业务明细 / route，确认实际业务数据符合本场景的期望值。
            for(var item:data(response).path("items"))assertThat(item.path("route").asText()).startsWith("/").doesNotContain("//","?",":");
        }
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain("jdbc:","synthetic-test","warehouseId","userId","permissions","/cs/takeover","/cs/quality","/governance/mcp");return response;
    }
}
