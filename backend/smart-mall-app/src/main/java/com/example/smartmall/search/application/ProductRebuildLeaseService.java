// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入*，表达UTC业务时间、日期范围或持续时间。
import java.time.*;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 管理重建租约、逐商品预算预留和扫描检查点，执行时持续检查请求者权限、商品数量与模型调用上限。
public class ProductRebuildLeaseService {
    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final ProductRebuildRepository repository;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;
    // 注入ProductRebuildLeaseService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductRebuildLeaseService(ProductRebuildRepository repository,Clock clock){this.repository=repository;
        // 保存可注入时钟，供该对象后续业务步骤使用。
        this.clock=clock;}
    // 使用读已提交隔离以观察已提交的权限撤销和状态更新。
    @Transactional(isolation=Isolation.READ_COMMITTED)
    // 领取一个当前可执行任务，生成随机隔离令牌并设置租约到期时间。
    public Optional<ProductRebuildClaim> claim(String namespace,String owner){
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if(owner==null||owner.isBlank()||owner.length()>128)throw new IllegalArgumentException("Invalid rebuild owner.");
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        var now=now();return repository.claim(namespace,owner,UUID.randomUUID().toString(),now,now.plusSeconds(60));
    }
    // 将当前数据库步骤放入事务，相关状态更新失败时一起回滚。
    @Transactional
    // 只有任务、worker及隔离令牌仍匹配时才延长租约。
    public boolean heartbeat(ProductRebuildClaim claim){var now=now();return repository.heartbeat(claim,now,now.plusSeconds(60));}
    // 使用读已提交隔离以观察已提交的权限撤销和状态更新。
    @Transactional(isolation=Isolation.READ_COMMITTED)
    // 锁定当前租约后复核权限、扫描进度和成本预算，在付费模型调用前预留调用次数。
    public boolean reserve(ProductRebuildClaim claim,long productId,int attempts){
        // 核验商品标识、本商品模型调用次数预留上限之间的约束，条件不满足时按当前分支拒绝或处理。
        if(productId<=0||attempts<0||attempts>4)throw new IllegalArgumentException("Invalid rebuild reservation.");
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        var now=now();
        // 取得当前SQL记录：锁定路由及任务，并核验本次worker、令牌、契约与有效期仍匹配。
        var row=repository.lockOwned(claim,now);
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(row.isEmpty())return false;
        // 计算并保存当前已读取的重建任务快照，供当前步骤的后续校验或结果组装使用。
        var job=row.get();
        // 核验当前业务的SQL存储端口、当前已读取的重建任务快照、原始请求用户标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!ProductRebuildAuthorization.mayExecute(repository,job,job.requestedBy())){repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.REQUESTOR_PERMISSION_REVOKED,"FAILED",now);return false;}
        // 核验商品标识、当前已读取的重建任务快照、已处理的商品扫描游标之间的约束，条件不满足时按当前分支拒绝或处理。
        if(productId<=job.scanAfterId())throw new IllegalStateException("Rebuild cursor did not advance.");
        // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
        if(job.processedCount()>=job.maxProducts()){repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.PRODUCT_LIMIT_REACHED,"FAILED",now);return false;}
        // 检查向量元素有限、可表示为float32且不全为零，保证余弦检索输入有效。
        if(job.reservedEmbeddingCalls()>job.maxEmbeddingCalls()-attempts){repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.EMBEDDING_LIMIT_REACHED,"FAILED",now);return false;}
        // 核验本商品模型调用次数预留上限之间的约束，条件不满足时按当前分支拒绝或处理。
        if(attempts>0)repository.reserveEmbeddingCalls(job.id(),attempts,now);
        // 返回肯定结果。
        return true;
    }
    // 使用读已提交隔离以观察已提交的权限撤销和状态更新。
    @Transactional(isolation=Isolation.READ_COMMITTED)
    // 在当前任务所有权下记录已完成商品及版本，并推进扫描游标。
    public boolean checkpoint(ProductRebuildClaim claim,long productId,long version){
        // 核验商品标识、商品或索引版本之间的约束，条件不满足时按当前分支拒绝或处理。
        if(productId<=0||version<0||version==Long.MAX_VALUE)throw new IllegalArgumentException("Invalid rebuild checkpoint.");
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        var now=now();
        // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
        if(repository.lockOwned(claim,now).isEmpty())return false;
        // 在当前任务所有权下记录已完成商品及版本，并推进扫描游标。
        repository.checkpoint(claim.job().id(),productId,version,now);
        // 返回肯定结果。
        return true;
    }
    // 使用读已提交隔离以观察已提交的权限撤销和状态更新。
    @Transactional(isolation=Isolation.READ_COMMITTED)
    // 本批结束时释放租约，根据是否全部扫描完成转入READY或保留BUILDING。
    public boolean release(ProductRebuildClaim claim,boolean ready){
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        var now=now();
        // 取得当前SQL记录：锁定路由及任务，并核验本次worker、令牌、契约与有效期仍匹配。
        var row=repository.lockOwned(claim,now);
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(row.isEmpty())return false;
        // 计算并保存当前已读取的重建任务快照，供当前步骤的后续校验或结果组装使用。
        var job=row.get();
        // 核验当前业务的SQL存储端口、当前已读取的重建任务快照、原始请求用户标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!ProductRebuildAuthorization.mayExecute(repository,job,job.requestedBy())){repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.REQUESTOR_PERMISSION_REVOKED,"FAILED",now);return false;}
        // 本批结束时释放租约，根据是否全部扫描完成转入READY或保留BUILDING。
        repository.release(job.id(),ready,now);
        // 返回肯定结果。
        return true;
    }
    // 使用读已提交隔离以观察已提交的权限撤销和状态更新。
    @Transactional(isolation=Isolation.READ_COMMITTED)
    // 在当前租约仍有效时记录固定失败原因，并按已有策略安排重试或终止任务。
    public boolean fail(ProductRebuildClaim claim,ProductRebuildFailure code){var now=now();
        // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
        if(repository.lockOwned(claim,now).isEmpty())return false;
        // 传递当前已读取的重建任务快照、索引命名空间、业务标识，用于当前结果组装或下一步核验。
        return repository.terminate(claim.job().namespace(),claim.job().id(),code,"FAILED",now);}
    // 声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 检查定点修复引用的已发布源任务仍与当前代际及模型契约一致。
    public boolean repairSourceVerified(ProductRebuildJob job){
        // 返回本步骤结果：检查定点修复引用的已发布源任务仍与当前代际及模型契约一致。
        return job.isRepair()&&repository.publishedGeneration(job.namespace(),job.sourceGeneration())
                // 过滤缺失或不符合当前条件的数据，避免非法投影进入最终结果。
                .filter(source->source.id()==job.repairSourceJobId()&&source.embeddingDimensions()==job.embeddingDimensions()
                        &&Objects.equals(source.contractFingerprint(),job.contractFingerprint())).isPresent();
    }
    // 声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 检查定点修复目标商品已进入本次重建清单。
    public boolean repairTargetSeen(ProductRebuildJob job){return repository.hasItem(job.id(),job.repairProductId());}
    // 使用UTC得到当前数据库业务时间，避免节点本地时区影响租约。
    private LocalDateTime now(){return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);}
}
