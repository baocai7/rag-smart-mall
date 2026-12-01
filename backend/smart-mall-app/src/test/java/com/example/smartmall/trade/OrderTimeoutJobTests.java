// 本文件属于交易模块的测试或模块根包。
package com.example.smartmall.trade;

// 使用 * 断言业务结果与异常。
import static org.assertj.core.api.Assertions.*;
// 使用 * 配置或验证测试依赖替身。
import static org.mockito.Mockito.*;
// 引入 *，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.model.*;
// 引入 *，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.application.*;
// 引入 OrderLifecycleRepository，用于定义订单状态锁定与版本更新、超时扫描、库存预占释放和状态日志的数据访问契约。
import com.example.smartmall.trade.domain.OrderLifecycleRepository;
// 引入 OrderTimeoutProperties，用于绑定订单超时扫描开关保留时长和批量大小，并在构造时校验配置边界。
import com.example.smartmall.trade.infrastructure.OrderTimeoutProperties;
// 使用 * 表示或计算业务时间。
import java.time.*;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;

// 验证 OrderTimeoutJob 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class OrderTimeoutJobTests {
    // 准备now：按 ISO-8601 文本解析的固定 UTC 时刻。
    final Instant now=Instant.parse("2026-10-30T12:00:00Z");
    // 为本模块持久化访问接口创建 Mockito 替身，隔离真实依赖并可核验调用。
    final OrderLifecycleRepository repository=mock(OrderLifecycleRepository.class);
    // 为lifecycle创建 Mockito 替身，隔离真实依赖并可核验调用。
    final OrderLifecycleService lifecycle=mock(OrderLifecycleService.class);
    // 为当前发布的待支付订单保留策略创建 Mockito 替身，隔离真实依赖并可核验调用。
    final OrderPaymentRetentionProvider retention=mock(OrderPaymentRetentionProvider.class);
    // 创建job：按本批固定的保留策略扫描超时待支付订单并逐单取消，单笔失败不阻断后续处理。
    final OrderTimeoutJob job=new OrderTimeoutJob(Clock.fixed(now,ZoneOffset.UTC),repository,lifecycle,
            // 在此参数位置构造绑定订单超时扫描开关保留时长和批量大小，并在构造时校验配置边界。
            new OrderTimeoutProperties(true,Duration.ofMinutes(30),20),retention);

    // 验证每批只读取一次保留策略并对所有订单使用相同截止时间。
    @Test void eachBatchCapturesOnePolicyAndUsesIdenticalCutoffForEveryOrder() {
        // 设置测试替身：当前发布的待支付订单保留策略的 current 行为，返回按声明顺序提供的订单支付保留时长策略，供超时任务按本批固定截止时间扫描、订单支付保留时长策略，供超时任务按本批固定截止时间扫描。
        when(retention.current()).thenReturn(new OrderPaymentRetention(5),new OrderPaymentRetention(120));
        // 准备本批待支付订单的超时截止时间：测试固定当前时间减声明的保留时长后得到的截止时间。
        Instant cutoff=now.minus(Duration.ofMinutes(5));
        // 设置测试替身：按截止时间读取本批超时未支付订单编号，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findExpiredPendingOrderIds(cutoff,20)).thenReturn(List.of(1L,2L));
        // 固定本批超时策略并逐个尝试取消超时未支付订单。
        job.cancelExpiredOrders();
        // 核验“current”发生预期次数，确认该分支的实际副作用。
        verify(retention,times(1)).current();verify(lifecycle).expirePending(1,cutoff);verify(lifecycle).expirePending(2,cutoff);
        // 核验“复验超时待支付订单并取消，释放对应库存预占”从未发生，确认该分支的实际副作用。
        verify(lifecycle,never()).expirePending(anyLong(),eq(now.minus(Duration.ofMinutes(30))));
    }
    // 验证下一批扫描读取新发布的更长订单保留时长。
    @Test void nextBatchObservesPublishedLongerRetention() {
        // 设置测试替身：当前发布的待支付订单保留策略的 current 行为，返回按声明顺序提供的订单支付保留时长策略，供超时任务按本批固定截止时间扫描、订单支付保留时长策略，供超时任务按本批固定截止时间扫描。
        when(retention.current()).thenReturn(new OrderPaymentRetention(5),new OrderPaymentRetention(120));
        // 固定本批超时策略并逐个尝试取消超时未支付订单。
        job.cancelExpiredOrders();job.cancelExpiredOrders();
        // 核验“按截止时间读取本批超时未支付订单编号”发生预期次数，确认该分支的实际副作用。
        verify(repository).findExpiredPendingOrderIds(now.minus(Duration.ofMinutes(5)),20);
        // 核验“按截止时间读取本批超时未支付订单编号”发生预期次数，确认该分支的实际副作用。
        verify(repository).findExpiredPendingOrderIds(now.minus(Duration.ofMinutes(120)),20);
    }
    // 验证配置读取失败时不查询或取消任何订单。
    @Test void configurationFailureStopsBeforeAnyOrderSelectionOrCancellation() {
        // 设置测试替身：当前发布的待支付订单保留策略的 current 行为，模拟依赖抛出异常。
        when(retention.current()).thenThrow(new IllegalStateException("synthetic configuration unavailable"));
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(job::cancelExpiredOrders).isInstanceOf(IllegalStateException.class);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository,lifecycle);
    }
    // 验证单笔取消失败不改变本批策略且继续处理剩余订单。
    @Test void oneOrderFailureDoesNotChangeTheCapturedPolicyOrStopRemainingOrders() {
        // 设置测试替身：当前发布的待支付订单保留策略的 current 行为，返回订单支付保留时长策略，供超时任务按本批固定截止时间扫描。
        when(retention.current()).thenReturn(new OrderPaymentRetention(30));Instant cutoff=now.minus(Duration.ofMinutes(30));
        // 设置测试替身：按截止时间读取本批超时未支付订单编号，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findExpiredPendingOrderIds(cutoff,20)).thenReturn(List.of(1L,2L,3L));
        // 设置测试替身：复验超时待支付订单并取消，释放对应库存预占，模拟依赖抛出异常。
        when(lifecycle.expirePending(1,cutoff)).thenThrow(new IllegalStateException("synthetic row failure"));
        // 设置测试替身：复验超时待支付订单并取消，释放对应库存预占，返回设置测试依赖的返回结果或抛错行为所得结果。
        when(lifecycle.expirePending(2,cutoff)).thenReturn(false);when(lifecycle.expirePending(3,cutoff)).thenReturn(true);
        // 在当前参数位置传入按声明方法逐项转换assertThatCode(job数据。
        assertThatCode(job::cancelExpiredOrders).doesNotThrowAnyException();
        // 核验“current”发生预期次数，确认该分支的实际副作用。
        verify(retention,times(1)).current();verify(lifecycle).expirePending(3,cutoff);
    }
}
