// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 JUnit 的 assertEquals，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 JUnit 的 assertThrows，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 eq，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 verifyNoInteractions，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入Outbox 领取、续租与失败退避服务。
import com.example.smartmall.search.application.ProductOutboxLeaseService;
// 引入 ProductIndexFailure，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.ProductIndexFailure;
// 引入Outbox 事件目标版本与租约令牌。
import com.example.smartmall.search.domain.ProductOutboxClaim;
// 引入索引事件队列及租约仓储。
import com.example.smartmall.search.domain.ProductOutboxRepository;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 引入 LocalDateTime 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDateTime;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖或核对交互。
import org.mockito.ArgumentCaptor;

// 校验 Outbox 租约参数、60 秒租期、指数重试退避和旧租约拒绝。
class ProductOutboxLeaseServiceTests {
    // 把 repository 设为 Mockito 替身，独立控制索引事件队列及租约仓储的返回、故障和调用次数。
    private final ProductOutboxRepository repository = mock(ProductOutboxRepository.class);
    // 用本例的受控依赖组装 service，测试Outbox 领取、续租与失败退避服务的实际实现。
    private final ProductOutboxLeaseService service = new ProductOutboxLeaseService(repository);

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 工作者名去空格，批量领取绑定最大重试数并使用 60 秒租期。
    void claimNormalizesWorkerAndUsesBoundedLeaseAndRetries() {
        // 预设原子批量领取有界 Outbox 租约返回 List.of()，使本例进入指定业务状态。
        when(repository.claimBatch(eq("worker"), eq(10), eq(3), any(), any())).thenReturn(List.of());
        // 断言service.claim(" worker ", 10)等于 List.of()。
        assertEquals(List.of(), service.claim(" worker ", 10));
        // 创建参数捕获器 now，稍后核对真正传给依赖的值，而非中间变量。
        var now = ArgumentCaptor.forClass(LocalDateTime.class);
        // 创建参数捕获器 leaseUntil，稍后核对真正传给依赖的值，而非中间变量。
        var leaseUntil = ArgumentCaptor.forClass(LocalDateTime.class);
        // 确认发生原子批量领取有界 Outbox 租约。
        verify(repository).claimBatch(eq("worker"), eq(10), eq(3), now.capture(), leaseUntil.capture());
        // 断言Duration.between(now.getValue(), leaseUntil.getValue())等于 Duration.ofSeconds(60)。
        assertEquals(Duration.ofSeconds(60), Duration.between(now.getValue(), leaseUntil.getValue()));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 空工作者、超长名称、非法批量和无效租约在数据库访问前被拒绝。
    void rejectsInvalidClaimsAndBatchesBeforeDatabaseAccess() {
        // 断言领取独立拥有者令牌的任务会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.claim(" ", 1));
        // 断言领取独立拥有者令牌的任务会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.claim("x".repeat(129), 1));
        // 断言领取独立拥有者令牌的任务会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.claim("worker", 0));
        // 断言领取独立拥有者令牌的任务会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.claim("worker", 101));
        // 断言续期并确认当前租约会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.heartbeat(null, "worker"));
        // 断言记录固定失败码与重试/终态会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.fail(claim(0), "worker", null));
        // 确认 repository 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(repository);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 失败退避按重试次数指数增加，最终封顶十五分钟。
    void retryDelayGrowsAndStopsAtFifteenMinutes() {
        // 遍历 int retry : List.of(0, 1, 2, 3, 5, 9)，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for (int retry : List.of(0, 1, 2, 3, 5, 9)) {
            // 执行领取独立拥有者令牌的任务并保存claim，后续核对真实返回字段与当前场景预期。
            var claim = claim(retry);
            // 预设记录固定失败码与重试/终态返回 true，使本例进入指定业务状态。
            when(repository.fail(eq(claim), eq("worker"), eq(ProductIndexFailure.INDEX_UNAVAILABLE),
                    any(), any())).thenReturn(true);
            // 触发记录固定失败码与重试/终态，随后用真实返回值或依赖交互核对本用例规则。
            service.fail(claim, "worker", ProductIndexFailure.INDEX_UNAVAILABLE);
            // 创建参数捕获器 now，稍后核对真正传给依赖的值，而非中间变量。
            var now = ArgumentCaptor.forClass(LocalDateTime.class);
            // 创建参数捕获器 next，稍后核对真正传给依赖的值，而非中间变量。
            var next = ArgumentCaptor.forClass(LocalDateTime.class);
            // 确认发生记录固定失败码与重试/终态。
            verify(repository).fail(eq(claim), eq("worker"), eq(ProductIndexFailure.INDEX_UNAVAILABLE),
                    now.capture(), next.capture());
            // 断言Duration.between(now.getValue(), next.getValue()).toSeconds()等于 Math.min(900, 30L << Math.min(retry, 5))。
            assertEquals(Math.min(900, 30L << Math.min(retry, 5)),
                    Duration.between(now.getValue(), next.getValue()).toSeconds());
        }
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 旧租约续期或记录失败未命中时必须抛错，不假装操作成功。
    void staleLeaseFailsWithoutPretendingOperationSucceeded() {
        // 断言续期并确认当前租约会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, () -> service.heartbeat(claim(0), "worker"));
        // 断言记录固定失败码与重试/终态会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class,
                () -> service.fail(claim(0), "worker", ProductIndexFailure.MODEL_QUOTA_EXHAUSTED));
    }

    // 生成测试租约，保留任务身份、所有者、令牌和有效期。
    private ProductOutboxClaim claim(int retry) {
        // 返回构造Outbox 事件目标版本与租约令牌得到的测试数据或业务结果。
        return new ProductOutboxClaim(1, "EVENT", 2, 3, 4, "PRODUCT_UPSERT", retry,
                "lease-token", LocalDateTime.of(2026, 10, 12, 12, 0));
    }
}
