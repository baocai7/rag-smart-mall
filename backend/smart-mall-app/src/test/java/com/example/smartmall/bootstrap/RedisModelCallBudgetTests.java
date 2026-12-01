// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 assertThatThrownBy，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 静态引入 any，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.any;
// 静态引入 anyList，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.anyList;
// 静态引入 mock，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.mock;
// 静态引入 when，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.when;

// 引入 ModelCallBudgetProperties，用于项目内模块类型。
import com.example.smartmall.bootstrap.model.ModelCallBudgetProperties;
// 引入 RedisModelCallBudget，用于项目内模块类型。
import com.example.smartmall.bootstrap.model.RedisModelCallBudget;
// 引入 ApiException，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 StringRedisTemplate，用于Spring 框架组件与集成接口。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 RedisScript，用于Spring 框架组件与集成接口。
import org.springframework.data.redis.core.script.RedisScript;

// 验证 RedisModelCallBudget 的实现、边界和失败处理；下方用例给出具体场景。
class RedisModelCallBudgetTests {
    // 初始化redis（StringRedisTemplate），保存当前对象需要的状态。
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证两类模型计数在快照中映射到同一 UTC 重置边界。
    void snapshotMapsBothCountersToOneUtcResetBoundary() {
        // 在 Redis 中执行预定义 Lua 脚本，使本次读取或额度扣减在服务端原子完成。
        when(redis.execute(any(RedisScript.class), anyList()))
                // 配置依赖桩返回指定结果：.thenReturn("1729468800:20017:7", "1729468800:20017:11")。
                .thenReturn("1729468800:20017:7", "1729468800:20017:11");

        // 创建快照（var），初始化参数见当前表达式。
        var snapshot = new RedisModelCallBudget(redis, new ModelCallBudgetProperties(20, 30)).snapshot();

        // 开始校验实际结果 snapshot.chatLimit()).isEqualTo(20)，后续链式断言给出期望。
        assertThat(snapshot.chatLimit()).isEqualTo(20);
        // 开始校验实际结果 snapshot.chatUsed()).isEqualTo(7)，后续链式断言给出期望。
        assertThat(snapshot.chatUsed()).isEqualTo(7);
        // 开始校验实际结果 snapshot.embeddingLimit()).isEqualTo(30)，后续链式断言给出期望。
        assertThat(snapshot.embeddingLimit()).isEqualTo(30);
        // 开始校验实际结果 snapshot.embeddingUsed()).isEqualTo(11)，后续链式断言给出期望。
        assertThat(snapshot.embeddingUsed()).isEqualTo(11);
        // 开始校验实际结果 snapshot.resetsAt().getEpochSecond()).isEqualTo((20017L + 1) * 86400)，后续链式断言给出期望。
        assertThat(snapshot.resetsAt().getEpochSecond()).isEqualTo((20017L + 1) * 86400);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证异常格式或不一致的 Redis 额度状态不会被放行。
    void malformedOrInconsistentRedisStateFailsClosed() {
        // 在 Redis 中执行预定义 Lua 脚本，使本次读取或额度扣减在服务端原子完成。
        when(redis.execute(any(RedisScript.class), anyList()))
                // 配置依赖桩返回指定结果：.thenReturn("1729468800:20017:7", "1729468800:20018:11")。
                .thenReturn("1729468800:20017:7", "1729468800:20018:11");

        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> new RedisModelCallBudget(redis, new ModelCallBudgetProperties()).snapshot())
                // 断言结果或异常属于指定类型。
                .isInstanceOf(ApiException.class)
                // 从结果提取指定字段，再对字段值执行后续断言。
                .extracting(error -> ((ApiException) error).errorCode())
                // 断言实际值等于期望值 ErrorCode.DEPENDENCY_UNAVAILABLE。
                .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证缺失计数器时拒绝模型调用，并隐藏 Redis 内部错误。
    void missingCounterFailsClosedWithoutLeakingRedisDetails() {
        // 在 Redis 中执行预定义 Lua 脚本，使本次读取或额度扣减在服务端原子完成。
        when(redis.execute(any(RedisScript.class), anyList())).thenReturn(null);

        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> new RedisModelCallBudget(redis, new ModelCallBudgetProperties()).snapshot())
                // 断言结果或异常属于指定类型。
                .isInstanceOf(ApiException.class)
                // 检查异常消息是否符合当前场景的约定。
                .hasMessage("Model call budget control is temporarily unavailable.");
    }
}
