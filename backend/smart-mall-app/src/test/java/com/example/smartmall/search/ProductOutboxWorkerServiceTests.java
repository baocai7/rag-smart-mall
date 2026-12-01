// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 JUnit 的 assertEquals，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 JUnit 的 assertThrows，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 never，用于模拟依赖或核对交互。
import static org.mockito.Mockito.never;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入当前 MySQL 商品投影和扫描入口。
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
// 引入SQL 投影版本及可选公开商品视图。
import com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot;
// 引入指定代际的商品索引写入与核验服务。
import com.example.smartmall.search.application.ProductIndexingService;
// 引入Outbox 完成与目录搜索版本原子确认服务。
import com.example.smartmall.search.application.ProductOutboxCompletionService;
// 引入Outbox 领取、续租与失败退避服务。
import com.example.smartmall.search.application.ProductOutboxLeaseService;
// 引入Outbox 当前商品投影索引消费服务。
import com.example.smartmall.search.application.ProductOutboxWorkerService;
// 引入 ProductIndexExecutionException，模拟或核对失败分支的异常语义。
import com.example.smartmall.search.domain.ProductIndexExecutionException;
// 引入 ProductIndexFailure，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.ProductIndexFailure;
// 引入 WriteOutcome，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.ProductIndexStore.WriteOutcome;
// 引入Outbox 事件目标版本与租约令牌。
import com.example.smartmall.search.domain.ProductOutboxClaim;
// 引入 LocalDateTime 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDateTime;
// 引入集合或可选值工具 Optional，组织候选、查询条件和测试数据。
import java.util.Optional;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验索引消费读取当前商品版本，在租约失效或写入失败时不得确认成功。
class ProductOutboxWorkerServiceTests {
    // 把 catalog 设为 Mockito 替身，独立控制当前 MySQL 商品投影和扫描入口的返回、故障和调用次数。
    private final CatalogProductIndexQueryService catalog = mock(CatalogProductIndexQueryService.class);
    // 把 leases 设为 Mockito 替身，独立控制Outbox 领取、续租与失败退避服务的返回、故障和调用次数。
    private final ProductOutboxLeaseService leases = mock(ProductOutboxLeaseService.class);
    // 把 indexing 设为 Mockito 替身，独立控制指定代际的商品索引写入与核验服务的返回、故障和调用次数。
    private final ProductIndexingService indexing = mock(ProductIndexingService.class);
    // 把 completion 设为 Mockito 替身，独立控制Outbox 完成与目录搜索版本原子确认服务的返回、故障和调用次数。
    private final ProductOutboxCompletionService completion = mock(ProductOutboxCompletionService.class);
    // 用本例的受控依赖组装 worker，测试Outbox 当前商品投影索引消费服务的实际实现。
    private final ProductOutboxWorkerService worker = new ProductOutboxWorkerService(catalog, leases, indexing, completion);
    // 构造 claim：Outbox 事件目标版本与租约令牌，数据由本用例固定。
    private final ProductOutboxClaim claim = new ProductOutboxClaim(1, "EVENT", 2, 3, 4, "PRODUCT_UPSERT", 0,
            "token", LocalDateTime.of(2026, 10, 12, 12, 0));

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 消费旧事件时读取当前目录投影版本，再以实际核验版本完成确认。
    void projectsCurrentCatalogVersionInsteadOfStaleEventPayload() {
        // 构造 current：SQL 投影版本及可选公开商品视图，数据由本用例固定。
        var current = new CatalogProductProjectionSnapshot(3, 7, Optional.empty());
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(current)，使本例进入指定业务状态。
        when(catalog.snapshot(3)).thenReturn(Optional.of(current));
        // 预设写入并回读核验商品或知识索引返回 new ProductIndexingService.VerifiedWrite(7, WriteOutcome.APPLIED)，使本例进入指定业务状态。
        when(indexing.write(current)).thenReturn(new ProductIndexingService.VerifiedWrite(7, WriteOutcome.APPLIED));
        // 断言任务或商品状态（worker.process(claim, "worker").status()）等于 ProductOutboxWorkerService.Status.CONFIRMED。
        assertEquals(ProductOutboxWorkerService.Status.CONFIRMED, worker.process(claim, "worker").status());
        // 确认发生续期并确认当前租约。
        verify(leases).heartbeat(claim, "worker");
        // 确认发生复核快照或确认写入结果。
        verify(completion).confirm(claim, "worker", 7, WriteOutcome.APPLIED);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 模型配额故障只记录固定失败码，不得确认索引成功。
    void quotaFailureRecordsOnlyTypedFailureAndNeverConfirmsSuccess() {
        // 构造 current：SQL 投影版本及可选公开商品视图，数据由本用例固定。
        var current = new CatalogProductProjectionSnapshot(3, 4, Optional.empty());
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(current)，使本例进入指定业务状态。
        when(catalog.snapshot(3)).thenReturn(Optional.of(current));
        // 预设写入并回读核验商品或知识索引抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(indexing.write(current)).thenThrow(new ProductIndexExecutionException(ProductIndexFailure.MODEL_QUOTA_EXHAUSTED));
        // 断言固定失败类型（worker.process(claim, "worker").failure()）等于 ProductIndexFailure.MODEL_QUOTA_EXHAUSTED。
        assertEquals(ProductIndexFailure.MODEL_QUOTA_EXHAUSTED, worker.process(claim, "worker").failure());
        // 确认发生记录固定失败码与重试/终态。
        verify(leases).fail(claim, "worker", ProductIndexFailure.MODEL_QUOTA_EXHAUSTED);
        // 确认没有发生复核快照或确认写入结果。
        verify(completion, never()).confirm(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 目录投影缺失或落后事件目标时不得写 ES。
    void missingOrOlderCatalogStateNeverWritesEs() {
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.empty()，使本例进入指定业务状态。
        when(catalog.snapshot(3)).thenReturn(Optional.empty());
        // 断言任务或商品状态（worker.process(claim, "worker").status()）等于 ProductOutboxWorkerService.Status.FAILURE_RECORDED。
        assertEquals(ProductOutboxWorkerService.Status.FAILURE_RECORDED, worker.process(claim, "worker").status());
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new CatalogProductProjectionSnapshot(3, 2, Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(3)).thenReturn(Optional.of(new CatalogProductProjectionSnapshot(3, 2, Optional.empty())));
        // 断言固定失败类型（worker.process(claim, "worker").failure()）等于 ProductIndexFailure.INVALID_PRODUCT_DOCUMENT。
        assertEquals(ProductIndexFailure.INVALID_PRODUCT_DOCUMENT, worker.process(claim, "worker").failure());
        // 确认没有发生写入并回读核验商品或知识索引。
        verify(indexing, never()).write(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 完成确认阶段失去租约时传播错误，不能以旧租约另写失败确认。
    void lostLeaseDuringCompletionPropagatesWithoutFalseFailureAcknowledgement() {
        // 构造 current：SQL 投影版本及可选公开商品视图，数据由本用例固定。
        var current = new CatalogProductProjectionSnapshot(3, 4, Optional.empty());
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(current)，使本例进入指定业务状态。
        when(catalog.snapshot(3)).thenReturn(Optional.of(current));
        // 预设写入并回读核验商品或知识索引返回 new ProductIndexingService.VerifiedWrite(4, WriteOutcome.REPLAYED)，使本例进入指定业务状态。
        when(indexing.write(current)).thenReturn(new ProductIndexingService.VerifiedWrite(4, WriteOutcome.REPLAYED));
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        org.mockito.Mockito.doThrow(new IllegalStateException("lease lost"))
                .when(completion).confirm(claim, "worker", 4, WriteOutcome.REPLAYED);
        // 断言读取当前商品投影并消费索引事件会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, () -> worker.process(claim, "worker"));
        // 确认没有发生记录固定失败码与重试/终态。
        verify(leases, never()).fail(any(), any(), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // ES 写后回读成功但租约已丢失时，仍不得确认 MySQL 搜索版本。
    void lostLeaseAfterEsReadBackPreventsMysqlConfirmation() {
        // 构造 current：SQL 投影版本及可选公开商品视图，数据由本用例固定。
        var current = new CatalogProductProjectionSnapshot(3, 4, Optional.empty());
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(current)，使本例进入指定业务状态。
        when(catalog.snapshot(3)).thenReturn(Optional.of(current));
        // 预设写入并回读核验商品或知识索引返回 new ProductIndexingService.VerifiedWrite(4, WriteOutcome.APPLIED)，使本例进入指定业务状态。
        when(indexing.write(current)).thenReturn(new ProductIndexingService.VerifiedWrite(4, WriteOutcome.APPLIED));
        // 构造 checks：并发安全的测试计数器，数据由本用例固定。
        var checks = new java.util.concurrent.atomic.AtomicInteger();
        // 断言调用 会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, () -> worker.process(claim, "worker", () -> {
            // 仅当 checks.incrementAndGet() == 3 成立时执行本测试的条件分支。
            if (checks.incrementAndGet() == 3) throw new IllegalStateException("lease lost after ES");
        }));
        // 确认发生写入并回读核验商品或知识索引。
        verify(indexing).write(current);
        // 确认没有发生复核快照或确认写入结果。
        verify(completion, never()).confirm(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
        // 确认没有发生记录固定失败码与重试/终态。
        verify(leases, never()).fail(any(), any(), any());
    }
}
