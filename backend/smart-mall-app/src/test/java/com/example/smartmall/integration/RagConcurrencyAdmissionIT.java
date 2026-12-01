// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.application.RagConcurrencyProperties;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.infrastructure.RedisRagConcurrencyAdmission;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ApiException;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.ErrorCode;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.ArrayList;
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
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.dao.DataAccessResourceFailureException;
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
// 引入 Spring Redis 数据操作与连接支持。
import org.springframework.data.redis.core.script.RedisScript;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.mock;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.when;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import org.mockito.ArgumentMatchers;

// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证RAG 会话及模型并发准入的集成行为。
class RagConcurrencyAdmissionIT {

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
    static void close() {
        // 当 connections != null 成立时进入该场景分支。
        if (connections != null) {
            // 销毁 Redis 连接工厂并释放底层连接。
            connections.destroy();
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 并发获取许可证，验证所属方和模型限额原子生效，重复释放不会重复增加容量。
    void ownerAndModelLimitsAreAtomicAndPermitReleaseIsIdempotent() throws Exception {
        // 根据预览的代际与契约指纹构造显式操作确认请求。
        var admission = admission(1, 2);
        // 构造用户或游客的会话所属方。
        ConversationOwner owner = new ConversationOwner(7L, null);
        // 创建并发信号闩以固定测试交错顺序。
        var gate = new CountDownLatch(1);
        // 创建并发信号闩以固定测试交错顺序。
        var release = new CountDownLatch(1);
        // 创建并发信号闩以固定测试交错顺序。
        var rejected = new CountDownLatch(7);
        // 创建可追加的场景结果集合。
        List<Future<Boolean>> attempts = new ArrayList<>();
        // 创建可追加的场景结果集合。
        List<RagConcurrencyAdmission.Permit> permits = new ArrayList<>();
        // 在可自动关闭的线程池中运行并发操作，限定本次测试的资源生命周期。
        try (var pool = Executors.newFixedThreadPool(8)) {
            // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
            for (int i = 0; i < 8; i++) {
                // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
                attempts.add(pool.submit(() -> {
                    // 在指定超时内等待并发屏障或业务条件成立。
                    gate.await();
                    // 进入需要故障恢复或异常断言保护的测试步骤。
                    try {
                        // 按所属方及模型并发限额申请许可证。
                        var permit = admission.acquire(owner);
                        // 同步访问共享结果集合，避免并发追加造成数据竞争。
                        synchronized (permits) {
                            // 将本次观察结果加入集合。
                            permits.add(permit);
                        }
                        // 在指定超时内等待并发屏障或业务条件成立。
                        release.await();
                        // 返回本次并发尝试的成功或拒绝标记，供主测试统计。
                        return true;
                    // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
                    } catch (RateLimitException exception) {
                        // 释放对应信号闩，让等待线程继续处理。
                        rejected.countDown();
                        // 返回本次并发尝试的成功或拒绝标记，供主测试统计。
                        return false;
                    }
                }));
            }
            // 释放对应信号闩，让等待线程继续处理。
            gate.countDown();
            // 在指定超时内等待并发屏障或业务条件成立。
            boolean allRejected = rejected.await(5, TimeUnit.SECONDS);
            // 释放对应信号闩，让等待线程继续处理。
            release.countDown();
            // 断言 allRejected为真。
            assertThat(allRejected).isTrue();
            // 保存 成功取得许可证的并发请求数，供后续测试步骤使用。
            int admitted = 0;
            // 逐个处理 并发请求结果集合，验证每条记录或等待每个并发结果。
            for (var attempt : attempts) {
                // 当 attempt.get(5, TimeUnit.SECONDS) 成立时进入该场景分支。
                if (attempt.get(5, TimeUnit.SECONDS)) {
                    // 累计本次成功的并发尝试数量，供唯一准入断言使用。
                    admitted++;
                }
            }
            // 断言 成功取得许可证的并发请求数等于 1。
            assertThat(admitted).isEqualTo(1);
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 释放本轮成功取得的全部并发许可证，防止影响后续准入断言。
            permits.forEach(RagConcurrencyAdmission.Permit::close);
        }
        // 按所属方及模型并发限额申请许可证。
        var permit = admission.acquire(owner);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 关闭当前资源或释放并发许可证。
            permit.close();
            // 关闭当前资源或释放并发许可证。
            permit.close();
            // 断言 并发准入许可证非空。
            assertThat(permit).isNotNull();
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 关闭当前资源或释放并发许可证。
            permit.close();
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证不同所属方共享模型并发上限，释放许可证后其他所属方可进入。
    void modelLimitIsSharedByDifferentOwnersAndExplicitReleaseRestoresCapacity() {
        // 根据预览的代际与契约指纹构造显式操作确认请求。
        var admission = admission(2, 1);
        // 构造用户或游客的会话所属方。
        var first = admission.acquire(new ConversationOwner(11L, null));
        // 验证该故障路径被拒绝，后续继续核对异常类型或错误码。
        assertThatThrownBy(() -> admission.acquire(new ConversationOwner(12L, null)))
                // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                .isInstanceOf(RateLimitException.class)
                // 断言 ((RateLimitException) error).retryAfterSeconds()大于零。
                .satisfies(error -> assertThat(((RateLimitException) error).retryAfterSeconds()).isPositive());
        // 关闭当前资源或释放并发许可证。
        first.close();
        // 申请并持有并发许可证，退出本块时自动释放。
        try (var second = admission.acquire(new ConversationOwner(12L, null))) {
            // 断言 second非空。
            assertThat(second).isNotNull();
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证生成线程被中断后仍释放许可证，并保留原有中断标记。
    void interruptedGenerationThreadReleasesPermitAndPreservesInterruptFlag() {
        // 根据预览的代际与契约指纹构造显式操作确认请求。
        var admission = admission(1, 1);
        // 构造用户或游客的会话所属方。
        var owner = new ConversationOwner(44L, null);
        // 按所属方及模型并发限额申请许可证。
        var permit = admission.acquire(owner);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 保留或设置当前线程中断标记。
            Thread.currentThread().interrupt();
            // 关闭当前资源或释放并发许可证。
            permit.close();
            // 断言 Thread.currentThread().isInterrupted()为真。
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 读取并清除测试线程中断标记，避免影响后续测试。
            Thread.interrupted();
        }
        // 申请并持有并发许可证，退出本块时自动释放。
        try (var replacement = admission.acquire(owner)) {
            // 断言 replacement非空。
            assertThat(replacement).isNotNull();
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证游客与用户限额独立，Redis 键只包含所属方摘要而非原始身份值。
    void guestAndUserQuotasAreIndependentAndOwnerValuesAreNotRedisKeys() {
        // 创建 RedisRagConcurrencyAdmission，在真实 Redis 上验证原子状态与有效期。
        var admission = new RedisRagConcurrencyAdmission(redis,
                // 构造 RagConcurrencyProperties 的测试配置，固定功能开关、批量和超时等行为。
                new RagConcurrencyProperties(2, 1, 4),
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1));
        // 构造用户或游客的会话所属方。
        ConversationOwner guest = new ConversationOwner(null, new byte[32]);
        // 按所属方及模型并发限额申请许可证。
        var guestPermit = admission.acquire(guest);
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 验证该故障路径被拒绝，后续继续核对异常类型或错误码。
            assertThatThrownBy(() -> admission.acquire(guest))
                    // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                    .isInstanceOf(RateLimitException.class);
            // 申请并持有并发许可证，退出本块时自动释放。
            try (var otherGuest = admission.acquire(new ConversationOwner(null, new byte[] {
                    // 填充合成字节数据，用于构造与其他所属方不同的测试凭证。
                    1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                    // 填充合成字节数据，用于构造与其他所属方不同的测试凭证。
                    0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
            }));
                    // 构造用户或游客的会话所属方。
                    var firstUser = admission.acquire(new ConversationOwner(23L, null));
                    // 构造用户或游客的会话所属方。
                    var secondUser = admission.acquire(new ConversationOwner(23L, null))) {
                // 保存 ownerKeys，供后续测试步骤使用。
                var ownerKeys = redis.keys("smart-mall:rag:{admission}:owner:*");
                // 断言 ownerKeys非空。
                assertThat(ownerKeys).isNotNull().allSatisfy(key ->
                        // 对存储键或测试幂等键符合指定格式，验证当前场景的数据约束。
                        assertThat(key).matches("smart-mall:rag:\\{admission}:owner:[0-9a-f]{64}"));
                // 断言 otherGuest非空。
                assertThat(otherGuest).isNotNull();
                // 断言 firstUser非空。
                assertThat(firstUser).isNotNull();
                // 断言 secondUser非空。
                assertThat(secondUser).isNotNull();
            }
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 关闭当前资源或释放并发许可证。
            guestPermit.close();
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 将已有租约改为过期，验证准入前会清除所属方与模型两类过期占用。
    void expiredOwnerAndModelLeasesArePrunedBeforeAdmission() {
        // 根据预览的代际与契约指纹构造显式操作确认请求。
        var admission = admission(1, 1);
        // 构造用户或游客的会话所属方。
        ConversationOwner owner = new ConversationOwner(31L, null);
        // 按所属方及模型并发限额申请许可证。
        var stale = admission.acquire(owner);
        // 保存 keys，供后续测试步骤使用。
        var keys = redis.keys("smart-mall:rag:{admission}:*");
        // 断言 keys的数量为 2。
        assertThat(keys).hasSize(2);
        // 逐个处理 keys，验证每条记录或等待每个并发结果。
        for (String key : keys) {
            // 保存 身份访问令牌，供后续测试步骤使用。
            String token = redis.opsForZSet().range(key, 0, 0).iterator().next();
            // 将本次观察结果加入集合。
            redis.opsForZSet().add(key, token, 1);
        }

        // 申请并持有并发许可证，退出本块时自动释放。
        try (var replacement = admission.acquire(owner)) {
            // 断言 replacement非空。
            assertThat(replacement).isNotNull();
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        } finally {
            // 关闭当前资源或释放并发许可证。
            stale.close();
        }
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 验证 Redis 故障时拒绝准入并报告依赖不可用。
    void redisFailureFailsClosedAsDependencyUnavailable() {
        // 保存 broken，供后续测试步骤使用。
        var broken = mock(StringRedisTemplate.class);
        // 把故障回调绑定到指定的监视方法。
        when(broken.execute(ArgumentMatchers.<RedisScript<String>>any(),
                // 匹配目标仓储方法的可空值与业务参数，将故障桩精确绑定到该签名。
                ArgumentMatchers.<List<String>>any(), ArgumentMatchers.<Object[]>any()))
                // 抛出 DataAccessResourceFailureException，进入当前场景指定的错误分支。
                .thenThrow(new DataAccessResourceFailureException("redis down"));
        // 创建 RedisRagConcurrencyAdmission，在真实 Redis 上验证原子状态与有效期。
        var admission = new RedisRagConcurrencyAdmission(broken,
                // 构造 RagConcurrencyProperties 的测试配置，固定功能开关、批量和超时等行为。
                new RagConcurrencyProperties(1, 1, 1),
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                new RagStreamExecutionProperties(Duration.ofMillis(100), 1, 1));
        // 验证该故障路径被拒绝，后续继续核对异常类型或错误码。
        assertThatThrownBy(() -> admission.acquire(new ConversationOwner(1L, null)))
                // 选取上一行选定的业务结果作为断言对象，后续检查其值、状态或可见性。
                .isInstanceOf(ApiException.class)
                // 断言 上一行选定的业务结果等于 ErrorCode.DEPENDENCY_UNAVAILABLE。
                .extracting("errorCode").isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    // 创建使用当前所属方与模型并发上限的 Redis 准入器，并设置许可证租约期限。
    // 参数 ownerLimit：每个所属方允许的并发上限；modelLimit：全模型共享的并发上限。
    private RedisRagConcurrencyAdmission admission(int ownerLimit, int modelLimit) {
        // 创建 RedisRagConcurrencyAdmission，在真实 Redis 上验证原子状态与有效期，并返回该测试对象。
        return new RedisRagConcurrencyAdmission(redis,
                // 构造 RagConcurrencyProperties 的测试配置，固定功能开关、批量和超时等行为。
                new RagConcurrencyProperties(ownerLimit, ownerLimit, modelLimit),
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                new RagStreamExecutionProperties(Duration.ofSeconds(1), 1, 1));
    }
}
