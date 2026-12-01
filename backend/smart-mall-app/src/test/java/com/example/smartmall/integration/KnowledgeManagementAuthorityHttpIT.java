package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 使用 Mockito 参数匹配和探针 API，控制目标边界的故障时机。
import static org.mockito.Mockito.*;
// 引入知识管理的领域或应用类型，供本集成场景使用。
import com.example.smartmall.knowledge.application.*;
// 引入 JdbcKnowledgeIndexJobRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeIndexJobRepository;
// 引入 JdbcKnowledgeSourceRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeSourceRepository;
// 引入 JdbcKnowledgeVersionRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionRepository;
// 引入模型调用预算状态端口，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 使用网络地址类型建立本地应用或模拟服务连接。
import java.net.*;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 使用时间类型表达 UTC 时间、超时、TTL 与租约期限。
import java.time.*;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 控制故障只触发一次，避免恢复路径继续被探针干扰。
import java.util.concurrent.atomic.AtomicBoolean;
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
// 使用 Spring 测试上下文 API 注册动态配置并管理夹具。
import org.springframework.test.context.*;
// 保留真实 Bean 行为，并在目标方法边界加入可控探针。
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 提供隔离的真实 MySQL 数据库。
import org.testcontainers.containers.MySQLContainer;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2",
 "spring.datasource.hikari.minimum-idle=2","spring.datasource.hikari.connection-timeout=500",
 "smart-mall.search.product-cleanup.enabled=false","smart-mall.search.product-rebuild.enabled=false",
 "smart-mall.search.product-worker.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
 "smart-mall.rag.recovery.enabled=false","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.embedding.dimensions=2",
 "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.knowledge.embedding-dimensions=2",
 "smart-mall.deployment.elasticsearch-index-prefix=knowledge-management-http-it","spring.elasticsearch.uris=http://127.0.0.1:1",
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证知识源、版本及分块预览使用当前授权，写入与审计异常必须共同回滚。
class KnowledgeManagementAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD="SyntheticJobRetry123!",BASE="/admin/knowledge/sources";
    // 定义知识源场景常量，为后续业务输入与断言提供稳定基准。
    static final long SOURCE=994300,VERSION=994400,JOB=994500,PRODUCT=994200;
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(n->false).withDatabaseName("knowledge_management_http_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(n->false).withExposedPorts(6379);
    // 将测试容器地址和测试签名密钥注册到 Spring 配置，避免连接开发环境的依赖。
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);
        // 绑定合成容器数据库账号；绑定 Redis 的实际主机与映射端口。
        r.add("spring.datasource.password",MYSQL::getPassword);r.add("spring.data.redis.host",REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 encoder 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder encoder;
    // 注入 dataSource 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired javax.sql.DataSource dataSource;
    // 注入 context 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired org.springframework.context.ApplicationContext context;
    // 注入 budget 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ModelCallBudgetStatusPort budget;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean JdbcKnowledgeIndexJobRepository jobs;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean JdbcKnowledgeSourceRepository sources;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean KnowledgeVersionDocumentService documents;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean JdbcKnowledgeVersionRepository versions;
    // 创建读取探针目标，保存本步骤需要的状态或隔离测试对象。
    final java.util.concurrent.atomic.AtomicReference<String> readTarget=new java.util.concurrent.atomic.AtomicReference<>();
    // 保存操作后的观测值读取，供后续步骤读取、传递或核对本次业务结果。
    Runnable afterRead=()->{};
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newHttpClient();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 保存新建业务对象，供后续步骤读取、传递或核对本次业务结果。
    long created;
    // 验证知识源、版本及分块预览使用当前授权，写入与审计异常必须共同回滚。
    @Test void currentAuthorityAndAuditProtectSourcesVersionsAndPreview() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seed();
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin=login("management_admin"),operator=login("management_operator"),faq=login("management_faq"),service=login("management_service"),customer=login("management_customer");
        // 不携带身份调用，检查匿名访问边界，预期 403（当前权限不足）。
        call("anonymous-list","GET",BASE,null,null,401);call("faq-only-list","GET",BASE,faq,null,403);call("wrong-role-list","GET",BASE,customer,null,403);
        // 读取或变更目标业务状态，核对授权、期望版本与持久化结果。
        status("anonymous-source-status",SOURCE,"DISABLED",0,null,401);
        // 读取或变更目标业务状态，核对授权、期望版本与持久化结果。
        status("wrong-role-source-status",SOURCE,"DISABLED",0,customer,403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("operator-list","GET",BASE,operator,null,200);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("explicit-customer-service-list","GET",BASE,service,null,200);
        // 调用场景业务接口并保存结果供后续验证，预期 201（成功创建记录）。
        var creation=call("customer-service-creates-source","POST",BASE,service,createBody("AUTH-SOURCE"),201);
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        created=Long.parseLong(data(creation).path("id").asText());accepted(creation,"KNOWLEDGE_SOURCE_CREATED","CUSTOMER_SERVICE",0);
        // 断言数据库事实：查询知识源的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT created_by FROM ai_knowledge_source WHERE id=?",Long.class,created)).isEqualTo(994004L);
        // 调用/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("operator-detail","GET",BASE+"/"+created,operator,null,200);
        // 调用/admin/knowledge/versions?sourceId= 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("service-version-list","GET","/admin/knowledge/versions?sourceId="+SOURCE,service,null,200);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var preview=data(call("service-inline-preview","GET",previewPath(),service,null,200));
        // 核对 JSON 中的业务明细 / 合成内容，确认实际业务数据符合本场景的期望值。
        assertThat(preview.path("items").get(0).path("content").asText()).contains("Reviewed fixture content");
        // 逐项验证知识源、版本和分块预览读取期间的授权变化不会泄露结果。
        verifyReadFences(operator);
        // 撤销当前参与者的数据库授权，后续使用同一令牌检查即时拒绝。
        var before=sourceState(created);revoke();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
            call("warm-list-revoked","GET",BASE,operator,null,403);
            // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
            call("warm-detail-revoked","GET",BASE+"/"+created,operator,null,403);
            // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
            call("warm-version-list-revoked","GET","/admin/knowledge/versions?sourceId="+SOURCE,operator,null,403);
            // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
            call("warm-preview-revoked","GET",previewPath(),operator,null,403);
            // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
            call("warm-create-revoked","POST",BASE,operator,createBody("AUTH-DENIED"),403);
            // 修改知识源与商品的绑定，验证商品状态、当前授权和乐观锁条件。
            binding("warm-binding-revoked",created,null,0,operator,403);
            // 调用知识源元数据更新接口，核对当前授权和版本变更。
            metadata("warm-metadata-revoked",0,operator,403);
            // 读取或变更目标业务状态，核对授权、期望版本与持久化结果。
            status("warm-status-revoked",created,"DISABLED",0,operator,403);
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        } finally {restore();}
        // 核对知识源标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(sourceState(created)).isEqualTo(before);assertThat(sourceAudits()).isEqualTo(1);
        // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=994002");
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        try {call("warm-disabled-user","GET",BASE,operator,null,403);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=994002");}
        // 直接改变角色定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='PRODUCT_OPERATOR'");
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        try {call("warm-disabled-role","GET",BASE,operator,null,403);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PRODUCT_OPERATOR'");}
        // 占满测试连接池的连接，构造旧 JWT 仍有效但当前数据库授权无法读取的场景。
        try(var a=dataSource.getConnection();var b=dataSource.getConnection()) {
            // 核对首个并发结果的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(a.isValid(1)).isTrue();assertThat(b.isValid(1)).isTrue();
            // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
            call("sql-unavailable","GET",BASE,operator,null,503);
            // 调用/ 接口并保存结果供后续验证，预期 503（依赖不可用）。
            for(String path:List.of(BASE+"/"+SOURCE,"/admin/knowledge/versions?sourceId="+SOURCE,"/admin/knowledge/jobs","/admin/knowledge/jobs/"+JOB))call("sql-unavailable-other-read","GET",path,operator,null,503);
        }
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("sql-restored","GET",BASE,operator,null,200);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String id:List.of("0","-1","9223372036854775808","18446744073709551615")) {
            // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
            call("invalid-product-filter-"+id,"GET",BASE+"?productId="+id,operator,null,400);
            // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
            call("invalid-source-detail-"+id,"GET",BASE+"/"+id,operator,null,400);
            // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
            call("invalid-version-source-"+id,"GET","/admin/knowledge/versions?sourceId="+id,operator,null,400);
            // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
            call("invalid-preview-id-"+id,"GET","/admin/knowledge/versions/"+id+"/chunks/preview",operator,null,400);
        }
        // 修改知识源与商品的绑定，验证商品状态、当前授权和乐观锁条件。
        binding("invalid-write-source",0,null,0,operator,400);
        // 读取或变更目标业务状态，核对授权、期望版本与持久化结果。
        status("source-version-overflow",created,"DISABLED",Integer.MAX_VALUE,operator,400);
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        call("missing-source","GET",BASE+"/999999999",operator,null,404);
        // 修改知识源与商品的绑定，验证商品状态、当前授权和乐观锁条件。
        binding("missing-product",created,"999999999",0,operator,404);
        // 修改知识源与商品的绑定，验证商品状态、当前授权和乐观锁条件。
        binding("received-version-blocks-rebind",SOURCE,Long.toString(PRODUCT),0,operator,422);
        // 调用/ 接口并保存结果供后续验证。
        call("received-version-blocks-metadata","PATCH",BASE+"/"+SOURCE,operator,metadataBody(0),422);
        // 在知识源写入和审计边界注入故障，确认记录与审计一并回滚。
        verifySourceAuditFences(operator);
        // 保存索引任务标识Initial，供后续步骤读取、传递或核对本次业务结果。
        var jobInitial=jobState();
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("CREATE TRIGGER reject_source_management_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='AI_KNOWLEDGE_SOURCE' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic source audit rejection'; END IF; END");
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
            call("create-audit-failure","POST",BASE,operator,createBody("AUDIT-REJECTED"),503);
            // 断言数据库事实：统计知识源的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_source WHERE source_code='AUDIT-REJECTED'",Integer.class)).isZero();
            // 调用知识源元数据更新接口，核对当前授权和版本变更。
            metadata("metadata-audit-failure",0,operator,503);
            // 修改知识源与商品的绑定，验证商品状态、当前授权和乐观锁条件。
            binding("binding-audit-failure",created,Long.toString(PRODUCT),0,operator,503);
            // 读取或变更目标业务状态，核对授权、期望版本与持久化结果。
            status("status-and-job-audit-failure",SOURCE,"DISABLED",0,operator,503);
            // 核对知识源标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(sourceState(created)).isEqualTo(before);assertThat(jobState()).isEqualTo(jobInitial);assertThat(sourceAudits()).isEqualTo(1);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {jdbc.execute("DROP TRIGGER reject_source_management_audit");}
        // 验证已接受动作返回的业务字段及落库结果。
        accepted(metadata("metadata-after-audit-restored",0,operator,200),"KNOWLEDGE_SOURCE_METADATA_UPDATED","PRODUCT_OPERATOR",1);
        // 验证已接受动作返回的业务字段及落库结果。
        accepted(binding("bind-product",created,Long.toString(PRODUCT),1,operator,200),"KNOWLEDGE_SOURCE_PRODUCT_UPDATED","PRODUCT_OPERATOR",2);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var current=sourceState(created);var once=new AtomicBoolean(true);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result=inv.callRealMethod();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if(Boolean.TRUE.equals(result)&&once.compareAndSet(true,false)) {
                // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
                assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                // 断言数据库事实：读取知识源的乐观锁版本，确认成功时递增、拒绝时保持原值。
                assertThat(jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,created)).isEqualTo(3);
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
        }).when(sources).updateMetadata(anyLong(),anyString(),anyString(),any(),anyInt());
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用知识源元数据更新接口，核对当前授权和版本变更。
            metadata("committed-revoke-after-source-write",2,operator,403);
            // 核对仅触发一次的故障开关与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(once.get()).isFalse();assertThat(sourceState(created)).isEqualTo(current);assertThat(sourceAudits()).isEqualTo(3);
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        } finally {restore();doCallRealMethod().when(sources).updateMetadata(anyLong(),anyString(),anyString(),any(),anyInt());}
        // 验证已接受动作返回的业务字段及落库结果。
        accepted(metadata("administrator-recovers-metadata",2,admin,200),"KNOWLEDGE_SOURCE_METADATA_UPDATED","PLATFORM_ADMIN",3);
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var pool=Executors.newFixedThreadPool(2);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 保存首个并发结果，供后续步骤读取、传递或核对本次业务结果。
            var a=pool.submit(()->status("concurrent-disable-a",created,"DISABLED",3,operator,200,409));
            // 保存请求构造器，供后续步骤读取、传递或核对本次业务结果。
            var b=pool.submit(()->status("concurrent-disable-b",created,"DISABLED",3,operator,200,409));
            // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
            var first=a.get(20,TimeUnit.SECONDS);var second=b.get(20,TimeUnit.SECONDS);
            // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
            assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(200,409);
            // 验证已接受动作返回的业务字段及落库结果。
            accepted(first.statusCode()==200?first:second,"KNOWLEDGE_SOURCE_STATUS_UPDATED","PRODUCT_OPERATOR",4);
        // 无论场景是否成功都关闭执行器，释放测试线程。
        } finally {pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        // 验证已接受动作返回的业务字段及落库结果。
        accepted(status("service-reenables-source",created,"ENABLED",4,service,200),"KNOWLEDGE_SOURCE_STATUS_UPDATED","CUSTOMER_SERVICE",5);
        // 验证已接受动作返回的业务字段及落库结果。
        accepted(status("source-disable-terminates-active-job",SOURCE,"DISABLED",0,operator,200),"KNOWLEDGE_SOURCE_STATUS_UPDATED","PRODUCT_OPERATOR",1);
        // 断言数据库事实：读取索引任务的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,JOB)).isEqualTo("FAILED");
        // 断言数据库事实：读取知识版本的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ai_knowledge_version WHERE id=?",String.class,VERSION)).isEqualTo("FAILED");
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForMap("SELECT lease_owner,lease_until,heartbeat_at,next_retry_at FROM ops_index_job WHERE id=?",JOB).values()).containsOnlyNulls();
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT finished_at FROM ops_index_job WHERE id=?",LocalDateTime.class,JOB)).isNotNull();
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,JOB)).isEqualTo(1);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 409（状态或版本冲突）。
        call("disabled-source-retry-denied","POST","/admin/knowledge/jobs/"+JOB+"/retry",operator,null,409);
        // 验证已接受动作返回的业务字段及落库结果。
        accepted(status("service-reenables-job-source",SOURCE,"ENABLED",1,service,200),"KNOWLEDGE_SOURCE_STATUS_UPDATED","CUSTOMER_SERVICE",2);
        // 断言数据库事实：读取索引任务的实际状态，核对生命周期转换和失败回滚。
        assertThat(jdbc.queryForObject("SELECT status FROM ops_index_job WHERE id=?",String.class,JOB)).isEqualTo("FAILED");
        // 验证索引重试动作遇到审计失败时不会提交任务变更。
        verifyRetryAuditFence(operator);
        // 调用/admin/knowledge/jobs/ 接口并保存结果供后续验证，预期 202（接受异步处理）。
        var queued=data(call("explicit-retry-after-source-enabled","POST","/admin/knowledge/jobs/"+JOB+"/retry",operator,null,202));
        // 核对 JSON 中的状态，确认实际业务数据符合本场景的期望值。
        assertThat(queued.path("status").asText()).isEqualTo("RETRY_WAIT");
        // 断言数据库事实：查询索引任务的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,JOB)).isEqualTo(2);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result=inv.callRealMethod();CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);return result;
        // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
        }).when(documents).parseVersion(VERSION);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
            var denied=call("preview-read-then-committed-revoke","GET",previewPath(),operator,null,403);
            // 核对denied的数量、字段或状态约束，验证当前场景的业务结果。
            assertThat(denied.body()).doesNotContain("Reviewed fixture content");
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        } finally {restore();doCallRealMethod().when(documents).parseVersion(VERSION);}
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        call("administrator-preview-after-permission-restored","GET",previewPath(),admin,null,200);
        // 保存审计记录路径，供后续步骤读取、传递或核对本次业务结果。
        String auditPath="/admin/platform/audit-logs?targetType=AI_KNOWLEDGE_SOURCE&limit=20";
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var auditRows=data(call("administrator-source-audit-query","GET",auditPath,admin,null,200));
        // 核对 JSON 中的业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(auditRows.path("items").size()).isEqualTo(8);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var row:auditRows.path("items")) {
            // 核对 JSON 中的操作后的观测值 / titleSha256，确认实际业务数据符合本场景的期望值。
            var after=JSON.readTree(row.path("after").asText());assertThat(after.path("titleSha256").asText()).matches("[0-9a-f]{64}");
            // 核对 JSON 中的操作后的观测值，确认实际业务数据符合本场景的期望值。
            assertThat(row.path("after").asText()).doesNotContain("合成审计标题","合成审计说明","Updated metadata");
        }
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        call("service-audit-read-denied","GET",auditPath,service,null,403);
        // 断言数据库事实：统计知识源的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_source",Integer.class)).isEqualTo(2);
        // 核对知识源标识Audits与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(sourceAudits()).isEqualTo(8);
        // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED'",Integer.class)).isEqualTo(1);
        // 断言数据库事实：统计用户与角色的关联、角色与权限的关联、权限定义的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role ur JOIN sys_role_permission rp ON rp.role_id=ur.role_id JOIN sys_permission permission ON permission.id=rp.permission_id WHERE ur.user_id=994004 AND permission.permission_code IN ('catalog:manage','index-job:manage')",Integer.class)).isZero();
        // 断言应用上下文为空，确认无匹配数据或不应暴露业务结果。
        assertThat(context.getBeansOfType(KnowledgeIndexJobScheduler.class)).isEmpty();verify(jobs,never()).claimBatch(anyString(),anyInt(),any(),any());
        // 断言模型调用预算接口为零，确认失败或拒绝路径没有额外副作用。
        assertThat(budget.snapshot().embeddingUsed()).isZero();assertThat(budget.snapshot().chatUsed()).isZero();
        // 断言数据库事实：统计场景数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        for(String table:List.of("ai_knowledge_chunk","ops_outbox_event","ops_product_index_rebuild","ops_product_index_cleanup"))assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).as(table).isZero();
        // 把知识源标识审计记录行数、重试审计记录行数、新建业务对象Sources写入校验报告，供统一验收核对。
        facts.putAll(Map.of("sourceAuditRows",8,"retryAuditRows",1,"createdSources",1,"sourceRowsIncludingFixture",2,
                "finalSourceVersion",5,"fixtureSourceVersion",2,"postWriteRevocationRolledBack",true,"postReadRevocationSuppressedPreview",true,
                "newEmbeddingBudgetAttempts",0,"newChatBudgetAttempts",0));
        // 把written审计RevocationsRolledBack写入校验报告，供统一验收核对。
        facts.put("writtenAuditRevocationsRolledBack",5);
        // 把读取变更后CommittedRevocationsWithheld、缺失TargetsAlsoRechecked、independent读取CommittedInsideOuterRepeatable读取写入校验报告，供统一验收核对。
        facts.put("readAfterCommittedRevocationsWithheld",5);facts.put("missingTargetsAlsoRechecked",2);facts.put("independentReadCommittedInsideOuterRepeatableRead",5);
        // 把会话及状态夹具任务状态、重试WAIT、会话及状态夹具任务重试数量写入校验报告，供统一验收核对。
        facts.put("fixtureJobState","RETRY_WAIT");facts.put("fixtureJobRetryCount",2);facts.put("fixtureVersionState","FAILED");
        // 把concurrentAccepted、concurrentConflicts、审计记录Rejected写入Kinds写入校验报告，供统一验收核对。
        facts.put("concurrentAccepted",1);facts.put("concurrentConflicts",1);facts.put("auditRejectedWriteKinds",List.of("create","metadata","product-binding","status-with-job-version-termination"));
        // 把fixtures写入校验报告，供统一验收核对。
        facts.put("fixtures",List.of("realJWT,FAQ-only andwrong-role denied;explicitknowledge-grantedCS allowedwithoutproductgrants",
                "syntheticRUNNINGjob/INDEXINGinlineversion;workersoff,source disable terminalizes then explicitretryqueues",
                "audittrigger removed;roles/grants/user faults restored;two localpoolconnections heldandreleased",
                "separate-threadcommitted revocation aftersourcewrite andafteractualinlineparse; parsingoutsideSQLtransaction",
                "audit snapshots storeSHA256title/description withstate/identity/version,notrawmetadata text"));
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed=true;
    }
    // 声明测试辅助契约，复用宿主的依赖、参与者身份与数据库观测能力。
    @FunctionalInterface interface CheckedHttp {HttpResponse<String> run()throws Exception;}
    // 在知识源写入和审计边界注入故障，确认记录与审计一并回滚。
    void verifySourceAuditFences(String operator)throws Exception {
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        var actions=new LinkedHashMap<String,CheckedHttp>();
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        actions.put("create",()->call("revoke-after-source-create-audit","POST",BASE,operator,createBody("AUDIT-REVOKED"),403));
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        actions.put("metadata",()->metadata("revoke-after-source-metadata-audit",0,operator,403));
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        actions.put("binding",()->binding("revoke-after-source-binding-audit",created,Long.toString(PRODUCT),0,operator,403));
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        actions.put("disable-with-job",()->status("revoke-after-source-disable-audit",SOURCE,"DISABLED",0,operator,403));
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var entry:actions.entrySet()) {
            // 创建原子开关，控制撤权或故障仅在指定调用中触发。
            var before=sourceState(created);var sourceJob=jobState();int audits=sourceAudits();var once=new AtomicBoolean(true);
            // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
            doAnswer(inv->{inv.callRealMethod();
                // 核对知识源标识Audits与预期一致，检查业务状态或持久化结果是否按约定变化。
                assertThat(sourceAudits()).isEqualTo(audits+1);
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                if(once.compareAndSet(true,false))CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
                // 结束无返回值探针，不额外提供业务结果。
                return null;
            // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
            }).when(sources).auditSource(anyLong(),anyString(),anyString(),anyString(),any(),any());
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 核对仅触发一次的故障开关的数量、字段或状态约束，验证当前场景的业务结果。
                entry.getValue().run();assertThat(once.get()).as(entry.getKey()).isFalse();
                // 核对知识源标识状态与预期一致，检查业务状态或持久化结果是否按约定变化。
                assertThat(sourceState(created)).isEqualTo(before);assertThat(jobState()).isEqualTo(sourceJob);assertThat(sourceAudits()).isEqualTo(audits);
                // 断言数据库事实：统计知识源的匹配记录数，用持久化事实检查成功、回滚或重复写入。
                assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_source WHERE source_code='AUDIT-REVOKED'",Integer.class)).isZero();
            // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
            }finally{restore();doCallRealMethod().when(sources).auditSource(anyLong(),anyString(),anyString(),anyString(),any(),any());}
        }
    }
    // 验证索引重试动作遇到审计失败时不会提交任务变更。
    void verifyRetryAuditFence(String operator)throws Exception {
        // 统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        var before=jobState();int audits=jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED'",Integer.class);var once=new AtomicBoolean(true);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv->{inv.callRealMethod();
            // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED'",Integer.class)).isEqualTo(audits+1);
            // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
            if(once.compareAndSet(true,false))CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);return null;
        // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
        }).when(jobs).auditRetry(anyLong(),anyString(),anyLong(),anyInt(),any());
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 核对仅触发一次的故障开关的数量、字段或状态约束，验证当前场景的业务结果。
            call("revoke-after-knowledge-retry-audit","POST","/admin/knowledge/jobs/"+JOB+"/retry",operator,null,403);assertThat(once.get()).isFalse();
            // 断言数据库事实：统计操作审计日志的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(jobState()).isEqualTo(before);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED'",Integer.class)).isEqualTo(audits);
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        }finally{restore();doCallRealMethod().when(jobs).auditRetry(anyLong(),anyString(),anyLong(),anyInt(),any());}
    }
    // 记录真实读取已发生的观测点，用于在返回之前注入授权变化。
    void readObserved(String name) {
        // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
        if(!readTarget.compareAndSet(name,null))return;
        // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
        assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
        // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
        assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isCurrentTransactionReadOnly()).isTrue();
        // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
        assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()).isEqualTo(java.sql.Connection.TRANSACTION_READ_COMMITTED);
        // 在真实读取完成后运行撤权回调，验证返回业务结果前的最终权限检查。
        afterRead.run();
    }
    // 在仓储读取边界安装探针，验证读取完成后仍必须检查当前权限。
    void installReadObservers() {
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv->{var result=inv.callRealMethod();readObserved("source-list");return result;}).when(sources).findPage(any());
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv->{var result=inv.callRealMethod();readObserved("source-detail");return result;}).when(sources).findById(anyLong());
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv->{var result=inv.callRealMethod();readObserved("version-list");return result;}).when(versions).findPage(any());
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv->{var result=inv.callRealMethod();readObserved("job-list");return result;}).when(jobs).findPage(any());
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv->{var result=inv.callRealMethod();readObserved("job-detail");return result;}).when(jobs).findDetail(anyLong());
    }
    // 逐项验证知识源、版本和分块预览读取期间的授权变化不会泄露结果。
    void verifyReadFences(String operator)throws Exception {
        // 在仓储读取边界安装探针，验证读取完成后仍必须检查当前权限。
        installReadObservers();
        // 调用/ 接口并保存结果供后续验证。
        var paths=new LinkedHashMap<String,String>();paths.put("source-list",BASE);paths.put("source-detail",BASE+"/"+SOURCE);
        // 调用/admin/knowledge/versions?sourceId= 接口并保存结果供后续验证。
        paths.put("version-list","/admin/knowledge/versions?sourceId="+SOURCE);paths.put("job-list","/admin/knowledge/jobs");paths.put("job-detail","/admin/knowledge/jobs/"+JOB);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var entry:paths.entrySet()) {
            // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            call("read-fence-warm-"+entry.getKey(),"GET",entry.getValue(),operator,null,200);
            // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
            afterRead=()->{try{CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);}catch(Exception ex){throw new AssertionError(ex);}};
            // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
            readTarget.set(entry.getKey());
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
                var response=call("committed-revoke-after-real-query-"+entry.getKey(),"GET",entry.getValue(),operator,null,403);
                // 核对读取探针目标的数量、字段或状态约束，验证当前场景的业务结果。
                assertThat(readTarget.get()).isNull();assertThat(response.body()).doesNotContain("Fixture inline knowledge","Reviewed fixture content","KB-MANAGEMENT-FIXTURE");
            // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
            }finally{readTarget.set(null);restore();}
            // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            call("read-fence-recovery-"+entry.getKey(),"GET",entry.getValue(),operator,null,200);
        }
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var name:List.of("source-detail","job-detail")) {
            // 保存业务接口路径，供后续步骤读取、传递或核对本次业务结果。
            String path=name.equals("source-detail")?BASE+"/999999999":"/admin/knowledge/jobs/999999999";
            // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
            readTarget.set(name);
            // 核对读取探针目标的数量、字段或状态约束，验证当前场景的业务结果。
            try {call("missing-target-committed-revoke-"+name,"GET",path,operator,null,403);assertThat(readTarget.get()).isNull();}
            // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
            finally {readTarget.set(null);restore();}
            // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 404（资源不存在或不可见）。
            call("missing-target-after-restore-"+name,"GET",path,operator,null,404);
        }
        // Direct service checks are separate from TCP observations. Decode the actual login JWT.
        // 取得当前线程安全上下文，供内部服务调用使用测试用户身份。
        var holder=org.springframework.security.core.context.SecurityContextHolder.getContext();var previous=holder.getAuthentication();
        // 把测试 JWT 安装到认证上下文，使内部调用经过当前身份和权限检查。
        holder.setAuthentication(new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(context.getBean(org.springframework.security.oauth2.jwt.JwtDecoder.class).decode(operator),List.of()));
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 创建外层只读事务，保存本步骤需要的状态或隔离测试对象。
            var outer=new org.springframework.transaction.support.TransactionTemplate(context.getBean(org.springframework.transaction.PlatformTransactionManager.class));
            // 显式使用只读可重复读事务包裹读取，验证最终授权检查不会受旧事务快照误导。
            outer.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);outer.setReadOnly(true);outer.setTimeout(15);
            // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
            for(String name:paths.keySet())outer.executeWithoutResult(status->{
                // 核对当前业务状态Grant数量的数量、字段或状态约束，验证当前场景的业务结果。
                assertThat(currentGrantCount()).isPositive();
                // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
                afterRead=()->{try{CompletableFuture.runAsync(this::revokeDirect).get(5,TimeUnit.SECONDS);}catch(Exception ex){throw new AssertionError(ex);}};
                // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
                readTarget.set(name);
                // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
                try {
                    // 断言该操作被拒绝或失败并抛出 ApiException，验证异常路径不会按成功处理。
                    assertThatThrownBy(()->invokeRead(name)).isInstanceOf(com.example.smartmall.shared.error.ApiException.class).satisfies(ex->assertThat(((com.example.smartmall.shared.error.ApiException)ex).errorCode()).isEqualTo(com.example.smartmall.shared.error.ErrorCode.ACCESS_DENIED));
                    // 核对读取探针目标的数量、字段或状态约束，验证当前场景的业务结果。
                    assertThat(readTarget.get()).isNull();assertThat(currentGrantCount()).isPositive();
                // 在异常与正常结束时都执行必要的资源释放或状态复位。
                }finally{readTarget.set(null);restoreDirect();}
            });
        // 把测试 JWT 安装到认证上下文，使内部调用经过当前身份和权限检查。
        }finally{holder.setAuthentication(previous);afterRead=()->{};readTarget.set(null);}
    }
    // 查询当前业务状态Grant数量的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    int currentGrantCount(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='knowledge:manage'",Integer.class);}
    // 按指定资源类型调用实际读取边界，验证事务内的当前授权检查。
    void invokeRead(String name) {
        // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
        switch(name) {
            // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
            case "source-list" -> context.getBean(KnowledgeSourceQueryService.class).list(null,null,null,null);
            // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
            case "source-detail" -> context.getBean(KnowledgeSourceQueryService.class).detail(Long.toString(SOURCE));
            // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
            case "version-list" -> context.getBean(KnowledgeVersionQueryService.class).list(Long.toString(SOURCE),null,null,null);
            // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
            case "job-list" -> context.getBean(KnowledgeIndexJobQueryService.class).list(null,null,null,null,null);
            // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
            case "job-detail" -> context.getBean(KnowledgeIndexJobQueryService.class).detail(Long.toString(JOB));
            // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
            default -> throw new IllegalArgumentException();
        }
    }
    // 通过独立数据库操作撤销权限，构造与业务事务并发的授权变化。
    void revokeDirect(){direct("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='knowledge:manage'");}
    // 恢复直接撤销的数据库授权，为下一组故障场景复用夹具。
    void restoreDirect(){direct("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    // 使用独立数据库连接执行授权变更，使其提交不依赖当前业务事务。
    void direct(String sql){try(var connection=java.sql.DriverManager.getConnection(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());var statement=connection.createStatement()){statement.executeUpdate(sql);}catch(java.sql.SQLException ex){throw new AssertionError("Synthetic fixture connection failed",ex);}}
    // 构造创建知识源所需的元数据，供正常和输入校验路径使用。
    Object createBody(String code){return Map.of("sourceCode",code,"sourceType","faq","title"," 合成审计标题 ","description"," 合成审计说明 ");}
    // 构造带期望版本的知识源元数据请求，验证乐观锁约束。
    Object metadataBody(int version){var body=new LinkedHashMap<String,Object>();body.put("sourceType","MANUAL");body.put("title","Updated metadata");body.put("description",null);body.put("version",version);return body;}
    // 构造指定知识版本的分块预览路径，绑定当前版本和分页条件。
    String previewPath(){return "/admin/knowledge/versions/"+VERSION+"/chunks/preview";}
    // 调用知识源元数据更新接口，核对当前授权和版本变更。
    HttpResponse<String> metadata(String name,int version,String token,int... expected)throws Exception{return call(name,"PATCH",BASE+"/"+created,token,metadataBody(version),expected);}
    // 修改知识源与商品的绑定，验证商品状态、当前授权和乐观锁条件。
    HttpResponse<String> binding(String name,long id,String product,int version,String token,int... expected)throws Exception{var body=new LinkedHashMap<String,Object>();body.put("productId",product);body.put("version",version);return call(name,"PUT",BASE+"/"+id+"/product",token,body,expected);}
    // 读取或变更目标业务状态，核对授权、期望版本与持久化结果。
    HttpResponse<String> status(String name,long id,String status,int version,String token,int... expected)throws Exception{return call(name,"PATCH",BASE+"/"+id+"/status",token,Map.of("status",status,"version",version),expected);}
    // 验证已接受动作返回的业务字段及落库结果。
    void accepted(HttpResponse<String> response,String action,String role,int version)throws Exception {
        // 核对 JSON 中的业务数据节点 / 版本号，确认实际业务数据符合本场景的期望值。
        var root=JSON.readTree(response.body());var result=root.path("data");assertThat(result.path("version").asInt()).isEqualTo(version);
        // 查询操作审计日志的实际数据，供接口结果或业务状态断言使用。
        var audit=jdbc.queryForMap("SELECT actor_role_code,trace_id,JSON_EXTRACT(after_json,'$.version') AS source_version,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.titleSha256')) AS title_hash FROM sys_audit_log WHERE action_code=? AND target_id=? ORDER BY id DESC LIMIT 1",action,result.path("id").asText());
        // 核对 JSON 中的链路标识，确认实际业务数据符合本场景的期望值。
        assertThat(audit.get("actor_role_code")).isEqualTo(role);assertThat(audit.get("trace_id")).isEqualTo(root.path("traceId").asText());assertThat(audit.get("source_version").toString()).isEqualTo(Integer.toString(version));
        // 把合成正文编码为指定字符集的字节，用于真实 HTTP 或对象存储读写。
        var titleHash=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(result.path("title").asText().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        // 核对审计记录与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(audit.get("title_hash")).isEqualTo(titleHash);
    }
    // 读取知识源当前状态，确认拒绝或故障后状态保持一致。
    List<Map<String,Object>> sourceState(long id){return jdbc.queryForList("SELECT source_code,product_id,source_type,title,description,status,version,updated_at FROM ai_knowledge_source WHERE id=?",id);}
    // 读取索引任务当前状态，确认重试和审计结果原子提交。
    List<Map<String,Object>> jobState(){return jdbc.queryForList("SELECT s.status AS source_status,s.version AS source_version,v.status AS version_status,v.error_code AS version_error,j.status,j.retry_count,j.error_code,j.finished_at,j.lease_owner,j.lease_until,j.heartbeat_at,j.next_retry_at FROM ops_index_job j JOIN ai_knowledge_version v ON v.id=j.knowledge_version_id JOIN ai_knowledge_source s ON s.id=v.source_id WHERE j.id=?",JOB);}
    // 查询知识源标识Audits的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    int sourceAudits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_SOURCE'",Integer.class);}
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission permission ON permission.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND permission.permission_code='knowledge:manage'");}
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,permission.id FROM sys_role r JOIN sys_permission permission ON permission.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed() {
        // 对合成测试密码生成真实编码摘要，使登录经过应用正常认证流程。
        String hash=encoder.encode(PASSWORD);
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        for(var row:Map.of(994001L,"management_admin",994002L,"management_operator",994003L,"management_faq",994004L,"management_service",994005L,"management_customer").entrySet())jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic source management','ACTIVE')",row.getKey(),row.getValue(),hash);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        for(var row:Map.of(994001L,"PLATFORM_ADMIN",994002L,"PRODUCT_OPERATOR",994003L,"CUSTOMER_SERVICE",994004L,"CUSTOMER_SERVICE",994005L,"CUSTOMER").entrySet())jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",row.getKey(),row.getValue());
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 994001,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 插入角色定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (994010,'KNOWLEDGE_MANAGEMENT_FIXTURE','Synthetic grant','ACTIVE')");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (994004,994010),(994005,994010)");
        // 写入角色与权限关联，恢复或准备场景需要的数据库授权。
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 994010,id FROM sys_permission WHERE permission_code='knowledge:manage'");
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (994100,'KNOWLEDGE-MANAGEMENT','Synthetic category')");
        // 插入商品夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,version,created_by,updated_by) VALUES (?,'KNOWLEDGE-MANAGEMENT',994100,'Synthetic product','ON_SALE',4,994001,994001)",PRODUCT);
        // 插入知识源夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,source_type,title,status,created_by) VALUES (?,'MANAGEMENT-FIXTURE','FAQ','Fixture inline knowledge','ENABLED',994001)",SOURCE);
        // 插入知识版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status) VALUES (?,?,1,'Reviewed fixture content.',UNHEX(SHA2('Reviewed fixture content.',256)),'INDEXING')",VERSION,SOURCE);
        // 插入索引任务夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,knowledge_version_id,stage,status,retry_count,max_retry,lease_owner,lease_until,heartbeat_at) VALUES (?,'KB-MANAGEMENT-FIXTURE',UNHEX(LPAD(HEX(?),64,'0')),'KNOWLEDGE_INDEX',?,'PARSE','RUNNING',1,3,'fixture-worker',UTC_TIMESTAMP(3)+INTERVAL 60 SECOND,UTC_TIMESTAMP(3))",JOB,JOB,VERSION);
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。 参数依次提供登录账号。
    String login(String account)throws Exception{return data(call("login","POST","/auth/login",null,Map.of("account",account,"password",PASSWORD),200)).path("accessToken").asText();}
    // 把相对接口路径拼接到应用随机端口和 API 前缀，生成请求地址。 参数依次提供业务接口路径。
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、请求或响应体、预期状态码。
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int... expected)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);
        // 提供测试来源，经过跨域或访客写入检查；声明 JSON 请求体格式。
        if(!method.equals("GET"))request.header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type","application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var result=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        requests.add(Map.of("case",name,"status",result.statusCode()));assertThat(result.statusCode()).as(name+" "+result.body()).isIn(Arrays.stream(expected).boxed().toList());
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(result.statusCode()<300&&(path.startsWith(BASE)||path.startsWith("/admin/knowledge/versions")))assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(result.body()).doesNotContain(PASSWORD,"password_hash","jdbc:","SIGNAL SQLSTATE","synthetic source audit rejection");return result;
    }
    // 将请求轨迹、场景事实及完成标志写入 target/gates，供统一验收读取。
    @AfterEach void save()throws Exception {
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        var output=Path.of("target/gates/knowledge-management-authority-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
                "scope","Actual JWT current authority, source CRUD/audit atomicity, terminal job/version onsource disable, bounded private preview andpostreadrevocation; five reads rechecked after real SQL in independent READ_COMMITTED, also under an outer REPEATABLE_READ service transaction",
                "limitations","Synthetic failed inline version/RUNNING job anddirectory rows; workersoff,accepted retry onlyqueued; no actualupload/MinIO,formalprovider/data/quality orUI acceptance."));
    }
}
