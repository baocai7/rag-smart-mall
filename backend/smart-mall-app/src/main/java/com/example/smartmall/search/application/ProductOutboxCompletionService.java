// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入ProductSearchVersionService，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.ProductSearchVersionService;
// 引入WriteOutcome，提供当前搜索实现需要的WriteOutcome类型契约。
import com.example.smartmall.search.domain.ProductIndexStore.WriteOutcome;
// 引入ProductOutboxClaim，用于商品增量事件领取凭据，随机租约令牌区分同名worker的不同领取批次，防止过期持有者确认结果。
import com.example.smartmall.search.domain.ProductOutboxClaim;
// 引入ProductOutboxRepository，用于商品增量事件与索引任务的联合存储端口，领取、续租、失败和完成必须受租约保护。
import com.example.smartmall.search.domain.ProductOutboxRepository;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入ZoneOffset，表达UTC业务时间、日期范围或持续时间。
import java.time.ZoneOffset;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

/** Confirm verified ES writes and the catalog version in a single short database transaction. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 在同一个短事务中锁定仍归当前worker持有的事件租约，确认目录投影版本，再将增量索引任务和事件标记完成。
public class ProductOutboxCompletionService {
    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final ProductOutboxRepository repository;
    // 保存商品目录事实查询服务，由当前对象后续步骤读取。
    private final ProductSearchVersionService catalog;

    // 注入ProductOutboxCompletionService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductOutboxCompletionService(ProductOutboxRepository repository, ProductSearchVersionService catalog) {
        // 保存当前业务的SQL存储端口，供该对象后续业务步骤使用。
        this.repository = repository;
        // 保存商品目录事实查询服务，供该对象后续业务步骤使用。
        this.catalog = catalog;
    }

    // 将当前数据库步骤放入事务，相关状态更新失败时一起回滚。
    @Transactional
    // 在租约及当前事实仍有效时提交确认，避免把过期观察结果写成成功。
    public void confirm(ProductOutboxClaim claim, String workerId, long appliedVersion, WriteOutcome outcome) {
        // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
        if (claim == null || claim.outboxId() <= 0 || claim.jobId() <= 0 || claim.productId() <= 0
                || claim.aggregateVersion() < 0 || claim.leaseToken() == null || claim.leaseToken().isBlank()
                || appliedVersion < claim.aggregateVersion() || appliedVersion == Long.MAX_VALUE || outcome == null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("A valid claim and verified write result are required.");
        }
        // 规范化租约持有worker标识的首尾空白或大小写，后续按固定格式和白名单检查。
        String owner = workerId == null ? "" : workerId.trim();
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if (owner.isEmpty() || owner.length() > 128) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("workerId must contain 1 to 128 characters.");
        }
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
        if (!repository.lockOwnedClaim(claim, owner, now)) { throw leaseConflict(); }
        // STALE means ES already has a newer document. Do not invent its exact confirmed version.
        // 核验本次操作结果、商品目录事实查询服务、当前任务的租约凭据、商品标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if (outcome != WriteOutcome.STALE && !catalog.acknowledge(claim.productId(), appliedVersion)) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Product projection version cannot be confirmed against catalog facts.");
        }
        // 核验当前业务的SQL存储端口、当前任务的租约凭据、租约持有worker标识、当前UTC时间之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!repository.complete(claim, owner, LocalDateTime.now(ZoneOffset.UTC))) { throw leaseConflict(); }
    }

    // 构造租约已失去所有权的错误，阻止过期worker确认成功。
    private IllegalStateException leaseConflict() {
        // 返回IllegalStateException对象。
        return new IllegalStateException("Product outbox lease is no longer owned by this worker.");
    }
}
