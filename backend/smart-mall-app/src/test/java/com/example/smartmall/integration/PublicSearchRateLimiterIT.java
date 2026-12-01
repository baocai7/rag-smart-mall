// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.mock;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.when;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 引入 Spring 模拟 Servlet 请求验证支持。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 com.example.smartmall.auth.application.ClientAddressFingerprintService，用于本场景的依赖装配。
import com.example.smartmall.auth.application.ClientAddressFingerprintService;
// 引入文件及基础设施端口相关类型，供当前集成场景装配与验证。
import com.example.smartmall.auth.infrastructure.HmacSha256ValueHasher;
// 引入商品目录与媒体业务相关类型，供当前集成场景装配与验证。
import com.example.smartmall.catalog.application.PublicProductCardQueryService;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.api.PublicProductSearchController;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.HybridProductSearchService;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.PublicProductSearchService;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.ProductSearchPage;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.PublicProductSearchTelemetryRecorder;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.PublicProductSearchProperties;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.RedisPublicSearchRateLimiter;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 Java 测试字节流与本地响应处理工具。
import java.nio.charset.StandardCharsets;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.ArrayList;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.Base64;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.List;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.CountDownLatch;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.Executors;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.Future;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.TimeUnit;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.AfterAll;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.BeforeAll;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Test;
// 引入 Spring Redis 数据操作与连接支持。
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
// 引入 Spring Redis 数据操作与连接支持。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Spring 模拟 Servlet 请求验证支持。
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证公开搜索限流的集成行为。
class PublicSearchRateLimiterIT {
    // 让 Testcontainers 管理下面的测试依赖。
    @Container
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine")
            // 将容器服务端口映射到宿主随机端口。
            .withExposedPorts(6379);
    // 保存 Redis 连接工厂，供本类场景共享。
    private static LettuceConnectionFactory connections;
    // 保存 Redis 操作模板，供本类场景共享。
    private static StringRedisTemplate redis;
    // 组合地址识别与 HMAC 摘要，生成限流使用的匿名客户端指纹。
    private static final ClientAddressFingerprintService FINGERPRINTS = new ClientAddressFingerprintService(
            // 使用合成 HMAC 密钥计算单向摘要，避免把原始身份或地址放入缓存键。
            new HmacSha256ValueHasher(Base64.getEncoder().encodeToString(
                    // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
                    "public-search-it-only-hmac-key-32".getBytes(StandardCharsets.UTF_8))));

    // 在本类所有用例前初始化共享依赖。
    @BeforeAll
    // 创建到测试 Redis 的连接工厂与字符串操作模板。
    static void connect() {
        // 创建到真实测试 Redis 的连接工厂。
        connections = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        // 初始化客户端组件所需的连接与序列化配置。
        connections.afterPropertiesSet();
        // 创建用于验证缓存、租约和回放的 Redis 操作模板。
        redis = new StringRedisTemplate(connections);
        // 初始化客户端组件所需的连接与序列化配置。
        redis.afterPropertiesSet();
    }

    // 在本类全部用例后释放共享资源。
    @AfterAll
    // 释放测试创建的连接、传输层或线程资源。
    static void close() { if (connections != null) { connections.destroy(); } }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 并发调用限流器，验证恰好放行窗口限额，Redis 使用带过期时间的 HMAC 键。
    void concurrentRequestsAdmitExactlyTheLimitWithExpiringHmacKey() throws Exception {
        // 构造指定窗口上限的 Redis 搜索限流器，用真实原子脚本验证并发限额。
        var limiter = limiter(5);
        // 创建并发信号闩以固定测试交错顺序。
        var gate = new CountDownLatch(1);
        // 创建可追加的场景结果集合。
        List<Future<Boolean>> attempts = new ArrayList<>();
        // 在可自动关闭的线程池中运行并发操作，限定本次测试的资源生命周期。
        try (var pool = Executors.newFixedThreadPool(12)) {
            // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
            for (int i = 0; i < 24; i++) {
                // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
                attempts.add(pool.submit(() -> {
                    // 在指定超时内等待并发屏障或业务条件成立。
                    gate.await();
                    // 调用实际限流检查，验证窗口容量与故障时的拒绝策略。
                    // 返回本次并发尝试的成功或拒绝标记，供主测试统计。
                    try { limiter.checkAllowed("203.0.113.10"); return true; }
                    // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
                    catch (RateLimitException exception) { return false; }
                }));
            }
            // 释放对应信号闩，让等待线程继续处理。
            gate.countDown();
            // 保存 成功取得许可证的并发请求数，供后续测试步骤使用。
            int admitted = 0;
            // 逐个处理 attempts) { if (attempt.get(5, TimeUnit.SECONDS)) { admitted++; } }，验证每条记录或等待每个并发结果。
            for (var attempt : attempts) { if (attempt.get(5, TimeUnit.SECONDS)) { admitted++; } }
            // 断言 成功取得许可证的并发请求数等于 5。
            assertThat(admitted).isEqualTo(5);
        }
        // 生成当前夹具的对象存储键。
        var key = key("203.0.113.10");
        // 断言 存储键或测试幂等键不泄露或不包含 "203.0.113.10"。
        assertThat(key).doesNotContain("203.0.113.10");
        // 断言 redis.opsForValue().get(key)等于 "5"。
        assertThat(redis.opsForValue().get(key)).isEqualTo("5");
        // 断言 redis.getExpire(key, TimeUnit.MILLISECONDS)位于范围 1L, 30_000L。
        assertThat(redis.getExpire(key, TimeUnit.MILLISECONDS)).isBetween(1L, 30_000L);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证过期窗口恢复容量，缺失 TTL 的异常键不会造成永久封禁。
    void expiredWindowAndMissingExpiryDoNotCreatePermanentBan() throws Exception {
        // 构造指定窗口上限的 Redis 搜索限流器，用真实原子脚本验证并发限额。
        var limiter = limiter(1);
        // 保存 address，供后续测试步骤使用。
        String address = "203.0.113.11";
        // 调用实际限流检查，验证窗口容量与故障时的拒绝策略。
        limiter.checkAllowed(address);
        // 调用实际限流检查，验证窗口容量与故障时的拒绝策略。
        assertThatThrownBy(() -> limiter.checkAllowed(address)).isInstanceOf(RateLimitException.class);
        // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
        redis.expire(key(address), Duration.ofMillis(1));
        // 短暂让出执行时间，避免状态轮询持续占用 CPU。
        Thread.sleep(20);
        // 调用实际限流检查，验证窗口容量与故障时的拒绝策略。
        limiter.checkAllowed(address);
        // 主动移除测试键的 TTL，验证异常无过期键不会形成永久封禁。
        redis.persist(key(address));
        // 调用实际限流检查，验证窗口容量与故障时的拒绝策略。
        limiter.checkAllowed(address); // Repair an existing key without expiry.
        // 断言 redis.getExpire(key(address), TimeUnit.MILLISECONDS)位于范围 1L, 30_000L。
        assertThat(redis.getExpire(key(address), TimeUnit.MILLISECONDS)).isBetween(1L, 30_000L);
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证伪造转发头不能绕过 HTTP 限流，而不同真实远端地址使用独立窗口。
    void changingForwardedHeadersCannotBypassHttpLimitButDifferentRemoteAddressCan() throws Exception {
        // 保存 retrieval，供后续测试步骤使用。
        var retrieval = mock(HybridProductSearchService.class);
        // 保存 contracts，供后续测试步骤使用。
        var contracts = mock(ProductSearchIndexProvisioner.class);
        // 保存 目录补全后的公开商品卡片集合，供后续测试步骤使用。
        var cards = mock(PublicProductCardQueryService.class);
        // 固定物理索引名、代际、向量维度与契约要求，避免跨代际误写。
        when(contracts.configuredContract()).thenReturn(new ProductSearchIndexContract("rate-it", 1, 2));
        // 构造指定模式、命中和分页信息的搜索结果，验证卡片补全行为。
        when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(List.of(), 0, true, 1, 20));
        // 组合 ES 检索、目录补全与限流，验证公开搜索的筛选和降级。
        var service = new PublicProductSearchService(retrieval, contracts, cards,
                // 构造 PublicProductSearchProperties 的测试配置，固定功能开关、批量和超时等行为。
                new PublicProductSearchProperties(false), limiter(2), mock(PublicProductSearchTelemetryRecorder.class));
        // 直接装配公开搜索控制器，验证非法参数在调用依赖前被拒绝。
        var mvc = MockMvcBuilders.standaloneSetup(new PublicProductSearchController(service)).build();
        // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
        for (int attempt = 0; attempt < 2; attempt++) {
            // 场景 /api/v1/search/products：发送该步骤的真实业务请求并保留响应供后续核对。
            mvc.perform(get("/api/v1/search/products").param("q", "耳机")
                            .with(request -> { request.setRemoteAddr("203.0.113.12"); return request; })
                            // 补充当前 HTTP 请求所需的协议头。
                            .header("X-Forwarded-For", "198.51.100." + attempt))
                    // 核对当前 HTTP 状态与用例期望一致。
                    .andExpect(status().isOk());
        }
        // 场景 /api/v1/search/products：发送该步骤的真实业务请求并保留响应供后续核对。
        var rejected = mvc.perform(get("/api/v1/search/products").param("q", "耳机")
                        .with(request -> { request.setRemoteAddr("203.0.113.12"); return request; })
                        // 补充当前 HTTP 请求所需的协议头。
                        .header("X-Forwarded-For", "198.51.100.99"))
                // 核对响应 JSON 字段 $.code 的值为 "ERR-008"。
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("ERR-008"))
                // 核对响应头中的重放标记、重定向位置、缓存策略或重试时间。
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        // 断言 Long.parseLong(rejected.getResponse().getHeader("Retry-After"))位于范围 1L, 30L。
        assertThat(Long.parseLong(rejected.getResponse().getHeader("Retry-After"))).isBetween(1L, 30L);
        // 场景 /api/v1/search/products：发送该步骤的真实业务请求并保留响应供后续核对。
        mvc.perform(get("/api/v1/search/products").param("q", "耳机")
                        .with(request -> { request.setRemoteAddr("203.0.113.13"); return request; }))
                // 核对当前 HTTP 状态与用例期望一致。
                .andExpect(status().isOk());
    }

    // 构造指定窗口上限的 Redis 搜索限流器，用真实原子脚本验证并发限额。
    // 参数 maximum：测试限流窗口上限。
    private RedisPublicSearchRateLimiter limiter(int maximum) {
        // 创建 RedisPublicSearchRateLimiter，在真实 Redis 上验证原子状态与有效期，并返回该测试对象。
        return new RedisPublicSearchRateLimiter(redis,
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                new PublicProductSearchProperties(false, maximum, Duration.ofSeconds(30)), FINGERPRINTS);
    }

    // 生成当前夹具的对象存储键。
    // 参数 address：本场景传入的 String 类型参数。
    private String key(String address) {
        // 返回"smart-mall:rate:public-search:" + FINGERPRINTS.forPublicSearch(address)，供场景后续操作或断言复用。
        return "smart-mall:rate:public-search:" + FINGERPRINTS.forPublicSearch(address);
    }
}
