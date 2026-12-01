// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入ProductIndexFailure，用于增量索引允许持久化的错误码，并明确哪些故障可以自动重试。
import com.example.smartmall.search.domain.ProductIndexFailure;
// 引入ProductOutboxClaim，用于商品增量事件领取凭据，随机租约令牌区分同名worker的不同领取批次，防止过期持有者确认结果。
import com.example.smartmall.search.domain.ProductOutboxClaim;
// 引入ProductOutboxRepository，用于商品增量事件与索引任务的联合存储端口，领取、续租、失败和完成必须受租约保护。
import com.example.smartmall.search.domain.ProductOutboxRepository;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入ZoneOffset，表达UTC业务时间、日期范围或持续时间。
import java.time.ZoneOffset;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入Isolation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Isolation;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

/** Short database transactions only; remote Embedding and ES calls must run outside this service. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 校验worker及领取凭据，在短事务内批量领取、续租或记录增量索引失败；失败重试使用有上限的指数退避。
public class ProductOutboxLeaseService {
    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final ProductOutboxRepository repository;

    // 注入ProductOutboxLeaseService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductOutboxLeaseService(ProductOutboxRepository repository) {
        // 保存当前业务的SQL存储端口，供该对象后续业务步骤使用。
        this.repository = repository;
    }

    // 使用读已提交隔离以观察已提交的权限撤销和状态更新。
    @Transactional(isolation = Isolation.READ_COMMITTED)
    // 领取一个当前可执行任务，生成随机隔离令牌并设置租约到期时间。
    public List<ProductOutboxClaim> claim(String workerId, int limit) {
        // 取得当前worker标识：规范化worker名称并限制为1到128个字符。
        workerId = normalizeWorkerId(workerId);
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if (limit < 1 || limit > 100) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("limit must be between 1 and 100.");
        }
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        LocalDateTime now = now();
        // 返回本步骤结果：领取一个当前可执行任务，生成随机隔离令牌并设置租约到期时间。
        return repository.claimBatch(workerId, limit, 3, now, now.plusSeconds(60));
    }

    // 将当前数据库步骤放入事务，相关状态更新失败时一起回滚。
    @Transactional
    // 只有任务、worker及隔离令牌仍匹配时才延长租约。
    public void heartbeat(ProductOutboxClaim claim, String workerId) {
        // 检查领取凭据的ID、令牌和重试计数，防止无效任务进入租约存储层。
        requireClaim(claim);
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        LocalDateTime now = now();
        // 核验当前业务的SQL存储端口、独立续租调度器、当前任务的租约凭据、当前worker标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!repository.heartbeat(claim, normalizeWorkerId(workerId), now, now.plusSeconds(60))) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Product outbox lease is no longer owned by this worker.");
        }
    }

    // 将当前数据库步骤放入事务，相关状态更新失败时一起回滚。
    @Transactional
    // 在当前租约仍有效时记录固定失败原因，并按已有策略安排重试或终止任务。
    public void fail(ProductOutboxClaim claim, String workerId, ProductIndexFailure failure) {
        // 检查领取凭据的ID、令牌和重试计数，防止无效任务进入租约存储层。
        requireClaim(claim);
        // 固定任务失败原因缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if (failure == null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("failure must be specified.");
        }
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        LocalDateTime now = now();
        // 重试等待按30秒乘2的重试次数次方增长，指数最多5且等待最长900秒。
        LocalDateTime next = now.plusSeconds(Math.min(900, 30L << Math.min(claim.retryCount(), 5)));
        // 核验当前业务的SQL存储端口、当前任务的租约凭据、当前worker标识、固定任务失败原因之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!repository.fail(claim, normalizeWorkerId(workerId), failure, now, next)) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Product outbox lease is no longer owned by this worker.");
        }
    }

    // 检查领取凭据的ID、令牌和重试计数，防止无效任务进入租约存储层。
    private void requireClaim(ProductOutboxClaim claim) {
        // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
        if (claim == null || claim.outboxId() <= 0 || claim.jobId() <= 0
                || claim.leaseToken() == null || claim.leaseToken().isBlank()
                || claim.retryCount() < 0) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("A valid product outbox claim is required.");
        }
    }

    // 规范化worker名称并限制为1到128个字符。
    private String normalizeWorkerId(String workerId) {
        // 规范化去除首尾空白后的输入的首尾空白或大小写，后续按固定格式和白名单检查。
        String normalized = workerId == null ? "" : workerId.trim();
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if (normalized.isEmpty() || normalized.length() > 128) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("workerId must contain 1 to 128 characters.");
        }
        // 返回去除首尾空白后的输入。
        return normalized;
    }

    // 使用UTC得到当前数据库业务时间，避免节点本地时区影响租约。
    private LocalDateTime now() {
        // 返回本步骤结果：使用UTC得到当前数据库业务时间，避免节点本地时区影响租约。
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
