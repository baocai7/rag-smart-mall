// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入Mockito 的参数匹配器，精确控制桩与调用校验。
import static org.mockito.ArgumentMatchers.*;

// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入Outbox 事件目标版本与租约令牌。
import com.example.smartmall.search.domain.ProductOutboxClaim;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖或核对交互。
import org.mockito.ArgumentCaptor;

// 校验 Outbox 轮询逐个领取、有界批量及每次独立的工作者标识。
class ProductOutboxJobSchedulerTests {
    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 每次只领一个 Outbox 任务，轮询总量受配置限制且工作者标识每次独立。
    void pollsOneAtATimeWithUniqueOwnersAndBoundedJobs() {
        // 把 leases 设为 Mockito 替身，独立控制Outbox 领取、续租与失败退避服务的返回、故障和调用次数。
        var leases = mock(ProductOutboxLeaseService.class);
        // 把 executor 设为 Mockito 替身，独立控制Outbox 心跳监控与单任务执行器的返回、故障和调用次数。
        var executor = mock(ProductOutboxJobExecutor.class);
        // 执行领取独立拥有者令牌的任务并保存first，后续核对真实返回字段与当前场景预期。
        var first = claim(1);
        // 执行领取独立拥有者令牌的任务并保存second，后续核对真实返回字段与当前场景预期。
        var second = claim(2);
        // 预设领取独立拥有者令牌的任务返回 List.of(first), List.of(second), List.of(claim(3))，使本例进入指定业务状态。
        when(leases.claim(anyString(), eq(1))).thenReturn(List.of(first), List.of(second), List.of(claim(3)));
        // 按指定每轮任务上限构造调度器并触发一次轮询，检查逐个领取与空队列停止。
        new ProductOutboxJobScheduler(leases, executor,
                new ProductOutboxWorkerProperties(true, 2, 5000, 0, 20000, Duration.ofMinutes(5))).poll();
        // 创建参数捕获器 owners，稍后核对真正传给依赖的值，而非中间变量。
        var owners = ArgumentCaptor.forClass(String.class);
        // 确认发生领取独立拥有者令牌的任务，调用次数为 2。
        verify(leases, times(2)).claim(owners.capture(), eq(1));
        // 断言owners.getAllValues()：没有重复值；全部条目满足 value -> value.startsWith("product-")。
        assertThat(owners.getAllValues()).doesNotHaveDuplicates().allMatch(value -> value.startsWith("product-"));
        // 确认发生调用 execute(first, owners.getAllValues().getFirst());。
        verify(executor).execute(first, owners.getAllValues().getFirst());
        // 确认发生调用 execute(second, owners.getAllValues().getLast());。
        verify(executor).execute(second, owners.getAllValues().getLast());
        // 确认没有超过本用例列出的额外交互，防止轮询或执行越过配置上限。
        verifyNoMoreInteractions(executor);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 队列为空即停止轮询，心跳与运行时间等配置不能超出允许边界。
    void stopsAtEmptyQueueAndRejectsUnsafeTimingSettings() {
        // 把 leases 设为 Mockito 替身，独立控制Outbox 领取、续租与失败退避服务的返回、故障和调用次数。
        var leases = mock(ProductOutboxLeaseService.class);
        // 把 executor 设为 Mockito 替身，独立控制Outbox 心跳监控与单任务执行器的返回、故障和调用次数。
        var executor = mock(ProductOutboxJobExecutor.class);
        // 预设领取独立拥有者令牌的任务返回 List.of()，使本例进入指定业务状态。
        when(leases.claim(anyString(), eq(1))).thenReturn(List.of());
        // 按指定每轮任务上限构造调度器并触发一次轮询，检查逐个领取与空队列停止。
        new ProductOutboxJobScheduler(leases, executor, new ProductOutboxWorkerProperties()).poll();
        // 确认发生领取独立拥有者令牌的任务。
        verify(leases).claim(anyString(), eq(1));
        // 确认 executor 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(executor);
        // 断言构造Outbox 执行开关、每轮任务数、心跳与运行期限会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductOutboxWorkerProperties(true, 1, 1000, 0, 30000,
                Duration.ofMinutes(5))).isInstanceOf(IllegalArgumentException.class);
    }

    // 生成测试租约，保留任务身份、所有者、令牌和有效期。
    static ProductOutboxClaim claim(long id) {
        // 返回构造Outbox 事件目标版本与租约令牌得到的测试数据或业务结果。
        return new ProductOutboxClaim(id, "event-" + id, id + 100, 3, 4, "PRODUCT_UPSERT", 0,
                "token-" + id, LocalDateTime.now().plusMinutes(1));
    }
}
