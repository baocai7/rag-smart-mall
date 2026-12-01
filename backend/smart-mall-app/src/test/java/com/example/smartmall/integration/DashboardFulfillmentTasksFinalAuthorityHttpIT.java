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
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试验证履约工作台按当前仓库分配展示，组合角色仍按明确授权范围处理。
class DashboardFulfillmentTasksFinalAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticDashboardFulfillFence123!";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withDatabaseName("dashboard_fulfillment_tasks_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name -> false).withExposedPorts(6379);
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
    // 注入 countProjection 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.admin.domain.DashboardRepository countProjection;
    // 注入 taskProjection 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.admin.domain.DashboardTaskRepository taskProjection;
    // 注入 issuer 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired AccessTokenIssuer issuer;
    // 注入 rbac 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.auth.application.RbacService rbac;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> observations=new ArrayList<>();

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(120)
    // 验证履约工作台按当前仓库分配展示，组合角色仍按明确授权范围处理。
    void fulfillmentGroupsFollowCurrentWarehouseAssignmentsAndExplicitCombinedRole() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();List<String> tokens=new ArrayList<>();for(int n=1;n<=10;n++)tokens.add(login(n));String a=tokens.getFirst(),b=tokens.get(1),admin=tokens.get(5),moving=tokens.get(6);
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("anonymous-denied",null,"metric=FULFILLMENT_WAITING",401);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        for(int n:List.of(2,3,4,9))tasks("other-work-role-denied-"+n,tokens.get(n),"metric=FULFILLMENT_WAITING",403);
        // 保存携带伪角色的身份顾客，供后续步骤读取、传递或核对本次业务结果。
        String forgedCustomer=issuer.issue(939005,"synthetic-fulfill-forged",List.of("PLATFORM_ADMIN","FULFILLMENT_OPERATOR")).value();
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("customer-high-role-claim-denied",forgedCustomer,"metric=FULFILLMENT_WAITING",403);
        // 保存携带伪角色的身份Worker，供后续步骤读取、传递或核对本次业务结果。
        String forgedWorker=issuer.issue(939001,"synthetic-fulfill-forged-admin",List.of("PLATFORM_ADMIN","FULFILLMENT_OPERATOR")).value();
        // 核对业务标识集合的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        var forged=data(tasks("worker-high-admin-claim-stays-in-current-warehouse",forgedWorker,"metric=FULFILLMENT_WAITING",200));assertThat(ids(forged)).containsExactly("939401:939101","939402:939101");
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        var first=data(tasks("warehouse-a-oldest-first",a,"metric=FULFILLMENT_WAITING&size=1",200));assertThat(first.path("total").asLong()).isEqualTo(2);assertThat(ids(first)).containsExactly("939401:939101");
        // 调用场景业务接口并保存结果供后续验证。
        var item=first.path("items").get(0);Set<String> fields=new HashSet<>();item.fieldNames().forEachRemaining(fields::add);
        // 核对字段的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(fields).containsExactlyInAnyOrder("id","resourceId","taskType","status","updatedAt","route","warehouseId");
        // 核对 JSON 中的resource标识 / 仓库标识 / route，确认实际业务数据符合本场景的期望值。
        assertThat(item.path("resourceId").asText()).isEqualTo("939401");assertThat(item.path("warehouseId").asText()).isEqualTo("939101");assertThat(item.path("route").asText()).isEqualTo("/fulfillment/queue");
        // 核对 JSON 中的taskType / updatedAt，确认实际业务数据符合本场景的期望值。
        assertThat(item.path("taskType").asText()).isEqualTo("FULFILLMENT_GROUP");assertThat(item.path("updatedAt").asText()).startsWith("2026-10-24T00:00:00.123");
        // 核对 JSON 中的业务明细 / 状态，确认实际业务数据符合本场景的期望值。
        var second=data(tasks("warehouse-a-page-two",a,"metric=FULFILLMENT_WAITING&page=2&size=1",200));assertThat(ids(second)).containsExactly("939402:939101");assertThat(second.path("items").get(0).path("status").asText()).isEqualTo("PICKING");
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        var beyond=data(tasks("warehouse-a-beyond-last-page",a,"metric=FULFILLMENT_WAITING&page=3&size=1",200));assertThat(beyond.path("total").asLong()).isEqualTo(2);assertThat(ids(beyond)).isEmpty();
        // 核对业务标识集合的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        var other=data(tasks("warehouse-b-does-not-see-a",b,"metric=FULFILLMENT_WAITING",200));assertThat(ids(other)).containsExactly("939401:939102","939403:939102");
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        var global=data(tasks("explicit-admin-fulfillment-global-groups",admin,"metric=FULFILLMENT_WAITING",200));assertThat(global.path("total").asLong()).isEqualTo(4);assertThat(ids(global)).containsExactly("939401:939101","939401:939102","939402:939101","939403:939102");
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        var noWarehouse=data(tasks("worker-with-no-current-warehouse",tokens.get(8),"metric=FULFILLMENT_WAITING",200));assertThat(noWarehouse.path("total").asLong()).isZero();assertThat(ids(noWarehouse)).isEmpty();
        // 核对记录数量View的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(countView(a)).containsEntry("FULFILLMENT_WAITING",2L);assertThat(countView(b)).containsEntry("FULFILLMENT_WAITING",2L);assertThat(countView(admin)).containsEntry("FULFILLMENT_WAITING",4L);
        // 核对Warm管理员ScopeChanges的实际结果，确认本步骤遵守权限、状态和数据范围约束。
        verifyWarmAdminScopeChanges(admin);
        // 逐个准备参与者或角色关联，覆盖不同授权范围。
        for(String invalid:List.of("metric=FULFILLMENT_WAITING&page=0","metric=FULFILLMENT_WAITING&page=201","metric=FULFILLMENT_WAITING&size=51","metric=FULFILLMENT_WAITING&page=01","metric=FULFILLMENT_WAITING&status=PAID","metric=FULFILLMENT_WAITING&warehouseId=939102","metric=FULFILLMENT_WAITING&userId=939006","metric=FULFILLMENT_WAITING&role=PLATFORM_ADMIN","metric=FULFILLMENT_WAITING&allWarehouses=true","metric=FULFILLMENT_WAITING&metric=CATALOG_REVIEW","metric=FULFILLMENT_WAITING&view=tasks"))tasks("strict-query-"+observations.size(),a,invalid,400);
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        var max=data(tasks("maximum-bounded-page",a,"metric=FULFILLMENT_WAITING&page=200&size=50",200));assertThat(max.path("total").asLong()).isEqualTo(2);assertThat(ids(max)).isEmpty();
        // 核对业务标识集合的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(ids(data(tasks("moving-worker-before-assignment-change",moving,"metric=FULFILLMENT_WAITING",200)))).containsExactly("939401:939101","939402:939101");
        // 直接改变sys_user_warehouse的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_user_warehouse SET warehouse_id=939102 WHERE user_id=939007 AND warehouse_id=939101");
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 核对业务标识集合的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
            assertThat(ids(data(tasks("same-jwt-new-warehouse-without-cache-invalidation",moving,"metric=FULFILLMENT_WAITING",200)))).containsExactly("939401:939102","939403:939102");
            // 核对记录数量View的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(countView(moving)).containsEntry("FULFILLMENT_WAITING",2L);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {jdbc.update("UPDATE sys_user_warehouse SET warehouse_id=939101 WHERE user_id=939007 AND warehouse_id=939102");}
        // 核对业务标识集合的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(ids(data(tasks("same-jwt-assignment-restored",moving,"metric=FULFILLMENT_WAITING",200)))).containsExactly("939401:939101","939402:939101");
        // 断言数据库事实：撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 939007)).isEqualTo(1);rbac.invalidate(939007);
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        try {tasks("same-jwt-actor-role-revoked",moving,"metric=FULFILLMENT_WAITING",403);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR'", 939007);rbac.invalidate(939007);}
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("same-jwt-actor-role-restored",moving,"metric=FULFILLMENT_WAITING",200);
        // 断言数据库事实：统计发货单的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_shipment",Integer.class)).isEqualTo(1);
        // 插入发货单夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_shipment(id,shipment_no,order_id,warehouse_id,status) VALUES (939802,'SYNTHETIC-CLAIM-A',939401,939101,'CREATED')");
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        var after=data(tasks("claimed-fixture-disappears-only-from-a-group",a,"metric=FULFILLMENT_WAITING",200));assertThat(after.path("total").asLong()).isEqualTo(1);assertThat(ids(after)).containsExactly("939402:939101");
        // 核对记录数量View的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(countView(a)).containsEntry("FULFILLMENT_WAITING",1L);assertThat(countView(admin)).containsEntry("FULFILLMENT_WAITING",3L);
        // 核对业务标识集合的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(ids(data(tasks("b-group-of-same-order-remains",b,"metric=FULFILLMENT_WAITING",200)))).containsExactly("939401:939102","939403:939102");
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var one=pool.getConnection();var two=pool.getConnection()) {tasks("warm-authorization-query-db-failure",a,"metric=FULFILLMENT_WAITING",503);}
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("query-db-recovery",a,"metric=FULFILLMENT_WAITING",200);
        // 保存未预热身份，供后续步骤读取、传递或核对本次业务结果。
        String cold=issuer.issue(939008,"synthetic-fulfill-cold",List.of("PLATFORM_ADMIN")).value();
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var one=pool.getConnection();var two=pool.getConnection()) {tasks("cold-authorization-db-failure",cold,"metric=FULFILLMENT_WAITING",503);}
        // 通过封装的业务入口执行当前场景，核对身份、版本或输入变化对应的响应。
        tasks("cold-authorization-db-recovery",cold,"metric=FULFILLMENT_WAITING",200);
        // 断言数据库事实：统计聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of(System.getProperty("smartmall.gate.dashboard-fulfillment-tasks-actor-final-authority-output","target/gates/dashboard-fulfillment-tasks-actor-final-authority.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,
                "facts",Map.of("initialWarehouseA",2,"initialWarehouseB",2,"initialCombinedAdmin",4,"afterClaimA",1,"afterClaimCombinedAdmin",3,"sameJwtAssignmentWithoutInvalidation",true,"splitOrderGroupIdsUnique",true,"privateFieldsNotSelected",true,"excludedFixtures",List.of("disabled warehouse","existing shipment","missing address snapshot","zero reserved sum","cancelled","unpaid","missing paid_at"),"dbFailureStatus",503),
                "scope","Real local HTTP/login/JWT/RBAC, actual MySQL warehouse scope/count/page and Redis; isolated synthetic permission, assignment and shipment fixtures",
                "limitations","Preserved compatibility dependency baseline; fixtures are not actual warehouse-management or shipment-claim API acceptance. No current-root build, shipping action, PII decryption, UI or system gate acceptance"));
    }
    // 验证Warm管理员ScopeChanges，覆盖当前业务条件及拒绝路径的断言。
    void verifyWarmAdminScopeChanges(String token) throws Exception {
        // 核对当前权限读取器的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(rbac.findActiveAuthorization(939006).orElseThrow().roles()).contains("PLATFORM_ADMIN");
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id) VALUES (939006,939101)");
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 创建范围过滤后的结果查询，保存本步骤需要的状态或隔离测试对象。
            var scopedQuery=new com.example.smartmall.admin.domain.DashboardTaskQuery(
                    com.example.smartmall.admin.domain.DashboardMetric.FULFILLMENT_WAITING,1,10);
            // 核对任务统计投影与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(taskProjection.findFulfillmentPage(scopedQuery,939006,false).total()).isEqualTo(2);
            // 核对记录数量Projection的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(countProjection.counts(Set.of(com.example.smartmall.admin.domain.DashboardMetric.FULFILLMENT_WAITING),939006,false))
                    .containsEntry(com.example.smartmall.admin.domain.DashboardMetric.FULFILLMENT_WAITING,2L);
            // 撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
            jdbc.update("DELETE FROM sys_user_role WHERE user_id=939006 AND role_id=(SELECT id FROM sys_role WHERE role_code='PLATFORM_ADMIN')");
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
                assertWarmAdminScope("warm-admin-membership-revoked",token,2,List.of("939401:939101","939402:939101"));
                // 移除sys_user_warehouse的测试数据，构造缺失对象或隔离下一场景。
                jdbc.update("DELETE FROM sys_user_warehouse WHERE user_id=939006 AND warehouse_id=939101");
                // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
                try { assertWarmAdminScope("warm-admin-revoked-without-warehouse",token,0,List.of()); }
                // 在异常与正常结束时都执行必要的资源释放或状态复位。
                finally { jdbc.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id) VALUES (939006,939101)"); }
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            } finally {
                // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
                jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT 939006,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
            }
            // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
            assertWarmAdminScope("warm-admin-membership-restored",token,4,List.of("939401:939101","939401:939102","939402:939101","939403:939102"));
            // 直接改变角色定义的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='PLATFORM_ADMIN'");
            // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
            try { assertWarmAdminScope("warm-admin-role-disabled",token,2,List.of("939401:939101","939402:939101")); }
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            finally { jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PLATFORM_ADMIN'"); }
            // 直接改变角色定义的测试状态，构造并发修改、过期或业务前提变化。
            jdbc.update("UPDATE sys_role SET role_code='SYNTHETIC_REVOKED_ADMIN' WHERE role_code='PLATFORM_ADMIN'");
            // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
            try { assertWarmAdminScope("warm-admin-role-code-revoked",token,2,List.of("939401:939101","939402:939101")); }
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            finally { jdbc.update("UPDATE sys_role SET role_code='PLATFORM_ADMIN' WHERE role_code='SYNTHETIC_REVOKED_ADMIN'"); }
            // 复用业务断言核对实际状态、范围或持久化记录，确认本步骤没有额外副作用。
            assertWarmAdminScope("warm-admin-role-restored",token,4,List.of("939401:939101","939401:939102","939402:939101","939403:939102"));
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally { jdbc.update("DELETE FROM sys_user_warehouse WHERE user_id=939006 AND warehouse_id=939101"); }
    }
    // 核对Warm管理员Scope，把接口表现与数据库或事件流中的实际事实相互验证。
    void assertWarmAdminScope(String name,String token,long total,List<String> expected) throws Exception {
        // 核对当前权限读取器的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(rbac.findActiveAuthorization(939006).orElseThrow().roles()).contains("PLATFORM_ADMIN");
        // 保存当前业务状态，供后续步骤读取、传递或核对本次业务结果。
        var current=data(tasks(name,token,"metric=FULFILLMENT_WAITING",200));
        // 核对 JSON 中的总数，确认实际业务数据符合本场景的期望值。
        assertThat(current.path("total").asLong()).isEqualTo(total);
        // 核对业务标识集合的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
        assertThat(ids(current)).containsExactlyElementsOf(expected);
        // 核对记录数量View的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(countView(token)).containsEntry("FULFILLMENT_WAITING",total);
        // 核对当前权限读取器的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(rbac.findActiveAuthorization(939006).orElseThrow().roles()).contains("PLATFORM_ADMIN");
    }
    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    void fixtures() {
        // 保存测试参与者角色集合，供后续步骤读取、传递或核对本次业务结果。
        String[] roles={"FULFILLMENT_OPERATOR","FULFILLMENT_OPERATOR","PLATFORM_ADMIN","PRODUCT_OPERATOR","CUSTOMER","PLATFORM_ADMIN","FULFILLMENT_OPERATOR","FULFILLMENT_OPERATOR","FULFILLMENT_OPERATOR","CUSTOMER_SERVICE"};
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=10;n++) {
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic fulfillment','ACTIVE')",939000+n,"dashboard_fulfill_"+n,passwords.encode(PASSWORD));
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",939000+n,roles[n-1]);
        }
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 939006,id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR'");
        // 插入仓库夹具，建立本场景需要的关联关系和初始状态。
        for(long id=939101;id<=939103;id++)jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (?,?, 'synthetic-private-warehouse',?)",id,"FULFILL-W-"+id,id==939103?"DISABLED":"ENABLED");
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id) VALUES (939001,939101),(939002,939102),(939007,939101),(939008,939101)");
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (939201,'FULFILL-C','Synthetic')");
        // 插入商品夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,created_by,updated_by) VALUES (939202,'FULFILL-P',939201,'synthetic-private-title','ON_SALE',939004,939004)");
        // 插入SKU夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (939205,939202,'FULFILL-S',JSON_OBJECT(),UNHEX(SHA2('synthetic',256)),10,'ENABLED')");
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(int n=1;n<=10;n++) {
            // 保存状态，供后续步骤读取、传递或核对本次业务结果。
            String status=n==2?"PICKING":n==8?"CANCELLED":n==9?"PENDING_PAYMENT":"PAID";
            // 插入订单夹具，建立本场景需要的关联关系和初始状态。
            jdbc.update("INSERT INTO mall_order(id,order_no,user_id,status,idempotency_key,request_hash,preview_token_hash,paid_at) VALUES (?,?,939005,?,?,UNHEX(SHA2('synthetic',256)),UNHEX(SHA2('preview',256)),?)",939400+n,"synthetic-private-order-"+n,status,"fulfill-order-"+n,n>=9?null:java.sql.Timestamp.valueOf("2026-10-24 00:00:00.123"));
            // 插入mall_order_address夹具，建立本场景需要的关联关系和初始状态。
            if(n!=6)jdbc.update("INSERT INTO mall_order_address(id,order_id,receiver_cipher,phone_cipher,phone_hash,province_code,city_code,district_code,detail_cipher,snapshot_hash) VALUES (?,?,UNHEX('01'),UNHEX('01'),UNHEX(SHA2('synthetic-private-phone',256)),'x','x','x',UNHEX('01'),UNHEX(SHA2('synthetic',256)))",939500+n,939400+n);
            // 保存仓库，供后续步骤读取、传递或核对本次业务结果。
            long warehouse=n==3?939102:n==4?939103:939101;reserve(939600+n,939400+n,warehouse,1);
        }
        // 为指定仓库、订单和 SKU 准备库存预留夹具，覆盖履约任务范围及状态过滤。
        reserve(939620,939401,939102,1);reserve(939621,939407,939101,-1);
        // 插入发货单夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_shipment(id,shipment_no,order_id,warehouse_id,status) VALUES (939801,'SYNTHETIC-EXISTING-CLAIM',939405,939101,'CREATED')");
    }
    // 为指定仓库、订单和 SKU 准备库存预留夹具，覆盖履约任务范围及状态过滤。
    void reserve(long id,long order,long warehouse,int delta) {
        // 插入库存流水夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_inventory_log(id,warehouse_id,sku_id,order_id,biz_type,idempotency_key,delta_reserved,before_on_hand,after_on_hand,before_reserved,after_reserved,reason,trace_id) VALUES (?,?,939205,?,?,?,?,5,5,?,?,'synthetic-private-ledger',?)",id,warehouse,order,delta>0?"RESERVE":"RELEASE","fulfill-log-"+id,delta,delta>0?0:1,delta>0?1:0,"0".repeat(26));
    }
    // 选择工作台计数视图，验证不同角色和查询参数的返回契约。
    Map<String,Long> countView(String token)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard")).header("Authorization","Bearer "+token).GET().build();
        // 断言 HTTP 200，确认成功返回业务结果。
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","count-and-list-predicates-agree","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        // 调用场景业务接口并保存结果供后续验证。
        Map<String,Long> result=new HashMap<>();for(var item:data(response).path("metrics"))result.put(item.path("code").asText(),item.path("count").asLong());return result;
    }
    // 从分页结果中提取业务标识，核对范围过滤是否完整且无越权记录。
    List<String> ids(JsonNode data){List<String> result=new ArrayList<>();for(var item:data.path("items"))result.add(item.path("id").asText());return result;}
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","dashboard_fulfill_"+n,"password",PASSWORD)))).build();
        // 断言 HTTP 200，确认成功返回业务结果。
        var response=http.send(request,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();
    }
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 封装任务的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> tasks(String name,String token,String query,int status)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/admin/dashboard?view=tasks"+(query.isEmpty()?"":"&"+query))).timeout(Duration.ofSeconds(10));if(token!=null)request.header("Authorization","Bearer "+token);
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        var response=http.send(request.GET().build(),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain("synthetic-private","credential=","error_message","job_no","created_by","source_code","title","summary","acknowledgedBy","orderNo","receiver","phone","cipher","userId","content","jdbc:");return response;
    }
}
