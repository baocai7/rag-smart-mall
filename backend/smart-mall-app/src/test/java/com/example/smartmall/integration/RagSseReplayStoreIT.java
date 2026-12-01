// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;

// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.application.RagSseProperties;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.domain.RagSseEventType;
// 引入RAG 会话、流式事件与检索持久化相关类型，供当前集成场景装配与验证。
import com.example.smartmall.rag.infrastructure.RedisRagSseReplayStore;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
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
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证SSE 事件并发追加与 Redis 有界回放的集成行为。
class RagSseReplayStoreIT {

    // 保存 固定测试追踪标识，供本类场景共享。
    private static final String TRACE = "01K80000000000000000000031";
    // 保存 测试缓存键、固定测试追踪标识，供本类场景共享。
    private static final String KEY = "smart-mall:rag:sse:v1:" + TRACE;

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
        // 按 (connections != null) 条件决定是否处理当前请求或退出等待。
        if (connections != null) connections.destroy();
    }

    // 将下面的方法注册为独立测试用例。
    @Test
    // 并发追加含重复事件的 SSE 数据，验证回放数量有界、事件去重且存在 TTL。
    void concurrentAppendsRemainBoundedDeduplicatedAndExpiring() throws Exception {
        // 保存 回放窗口最大事件数，供后续测试步骤使用。
        int maxEvents = 20;
        // 创建 RedisRagSseReplayStore，在真实 Redis 上验证原子状态与有效期。
        var store = new RedisRagSseReplayStore(redis, new ObjectMapper(),
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                new RagSseProperties(Duration.ofSeconds(30), maxEvents, null));
        // 创建并发信号闩以固定测试交错顺序。
        var gate = new CountDownLatch(1);
        // 创建可追加的场景结果集合。
        List<java.util.concurrent.Future<?>> writes = new ArrayList<>();
        // 在可自动关闭的线程池中运行并发操作，限定本次测试的资源生命周期。
        try (var pool = Executors.newFixedThreadPool(8)) {
            // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
            for (int index = 0; index < 40; index++) {
                // 保存 消息或事件序号、index，供后续测试步骤使用。
                int sequence = index;
                // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
                writes.add(pool.submit(() -> {
                    // 在指定超时内等待并发屏障或业务条件成立。
                    gate.await();
                    // 追加一条 SSE 回放事件。
                    store.append(event(sequence));
                    // 按 (sequence == 39) 条件决定是否处理当前请求或退出等待。
                    if (sequence == 39) store.append(event(sequence));
                    // 返回空值，表示当前路径没有需要交付给调用方的结果。
                    return null;
                }));
            }
            // 释放对应信号闩，让等待线程继续处理。
            gate.countDown();
            // 逐个处理 writes) write.get(5, TimeUnit.SECONDS)，验证每条记录或等待每个并发结果。
            for (var write : writes) write.get(5, TimeUnit.SECONDS);
        }

        // 读取指定追踪中断点之后保留的 SSE 事件。
        List<RagSseEvent> retained = store.replayAfter(TRACE, null);
        // 断言 回放窗口内保留的事件列表的数量为 maxEvents。
        assertThat(retained).hasSize(maxEvents);
        // 断言 回放窗口内保留的事件列表没有重复项。
        assertThat(retained).extracting(RagSseEvent::eventId).doesNotHaveDuplicates();
        // 断言 回放窗口内保留的事件列表等于 TRACE)。
        assertThat(retained).allSatisfy(event -> assertThat(event.traceId()).isEqualTo(TRACE));
        // 断言 redis.opsForList().size(KEY)等于 maxEvents。
        assertThat(redis.opsForList().size(KEY)).isEqualTo(maxEvents);
        // 断言 redis.getExpire(KEY, TimeUnit.MILLISECONDS)位于范围 1L, 30_000L。
        assertThat(redis.getExpire(KEY, TimeUnit.MILLISECONDS)).isBetween(1L, 30_000L);
    }

    // 构造具有确定序号和追踪标识的 SSE TOKEN 事件。
    // 参数 sequence：SSE 事件的确定序号。
    private static RagSseEvent event(long sequence) {
        // 构造含事件标识、类型、序号及追踪号的 SSE 事件，并返回该测试对象。
        return new RagSseEvent(String.format("01K8%022d", sequence + 100), RagSseEventType.TOKEN,
                // 绑定本次调用的参数：sequence, TRACE, java.util.Map.of("sequence", sequence, "text", "token-" + sequence；所属方、记录范围和预期值由当前场景明确给定。
                sequence, TRACE, java.util.Map.of("sequence", sequence, "text", "token-" + sequence));
    }
}
