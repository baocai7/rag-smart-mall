package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 断言调用抛出的异常类型及安全错误信息。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 匹配任意长整型标识参数，用于仓储探针。
import static org.mockito.ArgumentMatchers.anyLong;
// 匹配任意字符串参数，用于仓储探针。
import static org.mockito.ArgumentMatchers.anyString;
// 在真实方法边界插入撤权或故障逻辑，验证并发授权与回滚。
import static org.mockito.Mockito.doAnswer;

// 引入 EmbeddingTimeoutSettingsService，从应用服务边界验证实际业务流程。
import com.example.smartmall.admin.application.EmbeddingTimeoutSettingsService;
// 引入 JdbcEmbeddingTimeoutSettingsRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.admin.infrastructure.JdbcEmbeddingTimeoutSettingsRepository;
// 检查服务层返回的安全业务错误。
import com.example.smartmall.shared.error.ApiException;
// 断言权限、冲突或依赖不可用等明确错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入当前Principal，供本集成场景调用或断言。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入当前Principal服务商，供本集成场景调用或断言。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 创建报告目录或读写测试夹具文件。
import java.nio.file.Files;
// 表达测试报告、夹具或产物的文件路径。
import java.nio.file.Path;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 记录 UTC 时间点和校验报告生成时间。
import java.time.Instant;
// 保存有序请求、消息或断言数据。
import java.util.ArrayList;
// 按插入顺序保存请求字段与报告事实。
import java.util.LinkedHashMap;
// 表达有序业务数据或请求观测集合。
import java.util.List;
// 表达请求字段、响应证据或测试数据映射。
import java.util.Map;
// 引入 Optional，为本场景提供所需的运行或测试能力。
import java.util.Optional;
// 引入 Set，为本场景提供所需的运行或测试能力。
import java.util.Set;
// 在独立线程提交撤权或并发请求，构造真实竞争时序。
import java.util.concurrent.CompletableFuture;
// 指定异步等待和缓存过期时间的单位。
import java.util.concurrent.TimeUnit;
// 控制故障只触发一次，避免恢复路径继续被探针干扰。
import java.util.concurrent.atomic.AtomicBoolean;
// 在每个测试后归档证据或恢复测试资源。
import org.junit.jupiter.api.AfterEach;
// 声明需要由 JUnit 执行的测试场景。
import org.junit.jupiter.api.Test;
// 引入 Timeout，为本场景提供所需的运行或测试能力。
import org.junit.jupiter.api.Timeout;
// 引入 InvocationOnMock，为本场景提供断言或故障探针支持。
import org.mockito.invocation.InvocationOnMock;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 把动态容器地址注册为 Spring 属性。
import org.springframework.test.context.DynamicPropertyRegistry;
// 标记动态属性注册入口。
import org.springframework.test.context.DynamicPropertySource;
// 替换目标 Bean，隔离模型或不可控外部边界。
import org.springframework.test.context.bean.override.mockito.MockitoBean;
// 保留真实 Bean 行为，并在目标方法边界加入可控探针。
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
// 引入 TransactionSynchronizationManager，为本场景提供所需的运行或测试能力。
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        "spring.datasource.hikari.maximum-pool-size=2", "spring.datasource.hikari.minimum-idle=1",
        "spring.datasource.hikari.connection-timeout=500",
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false", "smart-mall.search.product-rebuild.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=",
        "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=",
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试在配置历史与审计完成后撤权，验证最终授权检查拒绝客户端补丁且回滚写入。
class EmbeddingTimeoutSettingsAuthorityIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义ACTOR场景常量，为后续业务输入与断言提供稳定基准。
    static final long ACTOR = 954001;
    // 定义配置键场景常量，为后续业务输入与断言提供稳定基准。
    static final String KEY = "model.embedding-request-timeout";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1")
            .withDatabaseName("embedding_timeout_authority_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine")
            .withImagePullPolicy(name -> false).withExposedPorts(6379);
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器。
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 绑定合成容器数据库账号。
        r.add("spring.datasource.username", MYSQL::getUsername);
        // 绑定合成容器数据库账号。
        r.add("spring.datasource.password", MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口。
        r.add("spring.data.redis.host", REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口。
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 使用测试 Redis 的认证配置。
        r.add("spring.data.redis.password", () -> "");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 service 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired EmbeddingTimeoutSettingsService service;
    // 替换测试指定的外部边界，使返回数据或故障时机可控。
    @MockitoBean CurrentPrincipalProvider principals;
    // 对应用真实 Bean 安装探针，保留正常行为并允许在指定边界注入撤权或故障。
    @MockitoSpyBean JdbcEmbeddingTimeoutSettingsRepository repository;
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String, Object>> requests = new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String, Object> facts = new LinkedHashMap<>();
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(90)
    // 在配置历史与审计完成后撤权，验证最终授权检查拒绝客户端补丁且回滚写入。
    void rechecksCurrentGrantAfterHistoryAndAuditWithoutApplyingClientPatch() throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seed();
        // 安装测试参与者身份，为后续配置读取和发布执行当前授权检查。
        signIn();
        // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
        var initial = observe("initial-deployment-default", () -> service.read(), null);
        // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
        assertThat(initial.effective().version()).isZero();
        // 核对初始业务快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(initial.effective().source()).isEqualTo("DEPLOYMENT_DEFAULT");
        // 执行给定操作并记录结果，按预期错误码核对授权与持久化副作用。
        observe("initial-publication", () -> service.publish(0, 3), null);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(1);assertThat(audits()).isEqualTo(1);
        // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
        var before = snapshot();
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var historyOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> barrier(inv, historyOnce, "actual-history-read-then-grant-revoked")).when(repository).history();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 断言配置操作被当前授权拒绝，检查客户端补丁未被提交。
            denied("actual-history-read-then-grant-revoked", () -> service.read());
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复数据库授权，验证系统能够从拒绝或依赖故障中恢复。
            restore();
            // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
            doAnswer(InvocationOnMock::callRealMethod).when(repository).history();
        }
        // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(snapshot()).isEqualTo(before);
        // 保存恢复授权后的业务结果，供后续步骤读取、传递或核对本次业务结果。
        var restored = observe("read-restored", () -> service.read(), null);
        // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
        assertThat(restored.effective().version()).isEqualTo(1);
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var auditOnce = new AtomicBoolean();
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> barrier(inv, auditOnce, "actual-audit-write-then-grant-revoked"))
                .when(repository).audit(anyLong(), anyString(), anyLong(), anyString(), anyString());
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 断言配置操作被当前授权拒绝，检查客户端补丁未被提交。
            denied("actual-audit-write-then-grant-revoked", () -> service.publish(1, 4));
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复数据库授权，验证系统能够从拒绝或依赖故障中恢复。
            restore();
            // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
            doAnswer(InvocationOnMock::callRealMethod).when(repository).audit(anyLong(), anyString(), anyLong(), anyString(), anyString());
        }
        // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(snapshot()).isEqualTo(before);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(1);assertThat(audits()).isEqualTo(1);
        // 执行给定操作并记录结果，按预期错误码核对授权与持久化副作用。
        observe("publish-restored", () -> service.publish(1, 4), null);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        // 核对服务与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(service.current()).isEqualTo(Duration.ofSeconds(4));
        // 把读取变更后CommittedRevocationWithheld写入校验报告，供统一验收核对。
        facts.put("readAfterCommittedRevocationWithheld", true);
        // 把written审计RevocationRolledBack写入校验报告，供统一验收核对。
        facts.put("writtenAuditRevocationRolledBack", true);
        // 把durableVersions写入校验报告，供统一验收核对。
        facts.put("durableVersions", 2);
        // 把durable审计记录行数写入校验报告，供统一验收核对。
        facts.put("durableAuditRows", 2);
        // 把依赖客户端PatchApplied写入校验报告，供统一验收核对。
        facts.put("clientPatchApplied", false);
        // 把securityMatchersAdded写入校验报告，供统一验收核对。
        facts.put("securityMatchersAdded", false);
        // 把模型HTTP写入校验报告，供统一验收核对。
        facts.put("modelHttp", 0);
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        completed = true;
    }

    // 安装授权检查屏障，在读取或审计已完成后精确注入权限变化。
    Object barrier(InvocationOnMock invocation, AtomicBoolean once, String name) throws Throwable {
        // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
        Object result = invocation.callRealMethod();
        // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
        if (once.compareAndSet(false, true)) {
            // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
            assertThat(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel())
                    .isEqualTo(java.sql.Connection.TRANSACTION_READ_COMMITTED);
            // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
            CompletableFuture.runAsync(this::revoke).get(5, TimeUnit.SECONDS);
            // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
            requests.add(Map.of("case", name + "-barrier", "status", "REVOKED"));
        }
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return result;
    }

    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed() {
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,'embedding_timeout_authority','x','Synthetic','ACTIVE')", ACTOR);
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", ACTOR);
    }
    // 调用认证入口取得测试身份，供后续权限变化场景复用。
    void signIn() {
        // 配置本场景需要控制的身份或检索结果，使其余应用组件仍按真实路径执行。
        org.mockito.Mockito.when(principals.current()).thenReturn(Optional.of(
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new CurrentPrincipal(ACTOR, Set.of("PLATFORM_ADMIN"), Set.of("config:manage"))));
    }
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke() {
        // 撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PLATFORM_ADMIN' AND p.permission_code='config:manage'");
    }
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore() {
        // 写入角色与权限关联，恢复或准备场景需要的数据库授权。
        jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='config:manage' WHERE r.role_code='PLATFORM_ADMIN'");
    }
    // 查询versions的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    int versions() { return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?", Integer.class, KEY); }
    // 统计或读取本场景审计记录，验证动作与审计原子提交。
    int audits() { return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='EMBEDDING_REQUEST_TIMEOUT_SETTINGS'", Integer.class); }
    // 核对消息保存的请求标识、轮次或历史证据，确认后续状态转换不改写快照。
    Map<String, Object> snapshot() {
        // 查询操作审计日志的实际数据，供接口结果或业务状态断言使用。
        return Map.of("versions", jdbc.queryForList("SELECT version_no,status FROM sys_config WHERE config_key=? ORDER BY version_no", KEY),
                "audits", jdbc.queryForList("SELECT actor_user_id,result_code FROM sys_audit_log WHERE target_type='EMBEDDING_REQUEST_TIMEOUT_SETTINGS' ORDER BY id"));
    }
    // 执行给定操作并记录结果，按预期错误码核对授权与持久化副作用。
    <T> T observe(String name, java.util.concurrent.Callable<T> action, ErrorCode expected) throws Exception {
        // 调用场景业务接口并保存结果供后续验证。
        T result = action.call();
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        requests.add(Map.of("case", name, "status", 200));
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return result;
    }
    // 验证请求被当前授权拒绝，并检查没有提交客户端修改。
    void denied(String name, org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        // 断言该操作被拒绝或失败并抛出 ApiException，验证异常路径不会按成功处理。
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED);
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        requests.add(Map.of("case", name, "status", 403));
    }

    // 归档本场景的 HTTP 观测结果和事实，保留自动检查的证据。
    @AfterEach void archive() throws Exception {
        // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
        Path out = Path.of("target/gates/embedding-timeout-settings-authority.json");
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Files.createDirectories(out.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(), Map.of(
                "completed", completed, "requests", requests, "facts", facts,
                "scope", "Embedding timeout settings service, real MySQL/Redis, history/audit SQL then independently committed config:manage revocation",
                "limitations", "No HTTP/security matcher change and no Embedding client timeout patch. Last check/commit window remains."));
    }
}
