// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.*;
// 引入模型调用预算与状态相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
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
import java.util.concurrent.atomic.AtomicBoolean;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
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
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.test.context.*;
// 引入 Spring 真实 Bean 的故障注入支持。
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 // 关闭测试启动横幅；限制测试日志级别；固定连接池大小，便于精确构造数据库连接耗尽。
 "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2",
 // 固定连接池大小，便于精确构造数据库连接耗尽；限制等待数据库连接的时间。
 "spring.datasource.hikari.minimum-idle=2","spring.datasource.hikari.connection-timeout=500",
 // 关闭商品索引清理；关闭商品索引重建。
 "smart-mall.search.product-cleanup.enabled=false","smart-mall.search.product-rebuild.enabled=false",
 // 关闭商品增量工作线程；关闭知识索引工作线程。
 "smart-mall.search.product-worker.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
 // 关闭RAG 恢复任务；关闭订单超时任务；关闭审计导出任务。
 "smart-mall.rag.recovery.enabled=false","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 // 关闭对象存储集成；为测试对象存储提供合成认证值。
 "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
 // 为测试对象存储提供合成认证值；指定本地测试上游或空地址；配置合成上游标识或空值。
 "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=",
 // 指定本地测试上游或空地址；配置合成上游标识或空值；固定测试向量维度以匹配索引契约。
 "smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.embedding.dimensions=2",
 // 固定测试向量维度以匹配索引契约。
 "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.knowledge.embedding-dimensions=2",
 // 隔离测试索引命名空间；设置测试 Elasticsearch 地址。
 "smart-mall.deployment.elasticsearch-index-prefix=product-job-retry-http-it","spring.elasticsearch.uris=http://127.0.0.1:1",
 // 限定测试浏览器来源以验证 CORS。
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
 // 配置合成的个人信息加密密钥。
 "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
 // 配置合成的个人信息摘要密钥。
 "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
 // 关闭ES 健康检查；关闭Redis 仓储扫描。
 "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 验证商品索引任务重试的集成行为。
class ProductIndexJobRetryHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON=new ObjectMapper();
    // 保存 测试登录口令、被测接口基础路径，供本类场景共享。
    static final String PASSWORD="SyntheticJobRetry123!",BASE="/admin/catalog/index-jobs";
    // 保存 索引任务主键起点、Outbox 测试事件主键起点、商品主键起点，供本类场景共享。
    static final long JOB=998300,EVENT=998400,PRODUCT=998200;
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            // 只使用本地已有镜像；隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withImagePullPolicy(n->false).withDatabaseName("product_job_retry_http_it").withUsername("test").withPassword("synthetic-test")
            // 设置容器启动参数。
            .withCommand("--log-bin-trust-function-creators=1");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine")
            // 只使用本地已有镜像；将容器服务端口映射到宿主随机端口。
            .withImagePullPolicy(n->false).withExposedPorts(6379);
    // 把容器实际地址和合成 JWT 密钥注册为 Spring 测试配置。
    // 参数 r：动态配置注册器或当前响应。
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) {
        // 使用测试 MySQL 容器的 JDBC 地址；使用测试数据库用户名。
        // 使用测试 MySQL 容器的 JDBC 地址。
        // 使用测试数据库用户名。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);
        // 使用容器合成数据库口令；使用 Redis 容器实际宿主地址。
        // 使用容器合成数据库口令。
        // 使用 Redis 容器实际宿主地址。
        r.add("spring.datasource.password",MYSQL::getPassword);r.add("spring.data.redis.host",REDIS::getHost);
        // 使用 Redis 映射到宿主机的端口；配置测试 Redis 认证参数。
        // 使用 Redis 映射到宿主机的端口。
        // 配置测试 Redis 认证参数。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 使用测试专用 JWT 私钥进行签名。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        // 使用测试专用 JWT 公钥验证令牌。
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    @LocalServerPort int port;
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    @Autowired JdbcTemplate jdbc;
    // 从测试上下文注入测试用户密码编码器。
    @Autowired PasswordEncoder encoder;
    // 从测试上下文注入用于独立连接和连接池耗尽场景的数据源。
    @Autowired javax.sql.DataSource dataSource;
    // 从测试上下文注入测试应用上下文。
    @Autowired org.springframework.context.ApplicationContext context;
    // 从测试上下文注入模型调用预算状态端口。
    @Autowired ModelCallBudgetStatusPort budget;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @MockitoSpyBean JdbcProductIndexJobRepository repository;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @MockitoSpyBean ElasticsearchProductIndexStore indexStore;
    // 保存 真实 HTTP 客户端，供本类场景共享。
    final HttpClient http=HttpClient.newHttpClient();
    // 创建可追加的场景结果集合。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    // 创建保留插入顺序的验收事实映射。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
    boolean completed;

    // 验证旧索引任务重试受当前权限与审计约束，两类队列原子更新且并发仅受理一次。
    @Test void currentPermissionAndAuditFenceTheAtomicLegacyRetry()throws Exception {
        // 准备用户、角色与业务记录的合成夹具。
        seed();
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String admin=login("job_retry_admin"),operator=login("job_retry_operator"),customer=login("job_retry_customer");
        // 场景 anonymous-list：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        // 场景 wrong-role-list：用不具备操作角色的令牌验证权限边界，预期 403（当前权限不足拒绝）。
        call("anonymous-list","GET",BASE,null,401);call("wrong-role-list","GET",BASE,customer,403);
        // 断言 分页返回结果中的 总条数等于 7。
        // 场景 operator-list：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var page=data(call("operator-list","GET",BASE,operator,200));assertThat(page.path("total").asInt()).isEqualTo(7);
        // 场景 operator-detail：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        data(call("operator-detail","GET",BASE+"/"+JOB,operator,200));
        // 场景 admin-list：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        data(call("admin-list","GET",BASE,admin,200));
        // 读取当前业务状态，供请求前后事实比较。
        var initial=state(0);
        // 撤销数据库当前授权，使已签发令牌进入权限失效场景。
        revoke();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 场景 warm-jwt-list-revoked：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。
            call("warm-jwt-list-revoked","GET",BASE,operator,403);
            // 场景 warm-jwt-detail-revoked：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。
            call("warm-jwt-detail-revoked","GET",BASE+"/"+JOB,operator,403);
            // 场景 warm-jwt-retry-revoked：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。
            retry("warm-jwt-retry-revoked",0,operator,403);
            // 断言 state(0)等于 initial。
            // 断言 audits(0)为零。
            assertThat(state(0)).isEqualTo(initial);assertThat(audits(0)).isZero();
        // 无论断言是否成功，都恢复当前数据库授权。
        } finally {restore();}
        // 持有连接池中的连接直到本块结束，模拟权限数据库无法再取得连接的场景。
        try(var a=dataSource.getConnection();var b=dataSource.getConnection()) {
            // 断言 a.isValid(1)为真。
            // 断言 b.isValid(1)为真。
            assertThat(a.isValid(1)).isTrue();assertThat(b.isValid(1)).isTrue();
            // 场景 warm-rbac-sql-unavailable：在数据库连接不可用时验证失败关闭策略，预期 503（依赖不可用拒绝）。
            call("warm-rbac-sql-unavailable","GET",BASE,operator,503);
        }
        // 场景 sql-restored-list：恢复权限或数据库后验证可正常重试，预期 200（成功响应）。
        call("sql-restored-list","GET",BASE,operator,200);
        // 创建原子故障开关。
        var revokeAfterList=new AtomicBoolean();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->{Object result=inv.callRealMethod();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if(revokeAfterList.compareAndSet(true,false))CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            // 返回result;}).when(repository).findPage(any())，供场景后续操作或断言复用。
            // 返回本次实际结果，供调用方继续处理和校验。
            // 把故障回调绑定到指定的监视方法。
            return result;}).when(repository).findPage(any());
        // 设置原子状态或故障模式。
        revokeAfterList.set(true);
        // 场景 permission-revoked-after-product-index-job-list：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try {call("permission-revoked-after-product-index-job-list","GET",BASE,operator,403);}
        // 无论断言是否成功，都恢复当前数据库授权。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 恢复指定监视方法的真实实现。
        finally {restore();doCallRealMethod().when(repository).findPage(any());}
        // 创建原子故障开关。
        var revokeAfterDetail=new AtomicBoolean();
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->{Object result=inv.callRealMethod();
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if(revokeAfterDetail.compareAndSet(true,false))CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            // 返回result;}).when(repository).findDetail(anyLong())，供场景后续操作或断言复用。
            // 返回本次实际结果，供调用方继续处理和校验。
            // 把故障回调绑定到指定的监视方法。
            return result;}).when(repository).findDetail(anyLong());
        // 设置原子状态或故障模式。
        revokeAfterDetail.set(true);
        // 场景 permission-revoked-after-product-index-job-detail：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try {call("permission-revoked-after-product-index-job-detail","GET",BASE+"/"+JOB,operator,403);}
        // 无论断言是否成功，都恢复当前数据库授权。
        finally {restore();}
        // 设置原子状态或故障模式。
        revokeAfterDetail.set(true);
        // 场景 permission-revoked-after-missing-product-index-job-detail：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        try {call("permission-revoked-after-missing-product-index-job-detail","GET",BASE+"/9999999",operator,403);}
        // 无论断言是否成功，都恢复当前数据库授权。
        // 恢复数据库授权，以验证权限恢复后的正常路径。
        // 恢复指定监视方法的真实实现。
        finally {restore();doCallRealMethod().when(repository).findDetail(anyLong());}
        // 场景 non-product-hidden：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        call("non-product-hidden","GET",BASE+"/"+(JOB+7),operator,404);
        // 场景 non-product-retry-notfound：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        retry("non-product-retry-notfound",7,operator,404);
        // 场景 missing-detail：核对缺失资源场景的可见性和错误优先级，预期 404（资源不存在或不可见）。
        call("missing-detail","GET",BASE+"/9999999",operator,404);
        // 场景 missing-retry：核对缺失资源场景的可见性和错误优先级，预期 404（资源不存在或不可见）。
        call("missing-retry","POST",BASE+"/9999999/retry",operator,404);
        // 场景 exhausted-no-budget-reset：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        // 场景 no-outbox-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        retry("exhausted-no-budget-reset",3,operator,409);retry("no-outbox-conflict",4,operator,409);
        // 断言 state(5)等于 mismatch。
        // 读取当前业务状态，供请求前后事实比较。
        // 场景 mismatched-outbox-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        var mismatch=state(5);retry("mismatched-outbox-conflict",5,operator,409);assertThat(state(5)).isEqualTo(mismatch);
        // 断言 audits(3)+audits(4)+audits(5)+audits(7)为零。
        assertThat(audits(3)+audits(4)+audits(5)+audits(7)).isZero();

        // 读取当前业务状态，供请求前后事实比较。
        var auditInitial=state(1);
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        jdbc.execute("CREATE TRIGGER reject_product_retry_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='PRODUCT_INDEX_JOB_RETRY_REQUESTED' AND NEW.target_id='998301' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic retry audit rejection'; END IF; END");
        // 断言 state(1)等于 auditInitial。
        // 场景 audit-failure-rolls-back-both-queues：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        // 断言 audits(1)为零。
        try {retry("audit-failure-rolls-back-both-queues",1,operator,503);assertThat(state(1)).isEqualTo(auditInitial);assertThat(audits(1)).isZero();}
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        finally {jdbc.execute("DROP TRIGGER reject_product_retry_audit");}
        // 场景 retry-after-audit-restored：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        // 核对受理结果、队列与审计的原子一致性。
        var auditSuccess=retry("retry-after-audit-restored",1,operator,202);accepted(1,auditSuccess,2,"PRODUCT_OPERATOR");
        // 断言 audits(1)等于 1。
        // 场景 accepted-retry-repeat-conflicts：重复提交以检验幂等重放或冲突处理，预期 409（版本、状态或幂等冲突）。
        retry("accepted-retry-repeat-conflicts",1,operator,409);assertThat(audits(1)).isEqualTo(1);

        // 创建场景所需线程池，支持受控并发或心跳调度。
        var pool=Executors.newFixedThreadPool(2);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 场景 concurrent-a：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            var a=pool.submit(()->retry("concurrent-a",0,operator,202,409));
            // 场景 concurrent-b：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            var b=pool.submit(()->retry("concurrent-b",0,operator,202,409));
            // 在有限超时内取得异步结果，确保并发操作实际完成。
            var first=a.get(20,TimeUnit.SECONDS);var second=b.get(20,TimeUnit.SECONDS);
            // 断言 HTTP 响应状态码恰好包含 202,409。
            assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(202,409);
            // 核对受理结果、队列与审计的原子一致性。
            accepted(0,first.statusCode()==202?first:second,2,"PRODUCT_OPERATOR");
        // 断言 pool.awaitTermination(10,TimeUnit.SECONDS)为真。
        // 无论断言是否成功，都回收测试执行器。
        } finally {pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}

        // 创建原子故障开关。
        // 读取当前业务状态，供请求前后事实比较。
        var revokedInitial=state(2);var once=new AtomicBoolean(true);
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->{Object result=inv.callRealMethod();long id=inv.getArgument(0);
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if(id==JOB+2&&Boolean.TRUE.equals(result)&&once.compareAndSet(true,false))
                // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            // 返回result;}).when(repository).scheduleRetry(anyLong(),anyInt(),any())，供场景后续操作或断言复用。
            // 返回本次实际结果，供调用方继续处理和校验。
            // 把故障回调绑定到指定的监视方法。
            return result;}).when(repository).scheduleRetry(anyLong(),anyInt(),any());
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 场景 grant-revoked-after-queue-update：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            retry("grant-revoked-after-queue-update",2,operator,403);
            // 断言 state(2)等于 revokedInitial。
            // 断言 audits(2)为零。
            assertThat(state(2)).isEqualTo(revokedInitial);assertThat(audits(2)).isZero();
        // 无论断言是否成功，都恢复当前数据库授权。
        // 恢复指定监视方法的真实实现。
        } finally {restore();doCallRealMethod().when(repository).scheduleRetry(anyLong(),anyInt(),any());}
        // 场景 grant-restored-retry：恢复权限或数据库后验证可正常重试，预期 202（异步任务受理）。
        accepted(2,retry("grant-restored-retry",2,operator,202),2,"PRODUCT_OPERATOR");
        // 场景 admin-delete-task-retry：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        accepted(6,retry("admin-delete-task-retry",6,admin,202),1,"PLATFORM_ADMIN");
        // 断言 操作审计记录数等于 4。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_INDEX_JOB_RETRY_REQUESTED'",Integer.class)).isEqualTo(4);
        // 保存 auditPath 接口或审计路径、actionCode、targetType、limit，供后续测试步骤使用。
        String auditPath="/admin/platform/audit-logs?actionCode=PRODUCT_INDEX_JOB_RETRY_REQUESTED&targetType=PRODUCT_INDEX_JOB&limit=20";
        // 场景 administrator-audit-query：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var visibleAudits=data(call("administrator-audit-query","GET",auditPath,admin,200));
        // 断言 visibleAudits中的 结果列表等于 4。
        assertThat(visibleAudits.path("items").size()).isEqualTo(4);
        // 遍历返回页中的业务记录，逐项核对可见性或选择符合条件的候选。
        for(var row:visibleAudits.path("items")){
            // 断言 数据库结果记录中的 actionCode等于 "PRODUCT_INDEX_JOB_RETRY_REQUESTED"。
            assertThat(row.path("actionCode").asText()).isEqualTo("PRODUCT_INDEX_JOB_RETRY_REQUESTED");
            // 断言 数据库结果记录中的 targetType等于 "PRODUCT_INDEX_JOB"。
            assertThat(row.path("targetType").asText()).isEqualTo("PRODUCT_INDEX_JOB");
            // 断言 JSON.readTree(row中的 after、状态等于 "RETRY_WAIT"。
            assertThat(JSON.readTree(row.path("after").asText()).path("status").asText()).isEqualTo("RETRY_WAIT");
        }
        // 场景 operator-audit-query-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("operator-audit-query-denied","GET",auditPath,operator,403);
        // 断言 索引任务记录数等于 4。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_index_job WHERE status='RETRY_WAIT'",Integer.class)).isEqualTo(4);
        // 断言 Outbox 事件记录数等于 4。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_outbox_event WHERE status='RETRY_WAIT'",Integer.class)).isEqualTo(4);
        // 断言 索引任务的 retry_count 查询值等于 3。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,JOB+3)).isEqualTo(3);
        // 断言 context.getBeansOfType(ProductOutboxJobScheduler.class)为空集合或空值。
        assertThat(context.getBeansOfType(ProductOutboxJobScheduler.class)).isEmpty();
        // 断言 context.getBeansOfType(ProductOutboxJobExecutor.class)为空集合或空值。
        assertThat(context.getBeansOfType(ProductOutboxJobExecutor.class)).isEmpty();
        // 断言 已使用的向量调用预算为零。
        // 断言 已使用的聊天调用预算为零。
        assertThat(budget.snapshot().embeddingUsed()).isZero();assertThat(budget.snapshot().chatUsed()).isZero();
        // 核对受监视端口的调用次数或未调用约束。
        verify(indexStore,never()).upsert(any(),any());verify(indexStore,never()).delete(any(),anyString(),anyLong());
        // 断言 商品索引重建任务记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild",Integer.class)).isZero();
        // 断言 商品索引清理任务记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_cleanup",Integer.class)).isZero();
        // 记录retryAuditRows、queuedProductJobs、queuedOutboxEvents、concurrentAccepted，供最终验收证据核对。
        facts.putAll(Map.of("retryAuditRows",4,"queuedProductJobs",4,"queuedOutboxEvents",4,"concurrentAccepted",1,
                // 设置concurrentConflicts、postUpdateRevocationRolledBack、exhaustedRetryCount等结构化参数或证据字段。
                "concurrentConflicts",1,"postUpdateRevocationRolledBack",true,"exhaustedRetryCount",3,
                // 设置向量预算尝试数、聊天预算尝试数、indexWritePortCalls等结构化参数或证据字段。
                "embeddingBudgetAttempts",0,"chatBudgetAttempts",0,"indexWritePortCalls",0));
        // 记录queueCounters，供最终验收证据核对。
        facts.put("queueCounters",Map.of("998300",2,"998301",2,"998302",2,"998306",1));
        // 记录fixtures，供最终验收证据核对。
        facts.put("fixtures",List.of("synthetic failed job/outbox pairs and wrong-scope rows","real JWT, custom wrong-role user with both grants",
                // 补充当前合成请求、断言或证据的文本参数。
                "SQL role grant revoke/restore including separate-thread committed revoke after queue writes",
                // 补充当前合成请求、断言或证据的文本参数。
                "audit rejection trigger creation/removal","both Hikari connections deliberately held; no existing business connections touched",
                // 补充当前合成请求、断言或证据的文本参数。
                "all workers disabled, model endpoints blank, ES loopback port1 and no index writes"));
        // 仅在前面的业务断言全部通过后，将场景标记为完成。
        completed=true;
    }

    // 核对受理响应、两类队列和审计记录完全一致。
    // 参数 n：固定主键段中的夹具序号；response：实际 HTTP 响应；count：预期数量或重试次数；role：测试使用的角色编码。
    void accepted(int n,HttpResponse<String> response,int count,String role)throws Exception {
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        // 计算当前配置项对应的接口路径。
        // 保存 当前测试记录标识、n，供后续测试步骤使用。
        var root=JSON.readTree(response.body());var value=root.path("data");long id=JOB+n;
        // 断言 解析后的业务值中的 状态等于 "RETRY_WAIT"。
        // 断言 解析后的业务值中的 任务标识等于 Long.toString(id)。
        assertThat(value.path("status").asText()).isEqualTo("RETRY_WAIT");assertThat(value.path("jobId").asText()).isEqualTo(Long.toString(id));
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        var next=LocalDateTime.parse(value.path("nextRetryAt").asText());
        // 断言 索引任务的 next_retry_at 查询值等于 next。
        assertThat(jdbc.queryForObject("SELECT next_retry_at FROM ops_index_job WHERE id=?",LocalDateTime.class,id)).isEqualTo(next);
        // 断言 Outbox 事件的 next_attempt_at 查询值等于 next。
        assertThat(jdbc.queryForObject("SELECT next_attempt_at FROM ops_outbox_event WHERE id=?",LocalDateTime.class,EVENT+n)).isEqualTo(next);
        // 断言 索引任务的 retry_count 查询值等于 count。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_index_job WHERE id=?",Integer.class,id)).isEqualTo(count);
        // 断言 Outbox 事件的 retry_count 查询值等于 count。
        assertThat(jdbc.queryForObject("SELECT retry_count FROM ops_outbox_event WHERE id=?",Integer.class,EVENT+n)).isEqualTo(count);
        // 读取操作审计的实际数据库事实，作为接口返回值之外的核对依据。
        var audit=jdbc.queryForMap("SELECT actor_role_code,trace_id,JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.nextRetryAt')) AS next_at,JSON_EXTRACT(after_json,'$.retryCount') AS retry_count FROM sys_audit_log WHERE action_code='PRODUCT_INDEX_JOB_RETRY_REQUESTED' AND target_id=?",Long.toString(id));
        // 断言 actor_role_code 字段值等于 role。
        // 断言 trace_id 字段值等于 root.path("traceId"。
        assertThat(audit.get("actor_role_code")).isEqualTo(role);assertThat(audit.get("trace_id")).isEqualTo(root.path("traceId").asText());
        // 断言 next_at 字段值等于 next.toString()。
        // 断言 retry_count 字段值等于 Integer.toString(count)。
        assertThat(audit.get("next_at")).isEqualTo(next.toString());assertThat(audit.get("retry_count").toString()).isEqualTo(Integer.toString(count));
        // 断言 audits(n)等于 1。
        assertThat(audits(n)).isEqualTo(1);
    }
    // 读取当前业务状态，供请求前后事实比较。
    // 参数 n：固定主键段中的夹具序号。
    List<Map<String,Object>> state(int n) {
        // 读取索引任务的实际数据库事实，作为接口返回值之外的核对依据。
        return jdbc.queryForList("SELECT j.status,j.retry_count,j.next_retry_at,j.error_code,j.finished_at,e.status AS event_status,e.retry_count AS event_retry,e.next_attempt_at,e.last_error FROM ops_index_job j LEFT JOIN ops_outbox_event e ON e.id=j.outbox_event_id WHERE j.id=?",JOB+n);
    }
    // 统计目标业务对应的审计行，检查幂等性与事务原子性。
    // 参数 n：固定主键段中的夹具序号。
    int audits(int n){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_INDEX_JOB_RETRY_REQUESTED' AND target_id=?",Integer.class,Long.toString(JOB+n));}
    // 直接撤销数据库中的角色或权限，使既有 JWT 保持不变而当前授权立即失效。
    void revoke(){jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='index-job:manage'");}
    // 补回场景撤销的数据库授权，让后续恢复请求可以继续验证。
    void restore(){jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,p.id FROM sys_role r JOIN sys_permission p ON p.permission_code='index-job:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    // 写入当前场景的合成用户、角色与业务记录，为请求和 SQL 断言建立前置状态。
    void seed() {
        // 按应用密码编码器生成合成用户的口令散列，以走真实登录校验。
        String hash=encoder.encode(PASSWORD);
        // 逐个处理 Map.of(998001L,"job_retry_admin",998002L,"job_retry_operator",998003L,"job_retry_customer").en…，验证每条记录或等待每个并发结果。
        for(var row:Map.of(998001L,"job_retry_admin",998002L,"job_retry_operator",998003L,"job_retry_customer").entrySet())
            // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic job retry','ACTIVE')",row.getKey(),row.getValue(),hash);
        // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998001,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
        // 向用户角色关联授予 PRODUCT_OPERATOR，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998002,id FROM sys_role WHERE role_code='PRODUCT_OPERATOR'");
        // 向用户角色关联授予 CUSTOMER，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 998003,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 向角色写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (998010,'RETRY_WRONG_ROLE','Synthetic wrong role','ACTIVE')");
        // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (998003,998010)");
        // 补入角色权限关联，建立本场景需要的当前权限。
        jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 998010,id FROM sys_permission WHERE permission_code IN ('catalog:manage','index-job:manage')");
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (998100,'JOB-RETRY','Synthetic retry category')");
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for(int n=0;n<7;n++) {
            // 向商品写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,version,created_by,updated_by) VALUES (?,?,998100,'Synthetic retry product',?,4,998001,998001)",PRODUCT+n,"JOB-RETRY-"+n,n==6?"OFF_SALE":"ON_SALE");
            // 保存 SSE 事件类型、n、retry、n、n，供后续测试步骤使用。
            // 保存 SSE 事件类型、n，供后续测试步骤使用。
            // 保存 retry、n、n，供后续测试步骤使用。
            String type=n==6?"PRODUCT_DELETE":"PRODUCT_UPSERT";int retry=n==3?3:n==6?0:1;
            // 按 (n!=4) 条件决定是否处理当前请求或退出等待。
            if(n!=4)jdbc.update("INSERT INTO ops_outbox_event(id,event_id,aggregate_type,aggregate_id,aggregate_version,event_type,payload_json,status,retry_count,last_error) VALUES (?,?,'PRODUCT',?,4,?,JSON_OBJECT(),'DEAD',?,'synthetic prior error')",
                    // 更新n，供当前场景后续步骤读取。
                    EVENT+n,String.format("%026d",EVENT+n),n==5?PRODUCT+6:PRODUCT+n,type,retry);
            // 向索引任务写入FAILED状态的合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,product_id,outbox_event_id,stage,status,progress_percent,retry_count,max_retry,target_version,error_code,finished_at) VALUES (?,?,UNHEX(LPAD(HEX(?),64,'0')),?,?,?,'WRITE_ES','FAILED',70,?,3,4,'INDEX_UNAVAILABLE',UTC_TIMESTAMP(3))",
                    // 更新n，供当前场景后续步骤读取。
                    JOB+n,"PI-RETRY-"+n,JOB+n,type,PRODUCT+n,n==4?null:EVENT+n,retry);
        }
        // 向索引任务写入FAILED状态的合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO ops_index_job(id,job_no,idempotency_key,job_type,stage,status,retry_count,max_retry) VALUES (?,'PI-RETRY-FULL',UNHEX(LPAD(HEX(?),64,'0')),'FULL_REBUILD','DONE','FAILED',1,3)",JOB+7,JOB+7);
    }
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    // 参数 account：合成登录账号。
    String login(String account)throws Exception {
        // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
        var request=HttpRequest.newBuilder(uri("/auth/login")).header("Origin","http://localhost:5173").header("Content-Type","application/json")
                // 设置实际 HTTP 方法与请求体，保持测试通过真实协议入口执行。
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account",account,"password",PASSWORD)))).build();
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var result=http.send(request,HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case","login","status",result.statusCode()));
        // 断言 HTTP 响应状态码等于 200。
        // 返回data(result)中的 访问令牌，供场景后续操作或断言复用。
        assertThat(result.statusCode()).isEqualTo(200);return data(result).path("accessToken").asText();
    }
    // 拼接随机监听端口、API 前缀和资源路径，避免依赖固定服务端口。
    // 参数 path：相对于 API 前缀的资源路径。
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    // 解析统一响应包并返回 data 业务节点。
    // 参数 response：实际 HTTP 响应。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 发送索引重试请求并检查受理或冲突状态。
    // 参数 name：验收步骤名称；n：固定主键段中的夹具序号；token：当前身份的 Bearer 令牌，空值表示匿名；expected：预期业务值或 HTTP 状态。
    HttpResponse<String> retry(String name,int n,String token,int... expected)throws Exception{return call(name,"POST",BASE+"/"+(JOB+n)+"/retry",token,expected);}
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；expected：预期 HTTP 状态码。
    HttpResponse<String> call(String name,String method,String path,String token,int... expected)throws Exception {
        // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        // 仅在提供身份令牌时添加 Bearer 认证头。
        var request=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20));if(token!=null)request.header("Authorization","Bearer "+token);
        // 按 (method.equals("POST") 条件决定是否处理当前请求或退出等待。
        if(method.equals("POST"))request.header("Origin","http://localhost:5173");
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var result=http.send(request.method(method,HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
        // 选取HTTP 响应状态码作为断言对象，后续检查其值、状态或可见性。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        requests.add(Map.of("case",name,"status",result.statusCode()));assertThat(result.statusCode()).as(name+" "+result.body()).isIn(Arrays.stream(expected).boxed().toList());
        // 按 (result.statusCode() 条件决定是否处理当前请求或退出等待。
        if(result.statusCode()<300&&path.startsWith(BASE))assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        assertThat(result.body()).doesNotContain(PASSWORD,"password_hash","jdbc:","SIGNAL SQLSTATE","synthetic retry audit rejection","leaseToken");
        // 返回本次实际结果，供调用方继续处理和校验。
        return result;
    }
    // 在用例结束后归档请求状态和业务事实，保留失败时的已完成步骤。
    @AfterEach void save()throws Exception {
        // 创建本次验收证据的父目录，供结果写出。
        // 确定当前场景的验收证据或合成资源文件路径。
        var p=Path.of("target/gates/product-index-job-retry-http.json");Files.createDirectories(p.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,
                // 设置验证范围等结构化参数或证据字段。
                "scope","Actual JWT current-role/grant checks, legacy retry job/outbox/audit atomicity, concurrent CAS and current grant after queue writes",
                // 设置验证边界等结构化参数或证据字段。
                "limitations","Synthetic failed pairs, grant and audit-trigger faults, deliberate local pool exhaustion; workers disabled so accepted means queued, not completed indexing or model calls."));
    }
}
