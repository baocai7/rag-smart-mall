// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 anyList，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.anyList;
// 引入 Mockito 的 anyString，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入远程地址不可逆指纹生成器。
import com.example.smartmall.auth.application.ClientAddressFingerprintService;
// 引入 ProductSearchUnavailableException，模拟或核对失败分支的异常语义。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入公开搜索混合开关与限流阈值/窗口。
import com.example.smartmall.search.infrastructure.PublicProductSearchProperties;
// 引入 RedisPublicSearchRateLimiter，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.RedisPublicSearchRateLimiter;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException，模拟或核对失败分支的异常语义。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入Redis 脚本执行入口。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Spring 的 RedisScript，核对配置、事务、权限或数据访问行为。
import org.springframework.data.redis.core.script.RedisScript;

// 校验 Redis 限流失效时关闭搜索入口，且配置不能绕过保护。
class PublicSearchRateLimiterTests {
    // 注册独立测试用例，验证下述业务约束。
    @Test
    // Redis 脚本失败时拒绝搜索并清除上游私有 cause，不能失效放行。
    void redisFailureHasNoUpstreamCauseAndNeverFailsOpen() {
        // 把 redis 设为 Mockito 替身，独立控制Redis 脚本执行入口的返回、故障和调用次数。
        var redis = mock(StringRedisTemplate.class);
        // 把 fingerprints 设为 Mockito 替身，独立控制远程地址不可逆指纹生成器的返回、故障和调用次数。
        var fingerprints = mock(ClientAddressFingerprintService.class);
        // 预设计算公开搜索地址指纹返回 "a".repeat(64)，使本例进入指定业务状态。
        when(fingerprints.forPublicSearch(anyString())).thenReturn("a".repeat(64));
        // 预设调用 redis.execute(any(RedisScript.class), anyList(), anyString(), anyString())抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("SECRET Redis credentials"));
        // 用本例的受控依赖组装 limiter，测试RedisPublicSearchRateLimiter的实际实现。
        var limiter = new RedisPublicSearchRateLimiter(redis, new PublicProductSearchProperties(false), fingerprints);
        // 断言以远程地址指纹执行 Redis 搜索限流会抛出异常 ProductSearchUnavailableException，并保证上游异常 cause 不外泄。
        assertThatThrownBy(() -> limiter.checkAllowed("203.0.113.4"))
                .isInstanceOf(ProductSearchUnavailableException.class).hasNoCause()
                .hasMessage("Product search is temporarily unavailable.");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 限流阈值和时间窗口必须为有效有界值，不能通过异常配置关闭保护。
    void invalidLimitAndWindowCannotDisableProtection() {
        // 断言构造公开搜索混合开关与限流阈值/窗口会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new PublicProductSearchProperties(false, 0, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言构造公开搜索混合开关与限流阈值/窗口会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new PublicProductSearchProperties(false, 10001, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言构造公开搜索混合开关与限流阈值/窗口会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new PublicProductSearchProperties(false, 60, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言构造公开搜索混合开关与限流阈值/窗口会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new PublicProductSearchProperties(false, 60, Duration.ofHours(2)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 远程地址缺失或脚本无结果时，限流器返回依赖不可用。
    void missingAddressOrScriptResultIsUnavailable() {
        // 把 redis 设为 Mockito 替身，独立控制Redis 脚本执行入口的返回、故障和调用次数。
        var redis = mock(StringRedisTemplate.class);
        // 把 fingerprints 设为 Mockito 替身，独立控制远程地址不可逆指纹生成器的返回、故障和调用次数。
        var fingerprints = mock(ClientAddressFingerprintService.class);
        // 预设计算公开搜索地址指纹返回 "a".repeat(64)，使本例进入指定业务状态。
        when(fingerprints.forPublicSearch(anyString())).thenReturn("a".repeat(64));
        // 用本例的受控依赖组装 limiter，测试RedisPublicSearchRateLimiter的实际实现。
        var limiter = new RedisPublicSearchRateLimiter(redis, new PublicProductSearchProperties(false), fingerprints);
        // 断言以远程地址指纹执行 Redis 搜索限流会抛出异常 ProductSearchUnavailableException。
        assertThatThrownBy(() -> limiter.checkAllowed(null)).isInstanceOf(ProductSearchUnavailableException.class);
        // 断言以远程地址指纹执行 Redis 搜索限流会抛出异常 ProductSearchUnavailableException，并保证上游异常 cause 不外泄。
        assertThatThrownBy(() -> limiter.checkAllowed("203.0.113.4"))
                .isInstanceOf(ProductSearchUnavailableException.class).hasNoCause();
    }
}
