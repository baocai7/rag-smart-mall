package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 引入 RedisAssistantRequestRateStore，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.rag.infrastructure.RedisAssistantRequestRateStore;
// 引入共享模型和错误的领域或应用类型，供本集成场景使用。
import com.example.smartmall.shared.error.*;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;
// 创建指向测试 Redis 的连接。
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
// 操作真实 Redis，检查缓存、配额、状态及 TTL。
import org.springframework.data.redis.core.StringRedisTemplate;
// 执行被测 Lua 或服务端时间脚本。
import org.springframework.data.redis.core.script.DefaultRedisScript;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 本集成测试并发争用同一限流身份，验证恰好放行限额数量且被拒请求不增加计数。
class AssistantRequestRateRedisIT {
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    // 保存Redis 连接工厂，供后续步骤读取、传递或核对本次业务结果。
    static LettuceConnectionFactory connections;
    // 保存Redis 访问器，供后续步骤读取、传递或核对本次业务结果。
    static StringRedisTemplate redis;
    // 保存被测存储实现，供后续步骤读取、传递或核对本次业务结果。
    static RedisAssistantRequestRateStore store;
    // 定义Redis 键前缀场景常量，为后续业务输入与断言提供稳定基准。
    static final String PREFIX="smart-mall:assistant:hourly:v1:";
    // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
    static final DefaultRedisScript<Long> CLOCK=new DefaultRedisScript<>("return tonumber(redis.call('TIME')[1])",Long.class);
    // 建立 Redis 测试连接并创建被测计数存储。
    @BeforeAll static void connect(){connections=new LettuceConnectionFactory(REDIS.getHost(),REDIS.getMappedPort(6379));connections.afterPropertiesSet();redis=new StringRedisTemplate(connections);redis.afterPropertiesSet();store=new RedisAssistantRequestRateStore(redis);}
    // 释放本测试创建的连接、线程或本地服务，避免占用后续场景资源。
    @AfterAll static void close(){if(connections!=null)connections.destroy();}
    // 生成独立的十六进制身份指纹，为限流测试隔离各调用者的计数。
    String fingerprint(){return UUID.randomUUID().toString().replace("-","")+UUID.randomUUID().toString().replace("-","");}
    // 使用 Redis 服务端时间计算整点小时窗口，避免依赖应用机器时钟。
    long window(){return Objects.requireNonNull(redis.execute(CLOCK,List.of()))/3600*3600;}
    // 临近整点时等待窗口切换，避免测试过程中计数自然重置干扰断言。
    @BeforeEach void avoidBoundary()throws Exception {long left=3600-Objects.requireNonNull(redis.execute(CLOCK,List.of()))%3600;if(left<10)Thread.sleep((left+1)*1000);}
    // 断言操作以依赖不可用错误拒绝，确认无法可靠读取依赖时不会放行。
    void unavailable(org.assertj.core.api.ThrowableAssert.ThrowingCallable action){assertThatThrownBy(action).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 并发争用同一限流身份，验证恰好放行限额数量且被拒请求不增加计数。
    @Test @Timeout(30) void parallelRequestsAdmitExactlyTheQuotaAndNeverIncrementRejectedAttempts()throws Exception {
        // 建立同步信号，控制并发请求在目标业务边界进入和释放。
        String id=fingerprint();var start=new CountDownLatch(1);List<Future<Boolean>> results=new ArrayList<>();
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var workers=Executors.newFixedThreadPool(16)) {
            // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
            for(int i=0;i<48;i++)results.add(workers.submit(()->{start.await();try{store.consume(id,10);return true;}catch(RateLimitException expected){assertThat(expected.retryAfterSeconds()).isBetween(1L,3600L);return false;}}));
            // 核对实际放行次数与预期一致，检查业务状态或持久化结果是否按约定变化。
            start.countDown();int allowed=0;for(var result:results)if(result.get(10,TimeUnit.SECONDS))allowed++;assertThat(allowed).isEqualTo(10);
        }
        // 核对Redis 访问器的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(redis.opsForHash().entries(PREFIX+id)).containsEntry("c","10").containsEntry("w",Long.toString(window())).hasSize(2);
        // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
        assertThat(redis.getExpire(PREFIX+id,TimeUnit.MILLISECONDS)).isBetween(1L,3600000L);
    }
    // 验证动态调低或调高小时限额保留已用量和 Redis 整点窗口。
    @Test void loweringAndRaisingLimitsRetainUsedCountAndServerHour() {
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        String id=fingerprint();store.consume(id,20);store.consume(id,20);String w=Objects.toString(redis.opsForHash().get(PREFIX+id,"w"));
        // 断言该操作被拒绝或失败并抛出 RateLimitException，验证异常路径不会按成功处理。
        assertThatThrownBy(()->store.consume(id,2)).isInstanceOf(RateLimitException.class);assertThat(redis.opsForHash().get(PREFIX+id,"c")).isEqualTo("2");
        // 断言该操作被拒绝或失败并抛出 RateLimitException，验证异常路径不会按成功处理。
        store.consume(id,3);assertThatThrownBy(()->store.consume(id,3)).isInstanceOf(RateLimitException.class);
        // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(redis.opsForHash().get(PREFIX+id,"c")).isEqualTo("3");assertThat(redis.opsForHash().get(PREFIX+id,"w")).isEqualTo(w);
        // 在真实 Redis 上执行 Lua 脚本，验证服务端原子逻辑或时间判定。
        long remaining=3600-Objects.requireNonNull(redis.execute(CLOCK,List.of()))%3600;
        // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
        assertThat(redis.getExpire(PREFIX+id)).isBetween(Math.max(1,remaining-2),remaining);
    }
    // 验证上一小时计数重置为一，同时不同身份拥有独立配额。
    @Test void anOlderServerHourStartsAtOneAndASeparateIdentityHasAnIndependentQuota() {
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        String id=fingerprint();redis.opsForHash().putAll(PREFIX+id,Map.of("w",Long.toString(window()-3600),"c","100000"));redis.expire(PREFIX+id,Duration.ofMinutes(1));
        // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
        store.consume(id,1);assertThat(redis.opsForHash().get(PREFIX+id,"c")).isEqualTo("1");assertThat(redis.opsForHash().get(PREFIX+id,"w")).isEqualTo(Long.toString(window()));
        // 断言该操作被拒绝或失败并抛出 RateLimitException，验证异常路径不会按成功处理。
        assertThatThrownBy(()->store.consume(id,1)).isInstanceOf(RateLimitException.class);store.consume(fingerprint(),1);
    }
    // 写入不规范 Redis 计数账本，验证拒绝调用且不修改原始数据。
    @Test void malformedLedgersFailClosedWithoutMutation() {
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var values:List.of(Map.of("w",Long.toString(window()),"c","01"),Map.of("w",Long.toString(window()),"c","-1"),Map.of("w",Long.toString(window()),"c","100001"),Map.of("w",Long.toString(window()+3600),"c","1"),Map.of("w",Long.toString(window()+1),"c","1"),Map.of("w",Long.toString(window()),"c","1","extra","1"),Map.of("w",Long.toString(window())))) {
            // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
            String id=fingerprint();redis.opsForHash().putAll(PREFIX+id,values);redis.expire(PREFIX+id,Duration.ofMinutes(1));
            // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
            var before=redis.opsForHash().entries(PREFIX+id);unavailable(()->store.consume(id,20));assertThat(redis.opsForHash().entries(PREFIX+id)).isEqualTo(before);
        }
    }
    // 验证缺少 TTL、TTL 超界或 Redis 类型不符时按依赖不可用拒绝。
    @Test void missingExpiryExcessiveExpiryAndWrongRedisTypeAreUnavailable() {
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        String id=fingerprint();redis.opsForHash().putAll(PREFIX+id,Map.of("w",Long.toString(window()),"c","1"));unavailable(()->store.consume(id,20));
        // 设置测试 Redis 键的 TTL，构造正常窗口或不合法过期范围。
        redis.expire(PREFIX+id,Duration.ofHours(2));unavailable(()->store.consume(id,20));
        // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
        String wrong=fingerprint();redis.opsForValue().set(PREFIX+wrong,"synthetic",Duration.ofMinutes(1));unavailable(()->store.consume(wrong,20));
        // 核对Redis 访问器与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(redis.opsForValue().get(PREFIX+wrong)).isEqualTo("synthetic");
    }
    // 验证原始地址、格式错误指纹及越界限额在访问 Redis 前就被拒绝。
    @Test void rawOrMalformedFingerprintsAndUnsupportedLimitsNeverReachRedis() {
        // 断言该操作被拒绝或失败并抛出 IllegalArgumentException，验证异常路径不会按成功处理。
        for(String id:Arrays.asList(null,"203.0.113.7","x".repeat(64),"a".repeat(63),"A".repeat(64)))assertThatThrownBy(()->store.consume(id,20)).isInstanceOf(IllegalArgumentException.class);
        // 断言该操作被拒绝或失败并抛出 IllegalArgumentException，验证异常路径不会按成功处理。
        String id=fingerprint();for(int n:new int[]{0,-1,100001})assertThatThrownBy(()->store.consume(id,n)).isInstanceOf(IllegalArgumentException.class);
        // 核对 Redis 键是否存在，检查拒绝操作是否留下不应产生的缓存或计数。
        assertThat(redis.hasKey(PREFIX+id)).isFalse();
    }
}
