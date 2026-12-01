package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 使用 Mockito 参数匹配和探针 API，控制目标边界的故障时机。
import static org.mockito.Mockito.*;

// 引入当前业务模块的领域或应用类型，供本集成场景使用。
import com.example.smartmall.bootstrap.model.*;
// 引入共享模型和错误的领域或应用类型，供本集成场景使用。
import com.example.smartmall.shared.error.*;
// 引入Kind，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudget.Kind;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;
// 引入 DataAccessResourceFailureException，为本场景提供所需的运行或测试能力。
import org.springframework.dao.DataAccessResourceFailureException;
// 创建指向测试 Redis 的连接。
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
// 操作真实 Redis，检查缓存、配额、状态及 TTL。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 RedisScript，为本场景提供所需的运行或测试能力。
import org.springframework.data.redis.core.script.RedisScript;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 引入 *，为本场景提供所需的运行或测试能力。
import org.testcontainers.junit.jupiter.*;

/** UTC windows and atomic admission against disposable Redis; no shared keys or model traffic. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 本集成测试使用多个应用侧存储实例并发消费同一 Redis 预算，验证共享硬上限。
class ModelDailyCallBudgetIT {
    // 定义聊天场景常量，为后续业务输入与断言提供稳定基准。
    static final String CHAT = "smart-mall:model:{daily-budget}:CHAT";
    // 定义向量生成场景常量，为后续业务输入与断言提供稳定基准。
    static final String EMBEDDING = "smart-mall:model:{daily-budget}:EMBEDDING";
    // 为测试组件或场景提供框架声明，使其按指定生命周期参与验证。
    @Container
    // 把容器服务端口映射到宿主随机端口，供应用连接。
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine").withExposedPorts(6379);
    // 保存Redis 连接工厂，供后续步骤读取、传递或核对本次业务结果。
    static LettuceConnectionFactory connections;
    // 保存Redis 访问器，供后续步骤读取、传递或核对本次业务结果。
    static StringRedisTemplate redis;

    // 执行场景前准备共享容器连接或本地模拟服务。
    @BeforeAll
    // 建立 Redis 测试连接并创建被测计数存储。
    static void connect() {
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        connections = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        // 初始化测试连接或模板组件，使后续请求使用实际 Redis 连接。
        connections.afterPropertiesSet();
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        redis = new StringRedisTemplate(connections);
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        redis.afterPropertiesSet();
    }

    // 每个测试前准备夹具和认证状态，隔离不同场景。
    @BeforeEach
    // 返回上一 UTC 日期，构造每日预算过期与新日重置场景。
    void previousDay() {
        // Overwrite only these synthetic container fixtures. No DEL/flush/cleanup SQL.
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for (String key : List.of(CHAT, EMBEDDING)) {
            // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
            redis.opsForHash().putAll(key, Map.of("day", "0", "used", "1000000"));
        }
    }

    // 全部场景结束后统一释放共享线程、连接或模拟服务。
    @AfterAll
    // 释放本测试创建的连接、线程或本地服务，避免占用后续场景资源。
    static void close() { if (connections != null) connections.destroy(); }

    // 声明需要执行的业务验证场景。
    @Test
    // 使用多个应用侧存储实例并发消费同一 Redis 预算，验证共享硬上限。
    void concurrentAppInstancesShareOneHardLimit() throws Exception {
        // 保存首次请求结果，供后续步骤读取、传递或核对本次业务结果。
        var first = budget(7, 3);
        // 保存第二次请求结果，供后续步骤读取、传递或核对本次业务结果。
        var second = budget(7, 3);
        // 建立同步信号，控制并发请求在目标业务边界进入和释放。
        var start = new CountDownLatch(1);
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        List<Future<Boolean>> attempts = new ArrayList<>();
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var pool = Executors.newFixedThreadPool(16);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
            for (int i = 0; i < 32; i++) {
                // 保存instance，供后续步骤读取、传递或核对本次业务结果。
                var instance = i % 2 == 0 ? first : second;
                // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
                attempts.add(pool.submit(() -> {
                    // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
                    if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Test start timed out.");
                    // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
                    try { instance.consume(Kind.CHAT); return true; }
                    // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
                    catch (RateLimitException exception) {
                        // 核对异常的数量、字段或状态约束，验证当前场景的业务结果。
                        assertThat(exception.retryAfterSeconds()).isBetween(1L, 86400L);
                        // 返回本次尝试是否成功，供并发统计或恢复轮询判断。
                        return false;
                    }
                }));
            }
            // 释放同步信号，让等待中的请求或断言继续，固定并发场景的执行顺序。
            start.countDown();
            // 保存实际放行次数，供后续步骤读取、传递或核对本次业务结果。
            int allowed = 0;
            // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
            for (var attempt : attempts) if (attempt.get(5, TimeUnit.SECONDS)) allowed++;
            // 核对实际放行次数与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(allowed).isEqualTo(7);
            // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(redis.opsForHash().get(CHAT, "used")).isEqualTo("7");
        // 无论场景是否成功都关闭执行器，释放测试线程。
        } finally { start.countDown(); pool.shutdownNow(); }
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证聊天与向量每日预算相互独立，计数键具有受限过期时间。
    void chatAndEmbeddingCapsAreIndependentAndHaveBoundedExpiry() {
        // 保存模型调用预算接口，供后续步骤读取、传递或核对本次业务结果。
        var budget = budget(1, 2);
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        budget.consume(Kind.CHAT);
        // 断言该操作被拒绝或失败并抛出 RateLimitException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> budget.consume(Kind.CHAT)).isInstanceOf(RateLimitException.class);
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        budget.consume(Kind.EMBEDDING);
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        budget.consume(Kind.EMBEDDING);
        // 断言该操作被拒绝或失败并抛出 RateLimitException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> budget.consume(Kind.EMBEDDING)).isInstanceOf(RateLimitException.class);
        // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(redis.opsForHash().get(CHAT, "used")).isEqualTo("1");
        // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(redis.opsForHash().get(EMBEDDING, "used")).isEqualTo("2");
        // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
        assertThat(redis.getExpire(CHAT)).isBetween(86399L, 172800L);
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证 UTC 日期切换重置预算，但重建应用实例不会恢复当日容量。
    void previousUtcDayResetsAndRestartDoesNotRestoreCapacity() {
        // 提供模型预算状态端口，供场景验证本链路未消耗模型预算。
        budget(1, 1).consume(Kind.CHAT);
        // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(redis.opsForHash().get(CHAT, "used")).isEqualTo("1");
        // 断言该操作被拒绝或失败并抛出 RateLimitException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> budget(1, 1).consume(Kind.CHAT)).isInstanceOf(RateLimitException.class);
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        redis.opsForHash().putAll(CHAT, Map.of("day", "0", "used", "1000000"));
        // 提供模型预算状态端口，供场景验证本链路未消耗模型预算。
        budget(1, 1).consume(Kind.CHAT);
        // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(redis.opsForHash().get(CHAT, "used")).isEqualTo("1");
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证零限额禁用模型调用，损坏计数不能导致绕过预算。
    void zeroDisablesCallsAndCorruptCounterFailsClosed() {
        // 断言该操作被拒绝或失败并抛出 RateLimitException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> budget(0, 0).consume(Kind.CHAT)).isInstanceOf(RateLimitException.class);
        // 保存模型调用预算接口，供后续步骤读取、传递或核对本次业务结果。
        var budget = budget(2, 2);
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        budget.consume(Kind.EMBEDDING);
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        redis.opsForHash().put(EMBEDDING, "used", "-1");
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        assertUnavailable(() -> budget.consume(Kind.EMBEDDING));
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        redis.opsForHash().put(EMBEDDING, "used", "invalid");
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        assertUnavailable(() -> budget.consume(Kind.EMBEDDING));
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        redis.opsForHash().put(EMBEDDING, "day", "999999999");
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        assertUnavailable(() -> budget.consume(Kind.EMBEDDING));
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证 Redis 故障或未知预算判定不会放行服务商调用。
    void redisOutageOrUnknownDecisionNeverAllowsProviderCall() {
        // 保存broken，供后续步骤读取、传递或核对本次业务结果。
        var broken = mock(StringRedisTemplate.class);
        // 驱动真实任务执行器处理已领取工作，随后核对持久化状态与副作用。
        when(broken.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(),
                org.mockito.ArgumentMatchers.<List<String>>any(), org.mockito.ArgumentMatchers.<Object[]>any()))
                .thenThrow(new DataAccessResourceFailureException("synthetic private redis details"));
        // 创建模型调用预算接口，保存本步骤需要的状态或隔离测试对象。
        var budget = new RedisModelCallBudget(broken, new ModelCallBudgetProperties());
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        assertUnavailable(() -> budget.consume(Kind.CHAT));
        // 清除本场景安装的 Mockito 探针，恢复真实 Bean 的正常调用行为。
        reset(broken);
        // 通过真实预算入口预占一次模型调用，核对每日限额、类型隔离和故障拒绝。
        assertUnavailable(() -> budget.consume(Kind.CHAT));
    }

    // 声明需要执行的业务验证场景。
    @Test
    // 验证无效预算限额被配置校验拒绝。
    void invalidLimitsAreRejectedRatherThanDisablingTheGate() {
        // 断言该操作被拒绝或失败并抛出 IllegalArgumentException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> new ModelCallBudgetProperties(-1, 1)).isInstanceOf(IllegalArgumentException.class);
        // 断言该操作被拒绝或失败并抛出 IllegalArgumentException，验证异常路径不会按成功处理。
        assertThatThrownBy(() -> new ModelCallBudgetProperties(1, 1_000_001)).isInstanceOf(IllegalArgumentException.class);
    }

    // 提供模型预算状态端口，供场景验证本链路未消耗模型预算。
    private RedisModelCallBudget budget(int chat, int embeddings) {
        // 读取 Redis 中的当前值并返回，供计数、状态或过期时间断言。
        return new RedisModelCallBudget(redis, new ModelCallBudgetProperties(chat, embeddings));
    }

    // 验证预算或外部依赖故障被映射成安全的不可用结果。
    private void assertUnavailable(org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        // 断言该操作被拒绝或失败并抛出 ApiException，验证异常路径不会按成功处理。
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .hasMessage("Model call budget control is temporarily unavailable.")
                .extracting(error -> ((ApiException) error).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
}
