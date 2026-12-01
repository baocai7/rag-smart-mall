// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 anyList，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.anyList;
// 引入 Mockito 的 anyString，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;

// 引入被测 RAG 协作者或数据模型 RagSseProperties。
import com.example.smartmall.rag.application.RagSseProperties;
// 引入被测 RAG 协作者或数据模型 RagSseReplayWindowExpiredException。
import com.example.smartmall.rag.application.RagSseReplayWindowExpiredException;
// 引入被测 RAG 协作者或数据模型 RagSseEvent。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入被测 RAG 协作者或数据模型 RagSseEventType。
import com.example.smartmall.rag.domain.RagSseEventType;
// 引入被测 RAG 协作者或数据模型 RedisRagSseReplayStore。
import com.example.smartmall.rag.infrastructure.RedisRagSseReplayStore;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 Redis 类型 ListOperations，模拟脚本与列表访问。
import org.springframework.data.redis.core.ListOperations;
// 引入 Redis 类型 StringRedisTemplate，模拟脚本与列表访问。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Redis 类型 RedisScript，模拟脚本与列表访问。
import org.springframework.data.redis.core.script.RedisScript;

// Redis SSE 原子追加、窗口重放和金额精度的测试。
class RedisRagSseReplayStoreTests {

    // 固定同一 SSE 重放窗口的追踪 ULID。
    private static final String TRACE = "01K80000000000000000000031";

    @Test
    // 验证事件追加、长度裁剪与过期时间在同一 Redis 脚本中原子完成。
    void appendsTrimsAndAppliesTtlInOneRedisScript() {
        // 模拟Redis 客户端模拟器，控制 Lua 脚本或列表访问结果，隔离外部调用。
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        // 准备模拟行为：执行 Redis Lua 脚本，原子处理状态或事件窗口，不访问真实外部服务。
        when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString(), anyString()))
                // 让前述模拟依赖返回 1L，供被测流程继续检查。
                .thenReturn(1L);
        // 创建 JSON 编解码器，验证真实序列化结果而非手写替代结构。
        ObjectMapper mapper = new ObjectMapper();
        // 准备要写入 Redis 或发送的 SSE 事件。
        RagSseEvent event = event("01K80000000000000000000032", 0);
        // 创建真实 Redis 重放适配器，检查脚本参数与 JSON 精度，注入当前测试的模拟协作者。
        RedisRagSseReplayStore store = new RedisRagSseReplayStore(redis, mapper,
                new RagSseProperties(java.time.Duration.ofSeconds(30), 2, null));

        // 追加经过序号及字段校验的流事件或其重放记录。
        store.append(event);

        // 核对确实执行 Redis Lua 脚本，原子处理状态或事件窗口，使用断言中给定的所有者、状态和业务参数。
        verify(redis).execute(any(RedisScript.class),
                org.mockito.ArgumentMatchers.eq(List.of("smart-mall:rag:sse:v1:" + TRACE)),
                org.mockito.ArgumentMatchers.eq(write(mapper, event)),
                org.mockito.ArgumentMatchers.eq("2"), org.mockito.ArgumentMatchers.eq("30000"));
        // 确认Redis 客户端模拟器未发生额外交互，证明此路径没有继续下游处理。
        org.mockito.Mockito.verifyNoMoreInteractions(redis);
    }

    @Test
    // 验证按最后事件编号只返回之后的事件，并使用有界列表读取。
    void replaysOnlyEventsAfterLastIdAndUsesBoundedListOperations() {
        // 模拟Redis 客户端模拟器，控制 Lua 脚本或列表访问结果，隔离外部调用。
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        // 模拟Redis 列表访问模拟器，返回有限长度的重放数据，隔离外部调用。
        ListOperations<String, String> lists = mock(ListOperations.class);
        // 设置模拟依赖时返回 lists。
        when(redis.opsForList()).thenReturn(lists);
        // 准备第一次结果或首次注册的取消回调计数。
        RagSseEvent first = event("01K80000000000000000000032", 0);
        // 准备第二次请求或第二个事件，用于检查重用和增量边界。
        RagSseEvent second = event("01K80000000000000000000033", 1);
        // 创建 JSON 编解码器，验证真实序列化结果而非手写替代结构。
        ObjectMapper mapper = new ObjectMapper();
        // 设置只读取重放窗口允许的有限 Redis 列表区间时返回 List.of(。
        when(lists.range(any(), any(Long.class), any(Long.class))).thenReturn(List.of(
                write(mapper, first), write(mapper, second)));

        // 创建真实 Redis 重放适配器，检查脚本参数与 JSON 精度，注入当前测试的模拟协作者。
        RedisRagSseReplayStore store = new RedisRagSseReplayStore(redis, mapper,
                new RagSseProperties(null, 200, null));

        // 检查从重放窗口中读取指定事件编号之后的历史事件后的结果；接下来的断言核对精确值、顺序或可用性。
        assertThat(store.replayAfter(TRACE, first.eventId())).extracting(RagSseEvent::eventId)
                // 要求前述实际结果逐项且按顺序等于 second.eventId()。
                .containsExactly(second.eventId());
    }

    @Test
    // 验证找不到指定最后事件时判定窗口过期，不能返回含糊的空成功。
    void missingLastEventFailsAsExpiredInsteadOfReturningAmbiguousEmptySuccess() {
        // 模拟Redis 客户端模拟器，控制 Lua 脚本或列表访问结果，隔离外部调用。
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        // 模拟Redis 列表访问模拟器，返回有限长度的重放数据，隔离外部调用。
        ListOperations<String, String> lists = mock(ListOperations.class);
        // 设置模拟依赖时返回 lists。
        when(redis.opsForList()).thenReturn(lists);
        // 设置只读取重放窗口允许的有限 Redis 列表区间时返回 List.of()。
        when(lists.range(any(), any(Long.class), any(Long.class))).thenReturn(List.of());
        // 创建真实 Redis 重放适配器，检查脚本参数与 JSON 精度，注入当前测试的模拟协作者。
        RedisRagSseReplayStore store = new RedisRagSseReplayStore(redis, new ObjectMapper(),
                new RagSseProperties(null, 200, null));

        // 验证从重放窗口中读取指定事件编号之后的历史事件必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> store.replayAfter(TRACE, "01K80000000000000000000099"))
                // 要求前述实际结果异常类型为 RagSseReplayWindowExpiredException.class。
                .isInstanceOf(RagSseReplayWindowExpiredException.class);
        // 检查从重放窗口中读取指定事件编号之后的历史事件后的结果应为空集合。
        assertThat(store.replayAfter(TRACE, null)).isEmpty();
    }

    // 按事件编号、类型、序号和 data 构造 SSE 事件，统一绑定测试追踪编号。 参数：id 表示合成编号或当前要模拟的账号标识；sequence 表示本流中的严格递增事件序号。
    private RagSseEvent event(String id, long sequence) {
        // 返回绑定追踪编号与严格递增序号的 SSE 事件，字段由本辅助方法参数和固定测试基准提供。
        return new RagSseEvent(id, RagSseEventType.TOKEN, sequence, TRACE,
                java.util.Map.of("sequence", sequence, "text", "token"));
    }

    @Test
    // 验证重放序列化保留十进制金额及小数位，避免转为浮点数导致精度损失。
    void replayPreservesDecimalMoneyAndItsScaleInsteadOfConvertingToDouble() {
        // 模拟Redis 客户端模拟器，控制 Lua 脚本或列表访问结果，隔离外部调用。 模拟Redis 列表访问模拟器，返回有限长度的重放数据，隔离外部调用。
        StringRedisTemplate redis=mock(StringRedisTemplate.class);ListOperations<String,String> lists=mock(ListOperations.class);
        // 设置模拟依赖时返回 lists。 创建 JSON 编解码器，验证真实序列化结果而非手写替代结构。
        when(redis.opsForList()).thenReturn(lists);ObjectMapper mapper=new ObjectMapper();
        // 准备用于比较篡改或重放前后行为的原始数据。
        var original=new RagSseEvent("01K80000000000000000000032",RagSseEventType.DONE,5,TRACE,
                java.util.Map.of("price",new java.math.BigDecimal("9999999999.99"),"matchingPrice",new java.math.BigDecimal("100.00")));
        // 设置只读取重放窗口允许的有限 Redis 列表区间时返回 List.of(write(mapper,original))。
        when(lists.range(any(),any(Long.class),any(Long.class))).thenReturn(List.of(write(mapper,original)));
        // 创建真实 Redis 重放适配器，检查脚本参数与 JSON 精度，注入当前测试的模拟协作者。
        var store=new RedisRagSseReplayStore(redis,mapper,new RagSseProperties(null,200,null));
        // 保存 replay：从重放窗口中读取指定事件编号之后的历史事件，供后续比较真实结果。 检查replay.data().get("matchingPrice")应等于 精确十进制金额 "100.00"。
        var replay=store.replayAfter(TRACE,null).getFirst();assertThat(replay.data().get("matchingPrice")).isEqualTo(new java.math.BigDecimal("100.00"));
        // 检查write(mapper,replay)应等于 write(mapper,original)。
        assertThat(write(mapper,replay)).isEqualTo(write(mapper,original));
    }

    // 将 SSE event 编码为 JSON；编码失败转为测试断言异常。 参数：mapper 表示用于真实 JSON 序列化的编码器；event 表示需要序列化的 SSE 事件。
    private String write(ObjectMapper mapper, RagSseEvent event) {
        // 执行 JSON 编码或摘要计算；准备失败必须显式终止测试，不能用空结果掩盖。
        try {
            // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
            return mapper.writeValueAsString(event);
        // 捕获测试夹具编码或算法错误，将准备失败显式转为测试失败。
        } catch (Exception exception) {
            // 把不应发生的夹具准备错误转为测试失败。
            throw new AssertionError(exception);
        }
    }
}
