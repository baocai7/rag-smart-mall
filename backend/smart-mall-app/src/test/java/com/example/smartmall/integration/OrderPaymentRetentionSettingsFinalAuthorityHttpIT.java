// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.*;

// 引入 com.example.smartmall.auth.domain.AccessTokenIssuer，用于本场景的依赖装配。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ApiException;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ErrorCode;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入订单、支付及库存生命周期相关类型，供当前集成场景装配与验证。
import com.example.smartmall.trade.application.OrderTimeoutJob;
// 引入订单、支付及库存生命周期相关类型，供当前集成场景装配与验证。
import com.example.smartmall.trade.infrastructure.JdbcOrderLifecycleRepository;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.*;
// 引入 Java 标准库类型，支持本场景的基础数据与资源操作。
import java.net.*;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 独立数据库连接和 SQL 故障控制工具。
import java.sql.Timestamp;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.temporal.ChronoUnit;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.*;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.boot.test.context.TestConfiguration;
// 引入 Spring 随机端口读取支持。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.context.annotation.*;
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
import org.testcontainers.containers.*;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 使用真实配置 HTTP、超时消费任务及行锁和释放 SQL；订单本身由明确的合成夹具建立。
/** Real governance HTTP and scheduled consumer/row-lock/release SQL; orders are explicit synthetic fixtures. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 导入本测试专用 Bean 配置，例如固定时钟。
@Import(OrderPaymentRetentionSettingsFinalAuthorityHttpIT.FixedTime.class)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        // 关闭测试启动横幅；限制测试日志级别；固定连接池大小，便于精确构造数据库连接耗尽；限制等待数据库连接的时间。
        "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2","spring.datasource.hikari.minimum-idle=1","spring.datasource.hikari.connection-timeout=300",
        // 关闭RAG 恢复任务；关闭知识索引工作线程；关闭商品增量工作线程；关闭审计导出任务。
        "smart-mall.rag.recovery.enabled=false","smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false","smart-mall.admin.audit-export.enabled=false",
        // 启用订单超时任务；延后自动轮询，避免与手动故障交错争抢任务；固定 smart-mall.trade.order-timeout.pending-payment-timeout 的测试值为 30m。
        "smart-mall.trade.order-timeout.enabled=true","smart-mall.trade.order-timeout.initial-delay-ms=3600000","smart-mall.trade.order-timeout.pending-payment-timeout=30m",
        // 关闭对象存储集成；为测试对象存储提供合成认证值。
        "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        // 限定测试浏览器来源以验证 CORS；配置合成的个人信息加密密钥。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173","smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥；指定本地测试上游或空地址；配置合成上游标识或空值。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=","smart-mall.chat.base-url=","smart-mall.chat.api-key=","smart-mall.embedding.base-url=","smart-mall.embedding.api-key=",
        // 关闭ES 健康检查；关闭Redis 仓储扫描。
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 验证订单待支付保留时长配置与超时释放库存的集成行为。覆盖已有 JWT 下的实时撤权、依赖故障与恢复路径。
class OrderPaymentRetentionSettingsFinalAuthorityHttpIT {
    // 创建 JSON 编解码器。
    static final ObjectMapper JSON=new ObjectMapper();
    // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
    static final Instant NOW=Instant.now().truncatedTo(ChronoUnit.MILLIS);
    // 保存 测试登录口令、测试缓存键、配置审计目标类型、SETTINGS 接口或审计路径，供本类场景共享。
    static final String PASSWORD="SyntheticOrderRetentionFence123!",KEY="trade.pending-payment-retention",TARGET="ORDER_PAYMENT_RETENTION_SETTINGS",SETTINGS="/admin/platform/order-payment-retention-settings";
    // 验证订单待支付保留时长配置与超时释放库存的集成行为。覆盖已有 JWT 下的实时撤权、依赖故障与恢复路径。
    @TestConfiguration(proxyBeanMethods=false) static class FixedTime {
        // 提供固定 UTC 时钟，使超时订单边界与配置发布交错可重复。
        @Bean @Primary Clock retentionActorFinalAuthorityTestClock(){return Clock.fixed(NOW,ZoneOffset.UTC);}
    }
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("order_payment_retention_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(n->false).withExposedPorts(6379);
    // 注册测试依赖的动态地址及合成安全配置。
    // 参数 r：动态配置注册器或当前响应。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 使用测试 MySQL 容器的 JDBC 地址；使用测试数据库用户名；使用容器合成数据库口令。
        // 使用测试 MySQL 容器的 JDBC 地址。
        // 使用测试数据库用户名。
        // 使用容器合成数据库口令。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 使用 Redis 容器实际宿主地址；使用 Redis 映射到宿主机的端口；配置测试 Redis 认证参数。
        // 使用 Redis 容器实际宿主地址。
        // 使用 Redis 映射到宿主机的端口。
        // 配置测试 Redis 认证参数。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 使用测试专用 JWT 私钥进行签名；使用测试专用 JWT 公钥验证令牌。
        // 使用测试专用 JWT 私钥进行签名。
        // 使用测试专用 JWT 公钥验证令牌。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    @LocalServerPort int port;
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    @Autowired JdbcTemplate jdbc;
    // 从测试上下文注入测试用户密码编码器。
    @Autowired PasswordEncoder passwords;
    // 从测试上下文注入测试 JWT 签发器。
    @Autowired AccessTokenIssuer issuer;
    // 从测试上下文注入索引任务标识或任务记录。
    @Autowired OrderTimeoutJob job;
    // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
    @MockitoSpyBean JdbcOrderLifecycleRepository lifecycleRepository;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建可追加的场景结果集合。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    // 创建保留插入顺序的验收事实映射。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 创建原子故障开关。
    // 创建线程安全调用计数器。
    final AtomicBoolean holdSelection=new AtomicBoolean();final AtomicInteger selections=new AtomicInteger();
    // 创建并发信号闩以固定测试交错顺序。
    final CountDownLatch selected=new CountDownLatch(1),release=new CountDownLatch(1);
    // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
    boolean completed;

    // 将下面的方法注册为独立测试用例。
    @Test @Timeout(150)
    // 验证保留时长配置发布影响下一次扫描，当前批次使用固定截止时间且库存释放原子提交。
    void publicationControlsNextScanWithStableBatchCutoffAndAtomicInventoryRelease()throws Exception {
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        // 准备用户、角色与业务记录的合成夹具。
        seed();String admin=login(1),customer=login(2),operator=login(3),otherAdmin=login(4);
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->{Object result=inv.callRealMethod();selections.incrementAndGet();if(holdSelection.compareAndSet(true,false)){
            // 断言 (Instant)inv.getArgument(0)等于 NOW.minus(Duration.ofMinutes(5))。
            // 释放对应信号闩，让等待线程继续处理。
            // 断言 release.await(8,TimeUnit.SECONDS)为真。
            // 返回本次实际结果，供调用方继续处理和校验。
            assertThat((Instant)inv.getArgument(0)).isEqualTo(NOW.minus(Duration.ofMinutes(5)));selected.countDown();assertThat(release.await(8,TimeUnit.SECONDS)).isTrue();}return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(lifecycleRepository).findExpiredPendingOrderIds(any(),anyInt());
        // 场景 anonymous-read：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        // 场景 customer-read：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 场景 operator-publish：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("anonymous-read","GET",SETTINGS,null,null,401);call("customer-read","GET",SETTINGS,customer,null,403);call("operator-publish","POST",SETTINGS,operator,body(0,5),403);
        // 场景 signed-high-claim-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 保存 签名有效但角色声明刻意不符的测试令牌，供后续测试步骤使用。
        String forged=issuer.issue(999002,"synthetic-high-claim",List.of("PLATFORM_ADMIN")).value();call("signed-high-claim-denied","POST",SETTINGS,forged,body(0,5),403);
        // 断言 操作前数据库快照中的 effective、版本等于 30。
        // 场景 deployment-default：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 操作前数据库快照中的 effective、版本为零。
        // 断言 操作前数据库快照中的 effective、limits、orderRetentionMinutes等于 30。
        var initial=data(call("deployment-default","GET",SETTINGS,admin,null,200));assertThat(initial.path("effective").path("version").asInt()).isZero();assertThat(initial.path("effective").path("limits").path("orderRetentionMinutes").asInt()).isEqualTo(30);
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        order(1,Duration.ofMinutes(31),false);order(2,Duration.ofMinutes(29),false);order(3,Duration.ofMinutes(61),true);
        // 断言 releases()等于 1。
        // 直接调用实际超时扫描任务，验证系统关闭订单与库存释放。
        // 核对任务或业务记录状态。
        job.cancelExpiredOrders();status(1,"CANCELLED");status(2,"PENDING_PAYMENT");status(3,"PAID");assertThat(releases()).isEqualTo(1);
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        // 发起或核对配置及索引发布。
        publish(admin,0,120);order(4,Duration.ofMinutes(119),false);order(5,Duration.ofMinutes(120),false);order(6,Duration.ofMinutes(120).minusMillis(1),false);order(7,Duration.ofMinutes(121),false);
        // 断言 releases()等于 3。
        // 直接调用实际超时扫描任务，验证系统关闭订单与库存释放。
        // 核对任务或业务记录状态。
        job.cancelExpiredOrders();status(2,"PENDING_PAYMENT");status(4,"PENDING_PAYMENT");status(5,"CANCELLED");status(6,"PENDING_PAYMENT");status(7,"CANCELLED");assertThat(releases()).isEqualTo(3);
        // 断言 releases()等于 3。
        // 发起或核对配置及索引发布。
        // 核对任务或业务记录状态。
        publish(admin,1,5);status(4,"PENDING_PAYMENT");status(6,"PENDING_PAYMENT");assertThat(releases()).isEqualTo(3);
        // 断言 releases()等于 6。
        // 直接调用实际超时扫描任务，验证系统关闭订单与库存释放。
        // 逐个处理 new int[]{2,4,6})status(n,"CANCELLED")，验证每条记录或等待每个并发结果。
        // 核对任务或业务记录状态。
        job.cancelExpiredOrders();for(int n:new int[]{2,4,6})status(n,"CANCELLED");status(3,"PAID");assertThat(releases()).isEqualTo(6);
        // 断言 businessSnapshot()等于 unchanged。
        // 同时读取订单、库存与两类流水，比较失败请求前后的业务事实。
        // 直接调用实际超时扫描任务，验证系统关闭订单与库存释放。
        var unchanged=businessSnapshot();job.cancelExpiredOrders();assertThat(businessSnapshot()).usingRecursiveComparison().isEqualTo(unchanged);
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        // 设置原子状态或故障模式。
        order(8,Duration.ofMinutes(6),false);order(9,Duration.ofMinutes(6),false);holdSelection.set(true);
        // 创建场景所需线程池，支持受控并发或心跳调度。
        // 进入需要故障恢复或异常断言保护的测试步骤。
        var worker=Executors.newSingleThreadExecutor();try{
            // 断言 selected.await(8,TimeUnit.SECONDS)为真。
            // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
            var batch=worker.submit(job::cancelExpiredOrders);assertThat(selected.await(8,TimeUnit.SECONDS)).isTrue();
            // 进入需要故障恢复或异常断言保护的测试步骤。
            // 发起或核对配置及索引发布。
            // 无论断言是否成功，都释放阻塞线程。
            // 在有限超时内取得异步结果，确保并发操作实际完成。
            try{publish(admin,2,120);}finally{release.countDown();}batch.get(10,TimeUnit.SECONDS);
        // 无论断言是否成功，都释放阻塞线程并回收测试执行器。
        // 无论断言是否成功，都释放阻塞线程。
        // 请求中断测试线程池任务并关闭执行器。
        }finally{release.countDown();worker.shutdownNow();}
        // 断言 releases()等于 8。
        // 核对任务或业务记录状态。
        status(8,"CANCELLED");status(9,"CANCELLED");assertThat(releases()).isEqualTo(8);
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        // 直接调用实际超时扫描任务，验证系统关闭订单与库存释放。
        // 核对任务或业务记录状态。
        order(10,Duration.ofMinutes(6),false);job.cancelExpiredOrders();status(10,"PENDING_PAYMENT");
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        // 同时读取订单、库存与两类流水，比较失败请求前后的业务事实。
        // 从 selections 读取线程安全的当前值，保存到 beforeSelections。
        order(11,Duration.ofMinutes(121),false);var before=businessSnapshot();int beforeSelections=selections.get();
        // 更新版本化平台配置的 value_json=JSON_OBJECT('orderRetentionMinutes',0)，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('orderRetentionMinutes',0) WHERE config_key=? AND status='ACTIVE'",KEY);
        // 场景 corrupt-active-withholds-management-read：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        call("corrupt-active-withholds-management-read","GET",SETTINGS,admin,null,503);
        // 验证该故障路径被拒绝，并抛出 ApiException。
        assertThatThrownBy(job::cancelExpiredOrders).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 断言 selections的当前值为 beforeSelections。
        // 断言 businessSnapshot()等于 before。
        assertThat(selections).hasValue(beforeSelections);assertThat(businessSnapshot()).usingRecursiveComparison().isEqualTo(before);
        // 更新版本化平台配置的 value_json=JSON_OBJECT('orderRetentionMinutes',120)，构造当前测试需要的状态或故障条件。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('orderRetentionMinutes',120) WHERE config_key=? AND status='ACTIVE'",KEY);
        // 在独立数据库连接范围内执行操作，结束时自动释放连接。
        try(var one=jdbc.getDataSource().getConnection();var two=jdbc.getDataSource().getConnection()){
            // 验证该故障路径被拒绝，并抛出 RuntimeException。
            assertThatThrownBy(job::cancelExpiredOrders).isInstanceOf(RuntimeException.class);
        }
        // 断言 selections的当前值为 beforeSelections。
        // 断言 businessSnapshot()等于 before。
        assertThat(selections).hasValue(beforeSelections);assertThat(businessSnapshot()).usingRecursiveComparison().isEqualTo(before);
        // 断言 releases()等于 9。
        // 直接调用实际超时扫描任务，验证系统关闭订单与库存释放。
        // 核对任务或业务记录状态。
        job.cancelExpiredOrders();status(11,"CANCELLED");status(10,"PENDING_PAYMENT");status(3,"PAID");assertThat(releases()).isEqualTo(9);
        // 场景 unknown-query：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        call("unknown-query","GET",SETTINGS+"?key=other",admin,null,400);
        // 逐个处理 List.of(Map.of(),Map.of("confirmed",false,"expectedVersion",3,"orderRetentionMinutes",30),Map.…，验证每条记录或等待每个并发结果。
        for(Object invalid:List.of(Map.of(),Map.of("confirmed",false,"expectedVersion",3,"orderRetentionMinutes",30),Map.of("confirmed","true","expectedVersion",3,"orderRetentionMinutes",30),body(3,4),body(3,121),Map.of("confirmed",true,"expectedVersion",3,"orderRetentionMinutes",30.0),Map.of("confirmed",true,"expectedVersion",3,"orderRetentionMinutes","30"),Map.of("confirmed",true,"expectedVersion",3,"orderRetentionMinutes",30,"key","other")))call("strict-body-"+requests.size(),"POST",SETTINGS,admin,invalid,400);
        // 场景 duplicate-json：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        // 场景 trailing-json：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        raw("duplicate-json",admin,"{\"confirmed\":true,\"expectedVersion\":3,\"orderRetentionMinutes\":30,\"orderRetentionMinutes\":60}",400);raw("trailing-json",admin,"{\"confirmed\":true,\"expectedVersion\":3,\"orderRetentionMinutes\":30} {}",400);
        // 场景 stale-version：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        call("stale-version","POST",SETTINGS,admin,body(2,30),409);
        // 构造带身份、来源和 JSON 内容类型的 HTTP 请求。
        var a=http.sendAsync(build("POST",SETTINGS,admin,body(3,30)),HttpResponse.BodyHandlers.ofString());var b=http.sendAsync(build("POST",SETTINGS,otherAdmin,body(3,60)),HttpResponse.BodyHandlers.ofString());
        // 断言 HTTP 响应状态码恰好包含 200,409。
        // 在有限超时内取得异步结果，确保并发操作实际完成。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        var ra=a.get(8,TimeUnit.SECONDS);var rb=b.get(8,TimeUnit.SECONDS);requests.add(Map.of("case","concurrent-publication-a","status",ra.statusCode()));requests.add(Map.of("case","concurrent-publication-b","status",rb.statusCode()));assertThat(List.of(ra.statusCode(),rb.statusCode())).containsExactlyInAnyOrder(200,409);
        // 断言 governanceSnapshot()等于 governance。
        // 读取配置版本与审计快照，验证配置发布及回滚的一致性。
        // 更新synthetic_retention_fault 表的 enabled=1，构造当前测试需要的状态或故障条件。
        // 场景 audit-rejection-full-rollback：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        // 更新synthetic_retention_fault 表的 enabled=0，构造当前测试需要的状态或故障条件。
        var governance=governanceSnapshot();jdbc.update("UPDATE synthetic_retention_fault SET enabled=1 WHERE id=1");call("audit-rejection-full-rollback","POST",SETTINGS,admin,body(4,15),503);assertThat(governanceSnapshot()).usingRecursiveComparison().isEqualTo(governance);jdbc.update("UPDATE synthetic_retention_fault SET enabled=0 WHERE id=1");
        // 断言 用户角色关联数据库记录等于 1。
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 999001)).isEqualTo(1);
        // 场景 same-jwt-actor-role-revoked-read：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
        // 场景 same-jwt-actor-role-revoked-read：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 场景 same-jwt-actor-role-revoked-publish：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        try{call("same-jwt-actor-role-revoked-read","GET",SETTINGS,admin,null,403);call("same-jwt-actor-role-revoked-publish","POST",SETTINGS,admin,body(4,15),403);}finally{jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 999001);}
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for(int expected=4;expected<24;expected++)publish(admin,expected,5+expected%116);
        // 断言 当前场景最后一条任务记录中的 history等于 20。
        // 场景 bounded-history-final：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 断言 当前场景最后一条任务记录中的 history、版本等于 24。
        // 断言 当前场景最后一条任务记录中的 history、版本等于 5。
        var last=data(call("bounded-history-final","GET",SETTINGS,admin,null,200));assertThat(last.path("history").size()).isEqualTo(20);assertThat(last.path("history").get(0).path("version").asInt()).isEqualTo(24);assertThat(last.path("history").get(19).path("version").asInt()).isEqualTo(5);
        // 断言 版本化平台配置记录数等于 24。
        // 断言 操作审计记录数等于 24。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY)).isEqualTo(24);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type=?",Integer.class,TARGET)).isEqualTo(24);
        // 断言 库存的 reserved_qty 查询值等于 4。
        assertThat(jdbc.queryForObject("SELECT reserved_qty FROM mall_inventory WHERE id=999105",Integer.class)).isEqualTo(4);
        // 断言 订单状态流水记录数等于 9。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE actor_type='SYSTEM' AND actor_user_id IS NULL AND reason='Payment timeout'",Integer.class)).isEqualTo(9);
        // 断言 库存流水记录数等于 9。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type='RELEASE' AND actor_user_id IS NULL",Integer.class)).isEqualTo(9);
        // 断言 businessSnapshot()等于 done。
        // 同时读取订单、库存与两类流水，比较失败请求前后的业务事实。
        // 直接调用实际超时扫描任务，验证系统关闭订单与库存释放。
        var done=businessSnapshot();job.cancelExpiredOrders();assertThat(businessSnapshot()).usingRecursiveComparison().isEqualTo(done);
        // 记录fixtureOrders、cancelledOrders、paidOrdersPreserved、pendingOrdersPreserved，供最终验收证据核对。
        // 记录fixtureOrders，供最终验收证据核对。
        // 记录cancelledOrders，供最终验收证据核对。
        // 记录paidOrdersPreserved，供最终验收证据核对。
        // 记录pendingOrdersPreserved，供最终验收证据核对。
        // 记录releaseRows，供最终验收证据核对。
        // 记录reservedQuantity，供最终验收证据核对。
        // 记录versions，供最终验收证据核对。
        // 记录auditRows，供最终验收证据核对。
        // 记录history，供最终验收证据核对。
        // 记录exactBoundaryCancelled，供最终验收证据核对。
        // 记录oneMillisecondInsideBoundaryPreservedBeforeShortening，供最终验收证据核对。
        // 记录inflightBatchRetainsCapturedCutoff，供最终验收证据核对。
        // 记录publicationAloneAddsCancellations，供最终验收证据核对。
        // 记录invalidConfigOrDatabaseOutageAddsOrderSelections，供最终验收证据核对。
        // 记录modelHttp，供最终验收证据核对。
        // 仅在前面的业务断言全部通过后，将场景标记为完成。
        facts.put("fixtureOrders",11);facts.put("cancelledOrders",9);facts.put("paidOrdersPreserved",1);facts.put("pendingOrdersPreserved",1);facts.put("releaseRows",9);facts.put("reservedQuantity",4);facts.put("versions",24);facts.put("auditRows",24);facts.put("history",20);facts.put("exactBoundaryCancelled",true);facts.put("oneMillisecondInsideBoundaryPreservedBeforeShortening",true);facts.put("inflightBatchRetainsCapturedCutoff",true);facts.put("publicationAloneAddsCancellations",0);facts.put("invalidConfigOrDatabaseOutageAddsOrderSelections",0);facts.put("modelHttp",0);completed=true;
    }
    // 按固定时刻与账期年龄插入待支付或已支付订单，并准备库存预留。
    // 参数 n：固定主键段中的夹具序号；age：订单相对固定时钟的账龄；paid：是否构造已支付订单。
    void order(int n,Duration age,boolean paid){long id=999200+n;
        // 向订单写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_order(id,order_no,user_id,status,subtotal,payable_amount,paid_amount,idempotency_key,request_hash,preview_token_hash,source,paid_at,created_at) VALUES (?,?,999002,?,100,100,?,?,UNHEX(SHA2(?,256)),UNHEX(SHA2(?,256)),'WEB',?,?)",id,"RETENTION-O-"+n,paid?"PAID":"PENDING_PAYMENT",paid?100:0,"retention-"+n,"request-"+n,"preview-"+n,paid?Timestamp.from(NOW.minusSeconds(60)):null,Timestamp.from(NOW.minus(age)));
        // 更新库存的 reserved_qty=reserved_qty+2，构造当前测试需要的状态或故障条件。
        // 读取库存的实际数据库事实，作为接口返回值之外的核对依据。
        int before=jdbc.queryForObject("SELECT reserved_qty FROM mall_inventory WHERE id=999105",Integer.class);jdbc.update("UPDATE mall_inventory SET reserved_qty=reserved_qty+2 WHERE id=999105");
        // 向库存流水写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_inventory_log(id,warehouse_id,sku_id,order_id,biz_type,idempotency_key,delta_on_hand,delta_reserved,before_on_hand,after_on_hand,before_reserved,after_reserved,reason,actor_user_id,trace_id) VALUES (?,999103,999104,?,'RESERVE',?,0,2,100,100,?,?,'Synthetic retention reservation',999002,'01J00000000000000000000000')",999300+n,id,"retention-reserve-"+n,before,before+2);
    }
    // 读取或断言业务状态，验证操作的实际流转。
    // 参数 n：固定主键段中的夹具序号；value：本次设置或核对的目标值。
    void status(int n,String value){assertThat(jdbc.queryForObject("SELECT status FROM mall_order WHERE id=?",String.class,999200+n)).isEqualTo(value);}
    // 统计库存释放流水，验证超时或取消不会重复释放。
    int releases(){return jdbc.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type='RELEASE'",Integer.class);}
    // 同时读取订单、库存与两类流水，比较失败请求前后的业务事实。
    Object businessSnapshot(){return Map.of("orders",jdbc.queryForList("SELECT * FROM mall_order ORDER BY id"),"inventory",jdbc.queryForList("SELECT * FROM mall_inventory ORDER BY id"),"logs",jdbc.queryForList("SELECT * FROM mall_inventory_log ORDER BY id"),"status",jdbc.queryForList("SELECT * FROM mall_order_status_log ORDER BY id"));}
    // 读取配置版本与审计快照，验证配置发布及回滚的一致性。
    Object governanceSnapshot(){return Map.of("versions",jdbc.queryForList("SELECT * FROM sys_config WHERE config_key=? ORDER BY version_no",KEY),"audits",jdbc.queryForList("SELECT * FROM sys_audit_log WHERE target_type=? ORDER BY id",TARGET));}
    // 构造含显式确认、预期配置版本和订单保留分钟数的发布请求。
    // 参数 version：预期业务版本或配置版本；minutes：配置的订单保留分钟数。
    Map<String,Object> body(int version,int minutes){return Map.of("confirmed",true,"expectedVersion",version,"orderRetentionMinutes",minutes);}
    // 通过显式发布入口推进配置或索引发布，并核对响应。
    // 参数 admin：管理员访问令牌；version：预期业务版本或配置版本；minutes：配置的订单保留分钟数。
    // 场景 publish-v：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
    // 断言 data(response)中的 版本等于 version+1。
    // 读取操作审计的实际数据库事实，作为接口返回值之外的核对依据。
    // 断言 actor_user_id 字段值等于 "999001"。
    // 断言 trace_id 字段值等于 JSON.readTree(response.body()。
    void publish(String admin,int version,int minutes)throws Exception{var response=call("publish-v"+(version+1),"POST",SETTINGS,admin,body(version,minutes),200);assertThat(data(response).path("version").asInt()).isEqualTo(version+1);var audit=jdbc.queryForMap("SELECT actor_user_id,trace_id FROM sys_audit_log WHERE target_type=? ORDER BY created_at DESC,id DESC LIMIT 1",TARGET);assertThat(audit.get("actor_user_id").toString()).isEqualTo("999001");assertThat(audit.get("trace_id")).isEqualTo(JSON.readTree(response.body()).path("traceId").asText());}
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    // 参数 n：固定主键段中的夹具序号。
    String login(int n)throws Exception{return data(call("login-"+n,"POST","/auth/login",null,Map.of("account","retention_settings_"+n,"password",PASSWORD),200)).path("accessToken").asText();}
    // 解析统一响应包并返回 data 业务节点。
    // 参数 r：动态配置注册器或当前响应。
    JsonNode data(HttpResponse<String> r)throws Exception{return JSON.readTree(r.body()).path("data");}
    // 构造带身份、来源和 JSON 内容类型的 HTTP 请求。
    // 参数 method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文。
    // 设置测试浏览器来源，覆盖真实 CORS 或写请求来源校验。
    // 仅在提供身份令牌时添加 Bearer 认证头。
    // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
    // 返回b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofSt…，供场景后续操作或断言复用。
    HttpRequest build(String method,String path,String token,Object body)throws Exception{var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(15)).header("Origin","http://localhost:5173");if(token!=null)b.header("Authorization","Bearer "+token);if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build();}
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；expected：预期 HTTP 状态码。
    // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
    // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
    // 断言 HTTP 响应状态码等于 expected。
    // 仅对成功或受理响应继续核对缓存策略和业务内容。
    // 返回r，供场景后续操作或断言复用。
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int expected)throws Exception{var r=http.send(build(method,path,token,body),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",r.statusCode()));assertThat(r.statusCode()).as(name).isEqualTo(expected);if(expected==200)assertThat(r.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return r;}
    // 原样发送 JSON 文本，以覆盖格式错误、额外字段等输入边界。
    // 参数 name：验收步骤名称；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；expected：预期 HTTP 状态码。
    // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
    // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
    // 断言 HTTP 响应状态码等于 expected。
    void raw(String name,String token,String body,int expected)throws Exception{var r=http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+SETTINGS)).header("Origin","http://localhost:5173").header("Authorization","Bearer "+token).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",r.statusCode()));assertThat(r.statusCode()).as(name).isEqualTo(expected);}
    // 写入当前场景的合成用户、角色与业务记录，为请求和 SQL 断言建立前置状态。
    void seed(){
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
        for(int n=1;n<=4;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic retention','ACTIVE')",999000+n,"retention_settings_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",999000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PLATFORM_ADMIN").get(n-1));}
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        // 向商品写入合成前置记录，固定后续接口与事务断言的起点。
        // 向SKU写入合成前置记录，固定后续接口与事务断言的起点。
        // 向仓库写入合成前置记录，固定后续接口与事务断言的起点。
        // 向库存写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_category(id,category_code,name,level,path,status) VALUES (999101,'RETENTION-CAT','Synthetic retention',1,'/999101/','ENABLED')");jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,created_by,updated_by) VALUES (999102,'RETENTION-P',999101,'Synthetic retention','ON_SALE',999001,999001)");jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (999104,999102,'RETENTION-S',JSON_OBJECT(),UNHEX(SHA2('{}',256)),100,'ENABLED')");jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (999103,'RETENTION-W','Synthetic retention','ENABLED')");jdbc.update("INSERT INTO mall_inventory(id,warehouse_id,sku_id,on_hand_qty,reserved_qty) VALUES (999105,999103,999104,100,0)");
        // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
        // 执行当前场景的数据库语句，建立或核对持久化前置状态。
        // 向synthetic_retention_fault 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.execute("CREATE TABLE synthetic_retention_fault(id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_retention_fault VALUES (1,0)");jdbc.execute("CREATE TRIGGER synthetic_retention_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='ORDER_PAYMENT_RETENTION_SETTINGS' AND (SELECT enabled FROM synthetic_retention_fault WHERE id=1)=1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic retention audit rejected'; END IF; END");
    }
    // 归档当前场景的请求与业务证据。
    // 释放对应信号闩，让等待线程继续处理。
    // 确定当前场景的验收证据或合成资源文件路径。
    // 创建本次验收证据的父目录，供结果写出。
    // 将请求与业务事实以可读 JSON 归档到测试输出目录。
    @AfterEach void archive()throws Exception{release.countDown();var out=Path.of("target/gates/order-payment-retention-settings-actor-final-authority-http.json");Files.createDirectories(out.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Real current-RBAC/governance HTTP and actual OrderTimeoutJob/MySQL row locks/inventory release. Fixed clock; explicit order/reservation fixtures. Repository spy delegates real SQL and only holds a batch after selection.","limitations","Scheduler method invoked directly with automatic initial delay held. New scenario does not create orders through checkout or prove wall-clock scheduling/multi-instance/capacity/UI; existing lifecycle/shopping regressions are separate. No external provider or production DB."));}
}
