// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入被测 RAG 协作者或数据模型 RedisGuideStateStore。
import com.example.smartmall.rag.infrastructure.RedisGuideStateStore;
// 引入共享类型 *，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.*;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入时间类型 Duration，固定测试时钟或计算超时边界。
import java.time.Duration;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 Redis 类型 StringRedisTemplate，模拟脚本与列表访问。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Redis 类型 RedisScript，模拟脚本与列表访问。
import org.springframework.data.redis.core.script.RedisScript;

// Redis 导购状态损坏检测和原子比较结果映射的测试。
class RedisGuideStateStoreTests {
    // 模拟Redis 客户端模拟器，控制 Lua 脚本或列表访问结果，隔离外部调用。
    final StringRedisTemplate redis=mock(StringRedisTemplate.class);
    // 创建真实 Redis 状态适配器，底层 Redis 操作全部被模拟，注入当前测试的模拟协作者。
    final RedisGuideStateStore store=new RedisGuideStateStore(redis,new ObjectMapper());
    // 准备本次测试会话的归属身份。
    final ConversationOwner owner=new ConversationOwner(7L,null);
    // 验证缓存损坏或 Redis 故障报依赖不可用，不能伪装成用户尚无偏好。
    @Test void corruptOrUnavailableCacheNeverBecomesMissingPreferences(){
        // 准备模拟行为：执行 Redis Lua 脚本，原子处理状态或事件窗口，不访问真实外部服务。 检查偏好状态是否已经初始化应为假。
        doReturn("").when(redis).execute(any(RedisScript.class),anyList());assertThat(store.read(1,owner).initialized()).isFalse();
        // 对列表中的每个样例重复本用例校验：缓存损坏或 Redis 故障报依赖不可用，不能伪装成用户尚无偏好。
        for(String value:List.of("!","{broken}","x".repeat(16001),"{\"revision\":null,\"guideRound\":0,\"guideSlots\":{},\"initialized\":false}")){
            // 准备模拟行为：执行 Redis Lua 脚本，原子处理状态或事件窗口，不访问真实外部服务。
            doReturn(value).when(redis).execute(any(RedisScript.class),anyList());
            // 验证解析 Redis 返回状态，损坏数据必须报告依赖不可用必须抛出异常，且等于 ErrorCode.DEPENDENCY_UNAVAILABLE。
            assertThatThrownBy(()->store.read(1,owner)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        }
        // 使执行 Redis Lua 脚本，原子处理状态或事件窗口抛出本场景指定异常，观察错误传播与后续调用边界。
        doThrow(new IllegalStateException("synthetic secret endpoint")).when(redis).execute(any(RedisScript.class),anyList());
        // 验证解析 Redis 返回状态，损坏数据必须报告依赖不可用必须抛出异常，且错误文本固定为 "Guide state is temporarily unavailable."。
        assertThatThrownBy(()->store.read(1,owner)).hasMessage("Guide state is temporarily unavailable.");
    }
    // 验证 Lua CAS 的版本不匹配与依赖异常分别映射为状态冲突和不可用。
    @Test void atomicCompareFailuresAreDistinctFromDependencyFailures(){
        // 准备模拟行为：执行 Redis Lua 脚本，原子处理状态或事件窗口，不访问真实外部服务。
        doReturn(0L).when(redis).execute(any(RedisScript.class),anyList(),any(),any(),any());
        // 验证按预期修订号原子保存导购槽位、轮次和有效期必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(()->store.compareAndSet(1,owner,null,GuideSlots.empty(),0,Duration.ofMinutes(30)))
                // 要求前述实际结果等于 ErrorCode.STATE_CONFLICT。
                .isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        // 准备模拟行为：执行 Redis Lua 脚本，原子处理状态或事件窗口，不访问真实外部服务。
        doReturn(-1L).when(redis).execute(any(RedisScript.class),anyList(),any(),any(),any());
        // 验证按预期修订号原子保存导购槽位、轮次和有效期必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(()->store.compareAndSet(1,owner,null,GuideSlots.empty(),0,Duration.ofMinutes(30)))
                // 要求前述实际结果等于 ErrorCode.DEPENDENCY_UNAVAILABLE。
                .isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }
}
