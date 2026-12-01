// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入CatalogProductIndexQueryService，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
// 引入ProductIndexExecutionException，用于携带固定索引执行错误码的异常，避免将模型或传输层异常内容写入任务记录。
import com.example.smartmall.search.domain.ProductIndexExecutionException;
// 引入ProductIndexFailure，用于增量索引允许持久化的错误码，并明确哪些故障可以自动重试。
import com.example.smartmall.search.domain.ProductIndexFailure;
// 引入ProductOutboxClaim，用于商品增量事件领取凭据，随机租约令牌区分同名worker的不同领取批次，防止过期持有者确认结果。
import com.example.smartmall.search.domain.ProductOutboxClaim;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入Propagation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Propagation;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

/** Process one acquired lease using current catalog facts, never the stale event payload. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 处理已取得租约的单个商品事件；读取最新目录事实而非使用旧事件载荷，写索引后再次检查租约再确认结果。
public class ProductOutboxWorkerService {
    // 保存商品目录事实查询服务，由当前对象后续步骤读取。
    private final CatalogProductIndexQueryService catalog;
    // 保存带隔离令牌的任务租约服务，由当前对象后续步骤读取。
    private final ProductOutboxLeaseService leases;
    // 保存商品投影写入服务，由当前对象后续步骤读取。
    private final ProductIndexingService indexing;
    // 保存事件和目录投影确认服务，由当前对象后续步骤读取。
    private final ProductOutboxCompletionService completion;

    // 注入ProductOutboxWorkerService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductOutboxWorkerService(CatalogProductIndexQueryService catalog, ProductOutboxLeaseService leases,
            // 声明或传递indexing（商品投影写入服务）、completion（事件和目录投影确认服务），保持调用参数与当前业务范围一致。
            ProductIndexingService indexing, ProductOutboxCompletionService completion) {
        // 保存商品目录事实查询服务，供该对象后续业务步骤使用。
        this.catalog = catalog;
        // 保存带隔离令牌的任务租约服务，供该对象后续业务步骤使用。
        this.leases = leases;
        // 保存商品投影写入服务，供该对象后续业务步骤使用。
        this.indexing = indexing;
        // 保存事件和目录投影确认服务，供该对象后续业务步骤使用。
        this.completion = completion;
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 以最新目录事实处理一个商品事件，写入后在租约保护下确认，固定执行故障写回任务状态。
    public Result process(ProductOutboxClaim claim, String workerId) {
        // 返回本步骤结果：以最新目录事实处理一个商品事件，写入后在租约保护下确认，固定执行故障写回任务状态。
        return process(claim, workerId, () -> {
            // 线程已被取消时停止当前工作，保留调用方的中断语义。
            if (Thread.currentThread().isInterrupted()) throw new IllegalStateException("Product indexing was cancelled.");
        });
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 以最新目录事实处理一个商品事件，写入后在租约保护下确认，固定执行故障写回任务状态。
    public Result process(ProductOutboxClaim claim, String workerId, Runnable checkLease) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (claim == null || claim.productId() <= 0 || claim.aggregateVersion() < 0
                || !("PRODUCT_UPSERT".equals(claim.eventType()) || "PRODUCT_DELETE".equals(claim.eventType()))) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("A valid product outbox claim is required.");
        }
        // 只有任务、worker及隔离令牌仍匹配时才延长租约。
        leases.heartbeat(claim, workerId);
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 在当前远程或提交边界再次检查本次租约和截止时间，失效时不能继续推进。
            checkLease.run();
            // 计算并保存已验证目录或知识快照，供当前步骤的后续校验或结果组装使用。
            var snapshot = catalog.snapshot(claim.productId()).orElseThrow(
                    // 事件对应目录商品必须仍存在；否则无法可靠决定当前投影，记录非法商品文档错误。
                    () -> new ProductIndexExecutionException(ProductIndexFailure.INVALID_PRODUCT_DOCUMENT));
            // 最新目录版本不能落后于事件发生时版本，否则本次快照不具备确认依据。
            if (snapshot.version() < claim.aggregateVersion()) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ProductIndexExecutionException(ProductIndexFailure.INVALID_PRODUCT_DOCUMENT);
            }
            // A delayed delete after republishing projects the current ON_SALE version.
            // A delayed upsert after off-sale projects a tombstone with the current version.
            // 在当前远程或提交边界再次检查本次租约和截止时间，失效时不能继续推进。
            checkLease.run();
            // 计算并保存当前业务处理结果，供当前步骤的后续校验或结果组装使用。
            var result = indexing.write(snapshot);
            // 在当前远程或提交边界再次检查本次租约和截止时间，失效时不能继续推进。
            checkLease.run();
            // 在租约及当前事实仍有效时提交确认，避免把过期观察结果写成成功。
            completion.confirm(claim, workerId, result.version(), result.outcome());
            // 返回Result对象。
            return new Result(Status.CONFIRMED, null);
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (ProductIndexExecutionException exception) {
            // 在当前远程或提交边界再次检查本次租约和截止时间，失效时不能继续推进。
            checkLease.run();
            // 在当前租约仍有效时记录固定失败原因，并按已有策略安排重试或终止任务。
            leases.fail(claim, workerId, exception.failure());
            // 返回Result对象。
            return new Result(Status.FAILURE_RECORDED, exception.failure());
        }
        // Lease/database failure propagates; an expired owner must never record false success.
    }

    // 区分已经完成SQL确认，或已受租约保护记录了执行失败；后者不能当作成功。
    public enum Status { CONFIRMED, FAILURE_RECORDED }

    // 此用例返回的数据及状态标记，集合采用不可变副本。
    public record Result(Status status, ProductIndexFailure failure) { }
}
