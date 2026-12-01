// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.*;

// 引入后台配置与审计业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.admin.application.*;
// 引入后台配置与审计业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.admin.infrastructure.*;
// 引入模型调用预算与状态相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.model.*;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.*;
// 引入 Java 标准库类型，支持本场景的基础数据与资源操作。
import java.net.*;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.*;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.*;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import org.mockito.invocation.InvocationOnMock;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 随机端口读取支持。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 认证与权限支持。
import org.springframework.security.crypto.password.PasswordEncoder;
// 引入 Spring 测试上下文生命周期隔离支持。
import org.springframework.test.annotation.DirtiesContext;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.TransactionSynchronizationManager;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.*;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 复用现有配置接口执行真实读写，并用独立提交的授权或配置变化构造并发窗口。
/** Existing B21 routes: real reads/writes plus independently committed grants/configuration races. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // 关闭测试启动横幅；限制测试日志级别；固定连接池大小，便于精确构造数据库连接耗尽；限制等待数据库连接的时间。
        "spring.main.banner-mode=off", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=4", "spring.datasource.hikari.minimum-idle=2", "spring.datasource.hikari.connection-timeout=500",
        // 固定 smart-mall.model.daily-budget.chat-calls 的测试值为 2；固定 smart-mall.model.daily-budget.embedding-calls 的测试值为 3；关闭RAG 恢复任务。
        "smart-mall.model.daily-budget.chat-calls=2", "smart-mall.model.daily-budget.embedding-calls=3", "smart-mall.rag.recovery.enabled=false",
        // 关闭知识索引工作线程；关闭商品增量工作线程；关闭订单超时任务；关闭审计导出任务。
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        // 关闭对象存储集成；为测试对象存储提供合成认证值。
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic", "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        // 限定测试浏览器来源以验证 CORS；配置合成的个人信息加密密钥。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173", "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥；指定本地测试上游或空地址；配置合成上游标识或空值。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=", "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=",
        // 关闭ES 健康检查；关闭Redis 仓储扫描。
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证平台配置读取、发布与版本一致性的集成行为。覆盖已有 JWT 下的实时撤权、依赖故障与恢复路径。
class PlatformSettingsAuthorityHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON = new ObjectMapper();
    // 保存 测试登录口令，供本类场景共享。
    static final String PASSWORD = "SyntheticSettingsAuthority123!";
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 只使用本地已有镜像；隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令；设置容器启动参数。
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("platform_settings_authority_it").withUsername("test").withPassword("synthetic-test");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name -> false).withExposedPorts(6379);
    // 注册测试依赖的动态地址及合成安全配置。
    // 参数 r：动态配置注册器或当前响应。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        // 使用测试 MySQL 容器的 JDBC 地址；使用测试数据库用户名；使用容器合成数据库口令。
        // 使用测试 MySQL 容器的 JDBC 地址。
        // 使用测试数据库用户名。
        // 使用容器合成数据库口令。
        r.add("spring.datasource.url", MYSQL::getJdbcUrl); r.add("spring.datasource.username", MYSQL::getUsername); r.add("spring.datasource.password", MYSQL::getPassword);
        // 使用 Redis 容器实际宿主地址；使用 Redis 映射到宿主机的端口；配置测试 Redis 认证参数。
        // 使用 Redis 容器实际宿主地址。
        // 使用 Redis 映射到宿主机的端口。
        // 配置测试 Redis 认证参数。
        r.add("spring.data.redis.host", REDIS::getHost); r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379)); r.add("spring.data.redis.password", () -> "");
        // 使用测试专用 JWT 私钥进行签名；使用测试专用 JWT 公钥验证令牌。
        // 使用测试专用 JWT 私钥进行签名。
        // 使用测试专用 JWT 公钥验证令牌。
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey); r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }
    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    @LocalServerPort int port;
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    @Autowired JdbcTemplate jdbc;
    // 从测试上下文注入测试用户密码编码器。
    @Autowired PasswordEncoder passwords;
    // 从测试上下文注入模型每日调用预算配置服务。
    @Autowired ModelBudgetSettingsService budgets;
    // 从测试上下文注入聊天请求超时配置服务。
    @Autowired ChatTimeoutSettingsService chatTimeout;
    // 从测试上下文注入助手入口开关配置服务。
    @Autowired AssistantEntrySettingsService entries;
    // 从测试上下文注入助手请求频率配置服务。
    @Autowired AssistantRequestRateSettingsService rates;
    // 从测试上下文注入回答引用数量配置服务。
    @Autowired AnswerCitationSettingsService citationLimits;
    // 从测试上下文注入订单保留时间配置服务。
    @Autowired OrderPaymentRetentionSettingsService retention;
    // 从测试上下文注入知识混合检索策略配置服务。
    @Autowired KnowledgeRetrievalSettingsService retrievalSettings;
    // 从测试上下文注入Redis 操作模板。
    @Autowired org.springframework.data.redis.core.StringRedisTemplate redis;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcModelBudgetSettingsRepository budgetRepository;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcChatTimeoutSettingsRepository chatRepository;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcAssistantEntrySettingsRepository entryRepository;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcAssistantRequestRateSettingsRepository rateRepository;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcAnswerCitationSettingsRepository citationRepository;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcOrderPaymentRetentionSettingsRepository retentionRepository;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean JdbcKnowledgeRetrievalSettingsRepository retrievalRepository;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建可追加的场景结果集合。
    final List<Map<String,Object>> requests = Collections.synchronizedList(new ArrayList<>());
    // 创建保留插入顺序的验收事实映射。
    final Map<String,Object> facts = new LinkedHashMap<>();
    // 创建线程安全故障模式引用。
    final AtomicReference<Fault> fault = new AtomicReference<>(Fault.NONE);
    // 创建线程安全故障模式引用。
    final AtomicReference<Kind> subject = new AtomicReference<>();
    // 创建线程安全调用计数器。
    final AtomicInteger readRevocations = new AtomicInteger(), writeRevocations = new AtomicInteger(), races = new AtomicInteger();
    // 保存 管理员访问令牌，供后续测试步骤使用。
    String admin;
    // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
    boolean completed;
    // 列出无故障、读后撤权、写后撤权及并发配置发布等注入模式。
    enum Fault { NONE, READ_REVOKE, WRITE_REVOKE, READ_PUBLISH_RACE }
    // 枚举本次统一验证的平台配置种类及其接口、配置键和审计目标。
    enum Kind {
        // 绑定该配置项的 HTTP 路径、数据库配置键和审计目标，供同一组权限测试复用。
        BUDGET("model-call-budget-settings", "model.daily-call-budget", "MODEL_CALL_BUDGET_SETTINGS"),
        // 绑定该配置项的 HTTP 路径、数据库配置键和审计目标，供同一组权限测试复用。
        CHAT("chat-timeout-settings", "model.chat-request-timeout", "CHAT_REQUEST_TIMEOUT_SETTINGS"),
        // 绑定该配置项的 HTTP 路径、数据库配置键和审计目标，供同一组权限测试复用。
        ENTRY("assistant-entry-settings", "assistant.entry-flags", "ASSISTANT_ENTRY_FLAGS"),
        // 绑定该配置项的 HTTP 路径、数据库配置键和审计目标，供同一组权限测试复用。
        RATE("assistant-request-rate-settings", "assistant.hourly-request-limits", "ASSISTANT_REQUEST_RATE_SETTINGS"),
        // 绑定该配置项的 HTTP 路径、数据库配置键和审计目标，供同一组权限测试复用。
        CITATION("answer-citation-settings", "rag.answer-citation-limit", "ANSWER_CITATION_SETTINGS"),
        // 绑定该配置项的 HTTP 路径、数据库配置键和审计目标，供同一组权限测试复用。
        RETENTION("order-payment-retention-settings", "trade.pending-payment-retention", "ORDER_PAYMENT_RETENTION_SETTINGS"),
        // 绑定该配置项的 HTTP 路径、数据库配置键和审计目标，供同一组权限测试复用。
        RETRIEVAL("knowledge-retrieval-settings", "rag.knowledge-retrieval-policy", "KNOWLEDGE_RETRIEVAL_SETTINGS");
        // 保存 存储键或测试幂等键、目标代际或目标对象，供本类场景共享。
        final String route, key, target;
        // 保存 当前检索或索引路由状态、存储键或测试幂等键、当前检索或索引路由状态、当前检索或索引路由状态、存储键或测试幂等键，供后续测试步骤使用。
        // 保存 当前检索或索引路由状态、存储键或测试幂等键、当前检索或索引路由状态、当前检索或索引路由状态，供后续测试步骤使用。
        // 更新存储键或测试幂等键，供当前场景后续步骤读取。
        // 更新目标代际或目标对象，供当前场景后续步骤读取。
        Kind(String route,String key,String target){this.route=route;this.key=key;this.target=target;}
        // 计算当前配置项对应的接口路径。
        String path(){return "/admin/platform/"+route;}
    }

    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(150)
    // 逐项验证配置读取和发布会复查当前权限，且不会混用不同版本的配置快照。
    void rechecksCurrentAuthorityAndRejectsMixedSnapshotsAcrossAllAcceptedSettings() throws Exception {
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        // 准备用户、角色与业务记录的合成夹具。
        seed(); admin=login("settings_authority_admin"); String operator=login("settings_authority_operator");
        // 在持久化调用点安装只用于测试的撤权或快照交错故障。
        installFaults();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 逐个处理 Kind.values(，验证每条记录或等待每个并发结果。
            for(Kind kind:Kind.values()) {
                // 场景 initial-default-：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
                var initial=data(send("initial-default-"+kind,"GET",kind.path(),admin,null,200));
                // 断言 操作前数据库快照中的 effective、版本为零。
                assertThat(initial.path("effective").path("version").asInt()).isZero();
                // 场景 anonymous-read-：以匿名身份验证认证边界，预期 401（未认证拒绝）。
                send("anonymous-read-"+kind,"GET",kind.path(),null,null,401);
                // 场景 operator-cannot-manage-：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
                send("operator-cannot-manage-"+kind,"GET",kind.path(),operator,null,403);
                // 场景 initial-publication-：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
                accepted(kind,send("initial-publication-"+kind,"POST",kind.path(),admin,body(kind,0),200),1);
                // 取得当前目录或预算快照。
                var before=snapshot(kind);
                // 设置下一次调用要触发的故障或阻塞点。
                arm(kind,Fault.READ_REVOKE);
                // 进入需要故障恢复或异常断言保护的测试步骤。
                // 场景 actual-history-read-then-grant-revoked-：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
                // 断言 当前故障注入模式的当前值为 Fault.NONE。
                try {withheld(send("actual-history-read-then-grant-revoked-"+kind,"GET",kind.path(),admin,null,403)); assertThat(fault).hasValue(Fault.NONE);}
                // 无论断言是否成功，都恢复当前数据库授权。
                finally {restore();}
                // 断言 snapshot(kind)等于 before。
                assertThat(snapshot(kind)).usingRecursiveComparison().isEqualTo(before);
                // 断言 data(send("read-restored-"+kind,"GET",kind中的 effective、版本等于 1。
                assertThat(data(send("read-restored-"+kind,"GET",kind.path(),admin,null,200)).path("effective").path("version").asInt()).isEqualTo(1);
                // 设置下一次调用要触发的故障或阻塞点。
                arm(kind,Fault.WRITE_REVOKE);
                // 进入需要故障恢复或异常断言保护的测试步骤。
                // 场景 actual-audit-write-then-grant-revoked-：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
                // 断言 当前故障注入模式的当前值为 Fault.NONE。
                try {withheld(send("actual-audit-write-then-grant-revoked-"+kind,"POST",kind.path(),admin,body(kind,1),403)); assertThat(fault).hasValue(Fault.NONE);}
                // 无论断言是否成功，都恢复当前数据库授权。
                finally {restore();}
                // 断言 snapshot(kind)等于 before。
                assertThat(snapshot(kind)).usingRecursiveComparison().isEqualTo(before);
                // 断言 count(kind)等于 1。
                // 断言 audits(kind)等于 1。
                assertThat(count(kind)).isEqualTo(1);assertThat(audits(kind)).isEqualTo(1);
                // 设置下一次调用要触发的故障或阻塞点。
                arm(kind,Fault.READ_PUBLISH_RACE);
                // 场景 concurrent-committed-publication-prevents-mixed-snapshot-：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
                withheld(send("concurrent-committed-publication-prevents-mixed-snapshot-"+kind,"GET",kind.path(),admin,null,409));
                // 断言 当前故障注入模式的当前值为 Fault.NONE。
                assertThat(fault).hasValue(Fault.NONE);
                // 场景 consistent-read-after-publication-：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
                var stable=data(send("consistent-read-after-publication-"+kind,"GET",kind.path(),admin,null,200));
                // 断言 stable中的 effective、版本等于 2。
                // 断言 stable中的 history等于 2。
                assertThat(stable.path("effective").path("version").asInt()).isEqualTo(2);assertThat(stable.path("history").size()).isEqualTo(2);
                // 断言 stable中的 history、版本等于 2。
                // 断言 stable中的 history、状态等于 "ACTIVE"。
                assertThat(stable.path("history").get(0).path("version").asInt()).isEqualTo(2);assertThat(stable.path("history").get(0).path("status").asText()).isEqualTo("ACTIVE");
                // 断言 count(kind)等于 2。
                // 断言 audits(kind)等于 2。
                assertThat(count(kind)).isEqualTo(2);assertThat(audits(kind)).isEqualTo(2);
            }
            // 在独立数据库连接范围内执行操作，结束时自动释放连接。
            try(var heldA=jdbc.getDataSource().getConnection();var heldB=jdbc.getDataSource().getConnection();var heldC=jdbc.getDataSource().getConnection();var heldD=jdbc.getDataSource().getConnection()) {
                // 场景 database-outage-withholds-snapshot：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
                withheld(send("database-outage-withholds-snapshot","GET",Kind.BUDGET.path(),admin,null,503));
            }
            // 场景 database-restored-snapshot：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            send("database-restored-snapshot","GET",Kind.BUDGET.path(),admin,null,200);
            // 断言 budgets.current()等于 new ModelCallBudgetLimits(8,12)。
            assertThat(budgets.current()).isEqualTo(new ModelCallBudgetLimits(8,12));
            // 断言 chatTimeout.current()等于 Duration.ofSeconds(6)。
            assertThat(chatTimeout.current()).isEqualTo(Duration.ofSeconds(6));
            // 断言 entries.capabilities()等于 new AssistantEntryFlags(false,true,false)。
            assertThat(entries.capabilities()).isEqualTo(new AssistantEntryFlags(false,true,false));
            // 断言 redis.hasKey("smart-mall:model:{daily-budget}:CHAT")为假。
            // 断言 redis.hasKey("smart-mall:model:{daily-budget}:EMBEDDING")为假。
            assertThat(redis.hasKey("smart-mall:model:{daily-budget}:CHAT")).isFalse();assertThat(redis.hasKey("smart-mall:model:{daily-budget}:EMBEDDING")).isFalse();
            // 断言 rates.current()等于 new AssistantRequestRateLimits(8,12)。
            assertThat(rates.current()).isEqualTo(new AssistantRequestRateLimits(8,12));
            // 断言 citationLimits.current()等于 new AnswerCitationLimit(6)。
            assertThat(citationLimits.current()).isEqualTo(new AnswerCitationLimit(6));
            // 断言 retention.current()等于 new OrderPaymentRetention(31)。
            assertThat(retention.current()).isEqualTo(new OrderPaymentRetention(31));
            // 断言 retrievalSettings.current()等于 new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.6"),6,8)。
            assertThat(retrievalSettings.current()).isEqualTo(new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.6"),6,8));
            // 断言 读后撤权触发次数的当前值为 7。
            // 断言 写后撤权触发次数的当前值为 7。
            // 断言 配置发布交错次数的当前值为 7。
            assertThat(readRevocations).hasValue(7);assertThat(writeRevocations).hasValue(7);assertThat(races).hasValue(7);
            // 记录settingKinds、finalVersionsPerKey、durableVersions、durableAuditRows，供最终验收证据核对。
            // 记录settingKinds，供最终验收证据核对。
            // 记录finalVersionsPerKey，供最终验收证据核对。
            // 记录durableVersions，供最终验收证据核对。
            // 记录durableAuditRows，供最终验收证据核对。
            // 记录readAfterCommittedRevocationsWithheld，供最终验收证据核对。
            // 记录writtenAuditRevocationsRolledBack，供最终验收证据核对。
            // 记录concurrentPublishedSnapshotsRejected，供最终验收证据核对。
            // 记录runtimeConsumersRetainFinalValues，供最终验收证据核对。
            // 记录newModelBudgetCounters，供最终验收证据核对。
            facts.put("settingKinds",7);facts.put("finalVersionsPerKey",2);facts.put("durableVersions",14);facts.put("durableAuditRows",14);facts.put("readAfterCommittedRevocationsWithheld",readRevocations.get());facts.put("writtenAuditRevocationsRolledBack",writeRevocations.get());facts.put("concurrentPublishedSnapshotsRejected",races.get());facts.put("runtimeConsumersRetainFinalValues",true);facts.put("newModelBudgetCounters",0);
            // 仅在前面的业务断言全部通过后，将场景标记为完成。
            completed=true;
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            restore();fault.set(Fault.NONE);
            // 创建本次验收证据的父目录，供结果写出。
            // 确定当前场景的验收证据或合成资源文件路径。
            var output=Path.of("target/gates/platform-settings-authority-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
            // 将请求与业务事实以可读 JSON 归档到测试输出目录。
            JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Budget/chat-timeout/entry/hourly-rate/citation/payment-retention/knowledge-retrieval settings HTTP, real SQL read/audit barriers, independently committed grant revocation and publication races","limitations","Synthetic local MySQL/Redis; last check/commit/response windows remain, not permanent atomic revocation. No Embedding-timeout protected patch, provider calls, arbitrary external DB mutation, multi-instance or production capacity proof."));
        }
    }

    // 在持久化调用点安装只用于测试的撤权或快照交错故障。
    void installFaults() {
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->history(Kind.BUDGET,inv)).when(budgetRepository).history();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->history(Kind.CHAT,inv)).when(chatRepository).history();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->history(Kind.ENTRY,inv)).when(entryRepository).history();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->history(Kind.RATE,inv)).when(rateRepository).history();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->history(Kind.CITATION,inv)).when(citationRepository).history();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->history(Kind.RETENTION,inv)).when(retentionRepository).history();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->history(Kind.RETRIEVAL,inv)).when(retrievalRepository).history();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->audit(Kind.BUDGET,inv)).when(budgetRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->audit(Kind.CHAT,inv)).when(chatRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->audit(Kind.ENTRY,inv)).when(entryRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->audit(Kind.RATE,inv)).when(rateRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->audit(Kind.CITATION,inv)).when(citationRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->audit(Kind.RETENTION,inv)).when(retentionRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->audit(Kind.RETRIEVAL,inv)).when(retrievalRepository).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
    }
    // 插入历史发布任务，让索引清理候选满足保留期。
    // 参数 kind：当前验证的平台配置种类；invocation：Mockito 真实方法调用上下文。
    Object history(Kind kind,InvocationOnMock invocation) throws Throwable {
        // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
        Object result=invocation.callRealMethod();
        // 按 (subject.get() 条件决定是否处理当前请求或退出等待。
        if(subject.get()!=kind)return result;
        // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
        if(fault.compareAndSet(Fault.READ_REVOKE,Fault.NONE)) {
            // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
            // 核对权限复查使用的事务隔离条件。
            // 原子累计一次调用或已完成事件。
            assertReadCommitted();CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);readRevocations.incrementAndGet();
        // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
        }else if(fault.compareAndSet(Fault.READ_PUBLISH_RACE,Fault.NONE)) {
            // 核对权限复查使用的事务隔离条件。
            assertReadCommitted();
            // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
            accepted(kind,CompletableFuture.supplyAsync(()->{
                // 进入需要故障恢复或异常断言保护的测试步骤。
                // 返回send("independent-publication-during-read-"+kind,"POST",kind.path(),admin,body(kind,1),200)，供场景后续操作或断言复用。
                // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
                try{return send("independent-publication-during-read-"+kind,"POST",kind.path(),admin,body(kind,1),200);}catch(Exception failure){throw new CompletionException(failure);}
            // 在有限超时内取得异步结果，确保并发操作实际完成。
            // 原子累计一次调用或已完成事件。
            }).get(8,TimeUnit.SECONDS),2);races.incrementAndGet();
        }
        // 返回本次实际结果，供调用方继续处理和校验。
        return result;
    }
    // 执行真实审计方法，并在指定配置的审计阶段注入授权或快照变化。
    // 参数 kind：当前验证的平台配置种类；invocation：Mockito 真实方法调用上下文。
    Object audit(Kind kind,InvocationOnMock invocation) throws Throwable {
        // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
        Object result=invocation.callRealMethod();
        // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
        if(subject.get()==kind && fault.compareAndSet(Fault.WRITE_REVOKE,Fault.NONE)) {
            // 断言 count(kind)等于 2。
            // 核对权限复查使用的事务隔离条件。
            // 断言 audits(kind)等于 2。
            assertReadCommitted();assertThat(count(kind)).isEqualTo(2);assertThat(audits(kind)).isEqualTo(2);
            // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
            // 原子累计一次调用或已完成事件。
            CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);writeRevocations.incrementAndGet();
        }
        // 返回本次实际结果，供调用方继续处理和校验。
        return result;
    }
    // 核对权限复查使用的事务隔离条件。
    // 断言 当前线程是否处于数据库事务中为真。
    // 断言 TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()等于 java.sql.Connection.TRANSACTION_READ_COMMITTED。
    void assertReadCommitted(){assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel()).isEqualTo(java.sql.Connection.TRANSACTION_READ_COMMITTED);}
    // 设置下一次调用要触发的故障或阻塞点。
    // 参数 kind：当前验证的平台配置种类；value：本次设置或核对的目标值。
    // 设置原子状态或故障模式。
    void arm(Kind kind,Fault value){subject.set(kind);fault.set(value);}
    // 构造本场景业务请求的明确字段，绑定预期版本、会话状态或确认指纹。
    // 参数 kind：当前验证的平台配置种类；expected：预期业务值或 HTTP 状态。
    Map<String,Object> body(Kind kind,int expected){
        // 创建保留插入顺序的验收事实映射。
        // 记录当前业务事实。
        var body=new LinkedHashMap<String,Object>();body.put("confirmed",true);body.put("expectedVersion",expected);
        // 按配置种类写入各自的检索阈值与 TopK、订单保留分钟数、引用上限、请求限额、模型预算、超时或助手入口开关。
        // 记录当前业务事实。
        switch(kind){case RETRIEVAL->{body.put("similarityThreshold",new java.math.BigDecimal("0.6"));body.put("bm25TopK",5+expected);body.put("knnTopK",7+expected);}case RETENTION->body.put("orderRetentionMinutes",30+expected);case CITATION->body.put("maxCitations",5+expected);case RATE->{body.put("guestRequestsPerHour",7+expected);body.put("userRequestsPerHour",11+expected);}case BUDGET->{body.put("chatCalls",7+expected);body.put("embeddingCalls",11+expected);}case CHAT->body.put("requestTimeoutSeconds",5+expected);case ENTRY->{body.put("aiChat",expected==0);body.put("aiGuide",true);body.put("guestAiChat",expected==0);}}
        // 返回请求负载，供场景后续操作或断言复用。
        return body;
    }
    // 写入当前场景的合成用户、角色与业务记录，为请求和 SQL 断言建立前置状态。
    void seed(){
        // 逐个处理 "settings_authority_operator",role=i==0?"PLATFORM_ADMIN":"PRODUCT_OPERATOR"，验证每条记录或等待每个并发结果。
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        // 保存 验收用例名称、i、role、i，供后续测试步骤使用。
        for(int i=0;i<2;i++){long id=997101+i;String name=i==0?"settings_authority_admin":"settings_authority_operator",role=i==0?"PLATFORM_ADMIN":"PRODUCT_OPERATOR";
            // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic settings authority','ACTIVE')",id,name,passwords.encode(PASSWORD));
            // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,role);}
    }
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    // 参数 account：合成登录账号。
    String login(String account)throws Exception{return data(send("login-"+account,"POST","/auth/login",null,Map.of("account",account,"password",PASSWORD),200)).path("accessToken").asText();}
    // 直接撤销数据库中的角色或权限，使既有 JWT 保持不变而当前授权立即失效。
    void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='config:manage'");}
    // 补回场景撤销的数据库授权，让后续恢复请求可以继续验证。
    void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='config:manage' WHERE r.role_code='PLATFORM_ADMIN'");}
    // 执行给定统计 SQL，作为接口外的数据库事实依据。
    // 参数 kind：当前验证的平台配置种类。
    int count(Kind kind){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,kind.key);}
    // 统计目标业务对应的审计行，检查幂等性与事务原子性。
    // 参数 kind：当前验证的平台配置种类。
    int audits(Kind kind){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type=?",Integer.class,kind.target);}
    // 读取指定配置版本和审计快照，用于比较发布或拒绝请求的持久化结果。
    // 参数 kind：当前验证的平台配置种类。
    Map<String,Object> snapshot(Kind kind){return Map.of("versions",jdbc.queryForList("SELECT * FROM sys_config WHERE config_key=? ORDER BY version_no",kind.key),"audits",jdbc.queryForList("SELECT * FROM sys_audit_log WHERE target_type=? ORDER BY id",kind.target));}
    // 核对受理响应、两类队列和审计记录完全一致。
    // 参数 kind：当前验证的平台配置种类；response：实际 HTTP 响应；version：预期业务版本或配置版本。
    void accepted(Kind kind,HttpResponse<String> response,int version)throws Exception {
        // 断言 响应 JSON 根节点中的 版本等于 version。
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        var root=JSON.readTree(response.body());assertThat(root.path("data").path("version").asInt()).isEqualTo(version);
        // 读取操作审计的实际数据库事实，作为接口返回值之外的核对依据。
        var row=jdbc.queryForMap("SELECT a.trace_id,a.actor_user_id,a.actor_role_code FROM sys_audit_log a JOIN sys_config c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type=? AND c.config_key=? AND c.version_no=?",kind.target,kind.key,version);
        // 断言 trace_id 字段值等于 root.path("traceId"。
        // 断言 actor_user_id 字段值等于 "997101"。
        // 断言 actor_role_code 字段值等于 "PLATFORM_ADMIN"。
        assertThat(row.get("trace_id")).isEqualTo(root.path("traceId").asText());assertThat(row.get("actor_user_id").toString()).isEqualTo("997101");assertThat(row.get("actor_role_code")).isEqualTo("PLATFORM_ADMIN");
    }
    // 断言当前权限失效时配置快照或写入结果不会返回。
    // 参数 response：实际 HTTP 响应。
    // 断言 JSON.readTree(response的响应内容为假。
    // 断言 HTTP 响应的响应内容不泄露或不包含 "\"history\"","\"effective\""。
    void withheld(HttpResponse<String> response)throws Exception {assertThat(JSON.readTree(response.body()).has("data")).isFalse();assertThat(response.body()).doesNotContain("\"history\"","\"effective\"");}
    // 解析统一响应包并返回 data 业务节点。
    // 参数 response：实际 HTTP 响应。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    HttpResponse<String> send(String name,String method,String path,String token,Object body,int status)throws Exception {
        // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        // 仅在提供身份令牌时添加 Bearer 认证头。
        // 按 (!method.equals("GET") 条件决定是否处理当前请求或退出等待。
        // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(15));if(token!=null)request.header("Authorization","Bearer "+token);if(!method.equals("GET"))request.header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type","application/json");
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 要求成功响应带 no-store，避免浏览器缓存权限相关业务数据。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        // 断言 HTTP 响应状态码等于 status。
        // 按 (status==200&&path.startsWith("/admin/") 条件决定是否处理当前请求或退出等待。
        // 按 (!path.equals("/auth/login") 条件决定是否处理当前请求或退出等待。
        // 返回HTTP 响应，供场景后续操作或断言复用。
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name).isEqualTo(status);if(status==200&&path.startsWith("/admin/"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");if(!path.equals("/auth/login"))assertThat(response.body()).doesNotContain(PASSWORD,"jdbc:","synthetic private","HikariPool","SQLTransientConnectionException");return response;
    }
}
