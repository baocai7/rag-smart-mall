// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.*;
// 引入 RedisModelCallBudget，用于项目内模块类型。
import com.example.smartmall.bootstrap.model.RedisModelCallBudget;
// 引入 *，用于项目内模块类型。
import com.example.smartmall.shared.error.*;
// 引入 *，用于项目内模块类型。
import com.example.smartmall.shared.model.*;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 StringRedisTemplate，用于Spring 框架组件与集成接口。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 RedisScript，用于Spring 框架组件与集成接口。
import org.springframework.data.redis.core.script.RedisScript;

// 验证 DynamicModelBudgetLimits 的实现、边界和失败处理；下方用例给出具体场景。
class DynamicModelBudgetLimitsTests {
    // 初始化redis（StringRedisTemplate），保存当前对象需要的状态。
    final StringRedisTemplate redis=mock(StringRedisTemplate.class);
    // 初始化额度配置（ModelCallBudgetLimitsProvider），保存当前对象需要的状态。
    final ModelCallBudgetLimitsProvider limits=mock(ModelCallBudgetLimitsProvider.class);
    // 标记一个由 JUnit 执行的测试场景。
    @Test void everyAttemptReadsCurrentLimitsWithoutReplacingCounterKeys() {
        // 配置依赖桩返回指定结果：when(limits.current()).thenReturn(new ModelCallBudgetLimits(2,7),new ModelCallBudgetLimits(0,9))。
        when(limits.current()).thenReturn(new ModelCallBudgetLimits(2,7),new ModelCallBudgetLimits(0,9));
        // 在 Redis 中执行预定义 Lua 脚本，使本次读取或额度扣减在服务端原子完成。
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(),eq(List.of("smart-mall:model:{daily-budget}:CHAT")),eq("2"))).thenReturn(0L);
        // 在 Redis 中执行预定义 Lua 脚本，使本次读取或额度扣减在服务端原子完成。
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(),eq(List.of("smart-mall:model:{daily-budget}:CHAT")),eq("0"))).thenReturn(50L);
        // 创建budget（var），初始化参数见当前表达式。
        var budget=new RedisModelCallBudget(redis,limits);budget.consume(ModelCallBudget.Kind.CHAT);
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(()->budget.consume(ModelCallBudget.Kind.CHAT)).isInstanceOf(RateLimitException.class);
        // 核对模拟依赖的调用及次数：verify(limits,times(2)).current()。
        verify(limits,times(2)).current();
    }
    // 标记一个由 JUnit 执行的测试场景。
    @Test void settingsOutageDoesNotReachRedisOrBypassTheGate() {
        // 配置依赖桩抛出指定异常，用于验证故障分支。
        when(limits.current()).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic"));
        // 断言相关依赖完全没有被调用，确认前置拒绝阻止了后续操作。
        assertThatThrownBy(()->new RedisModelCallBudget(redis,limits).consume(ModelCallBudget.Kind.CHAT)).isInstanceOf(ApiException.class);verifyNoInteractions(redis);
    }
    // 标记一个由 JUnit 执行的测试场景。
    @Test void snapshotUsesCurrentLimitsAndPreservesObservedUsedValues() {
        // 配置依赖桩返回指定结果：when(limits.current()).thenReturn(new ModelCallBudgetLimits(1,9))。
        when(limits.current()).thenReturn(new ModelCallBudgetLimits(1,9));
        // 在 Redis 中执行预定义 Lua 脚本，使本次读取或额度扣减在服务端原子完成。
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<String>>any(),eq(List.of("smart-mall:model:{daily-budget}:CHAT")))).thenReturn("172800:2:5");
        // 在 Redis 中执行预定义 Lua 脚本，使本次读取或额度扣减在服务端原子完成。
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<String>>any(),eq(List.of("smart-mall:model:{daily-budget}:EMBEDDING")))).thenReturn("172800:2:7");
        // 创建结果（var），初始化参数见当前表达式。
        var result=new RedisModelCallBudget(redis,limits).snapshot();assertThat(result.chatLimit()).isEqualTo(1);assertThat(result.chatUsed()).isEqualTo(5);assertThat(result.embeddingUsed()).isEqualTo(7);
    }
}
