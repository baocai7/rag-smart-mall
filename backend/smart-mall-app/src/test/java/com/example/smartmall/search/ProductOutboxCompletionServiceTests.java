// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 JUnit 的 assertThrows，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 eq，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito 的 inOrder，用于模拟依赖或核对交互。
import static org.mockito.Mockito.inOrder;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 verifyNoInteractions，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入MySQL 商品搜索版本确认入口。
import com.example.smartmall.catalog.application.ProductSearchVersionService;
// 引入Outbox 完成与目录搜索版本原子确认服务。
import com.example.smartmall.search.application.ProductOutboxCompletionService;
// 引入 WriteOutcome，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.ProductIndexStore.WriteOutcome;
// 引入Outbox 事件目标版本与租约令牌。
import com.example.smartmall.search.domain.ProductOutboxClaim;
// 引入索引事件队列及租约仓储。
import com.example.smartmall.search.domain.ProductOutboxRepository;
// 引入 LocalDateTime 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDateTime;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验 Outbox 完成前先锁定有效租约，再确认商品搜索版本并完成任务。
class ProductOutboxCompletionServiceTests {
    // 把 repository 设为 Mockito 替身，独立控制索引事件队列及租约仓储的返回、故障和调用次数。
    private final ProductOutboxRepository repository = mock(ProductOutboxRepository.class);
    // 把 catalog 设为 Mockito 替身，独立控制MySQL 商品搜索版本确认入口的返回、故障和调用次数。
    private final ProductSearchVersionService catalog = mock(ProductSearchVersionService.class);
    // 用本例的受控依赖组装 service，测试Outbox 完成与目录搜索版本原子确认服务的实际实现。
    private final ProductOutboxCompletionService service = new ProductOutboxCompletionService(repository, catalog);
    // 构造 claim：Outbox 事件目标版本与租约令牌，数据由本用例固定。
    private final ProductOutboxClaim claim = new ProductOutboxClaim(1, "EVENT", 2, 3, 4,
            "PRODUCT_UPSERT", 0, "token", LocalDateTime.of(2026, 10, 12, 12, 0));

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 完成顺序必须是锁定有效租约、确认目录搜索版本、标记 Outbox 完成。
    void locksLeaseThenAcknowledgesCatalogThenCompletes() {
        // 复用测试准备步骤：模拟当前工作者仍拥有有效租约，并允许原子完成任务。
        owned();
        // 预设确认 MySQL 商品搜索版本返回 true，使本例进入指定业务状态。
        when(catalog.acknowledge(3, 4)).thenReturn(true);
        // 触发复核快照或确认写入结果，随后用真实返回值或依赖交互核对本用例规则。
        service.confirm(claim, " worker ", 4, WriteOutcome.APPLIED);
        // 建立跨依赖调用顺序校验器，确保授权、远程变更和确认的先后关系。
        var order = inOrder(repository, catalog);
        // 按顺序确认锁定仍属于当前工作者的 Outbox 租约。
        order.verify(repository).lockOwnedClaim(eq(claim), eq("worker"), any());
        // 按顺序确认确认 MySQL 商品搜索版本。
        order.verify(catalog).acknowledge(3, 4);
        // 按顺序确认原子标记任务完成。
        order.verify(repository).complete(eq(claim), eq("worker"), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 过时写入可结束旧事件，但不能虚构目录已确认的搜索版本。
    void staleWriteCompletesWithoutInventingAConfirmedCatalogVersion() {
        // 复用测试准备步骤：模拟当前工作者仍拥有有效租约，并允许原子完成任务。
        owned();
        // 触发复核快照或确认写入结果，随后用真实返回值或依赖交互核对本用例规则。
        service.confirm(claim, "worker", 4, WriteOutcome.STALE);
        // 确认 catalog 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(catalog);
        // 确认发生原子标记任务完成。
        verify(repository).complete(eq(claim), eq("worker"), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 确认版本不能落后事件目标，写入结果、工作者和租约参数均须有效。
    void rejectsOlderVersionAndInvalidResultsBeforeDatabaseAccess() {
        // 断言复核快照或确认写入结果会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.confirm(claim, "worker", 3, WriteOutcome.APPLIED));
        // 断言复核快照或确认写入结果会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.confirm(claim, "worker", 4, null));
        // 断言复核快照或确认写入结果会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.confirm(claim, " ", 4, WriteOutcome.APPLIED));
        // 断言复核快照或确认写入结果会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.confirm(null, "worker", 4, WriteOutcome.APPLIED));
        // 确认 repository, catalog 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(repository, catalog);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 失效租约不能确认商品搜索版本。
    void staleLeaseCannotAcknowledgeCatalog() {
        // 断言复核快照或确认写入结果会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, () -> service.confirm(claim, "worker", 4, WriteOutcome.APPLIED));
        // 确认 catalog 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(catalog);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 目录不能接受该版本时，Outbox 任务不得标记完成。
    void impossibleCatalogVersionCannotCompleteTheJob() {
        // 预设锁定仍属于当前工作者的 Outbox 租约返回 true，使本例进入指定业务状态。
        when(repository.lockOwnedClaim(eq(claim), eq("worker"), any())).thenReturn(true);
        // 断言复核快照或确认写入结果会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, () -> service.confirm(claim, "worker", 5, WriteOutcome.REPLAYED));
        // 确认没有发生原子标记任务完成。
        verify(repository, org.mockito.Mockito.never()).complete(any(), any(), any());
    }

    // 模拟当前工作者仍拥有有效租约，并允许原子完成任务。
    private void owned() {
        // 预设锁定仍属于当前工作者的 Outbox 租约返回 true，使本例进入指定业务状态。
        when(repository.lockOwnedClaim(eq(claim), eq("worker"), any())).thenReturn(true);
        // 预设原子标记任务完成返回 true，使本例进入指定业务状态。
        when(repository.complete(eq(claim), eq("worker"), any())).thenReturn(true);
    }
}
