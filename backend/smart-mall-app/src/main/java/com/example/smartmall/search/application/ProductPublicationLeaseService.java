// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入CatalogProductIndexQueryService，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
// 引入ProductSearchVersionService，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.ProductSearchVersionService;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入TraceIdGenerator，生成或获取可跨步骤关联的追踪标识。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入*，表达UTC业务时间、日期范围或持续时间。
import java.time.*;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

/** Short, fenced SQL transactions. Alias/network work belongs to the executor. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 在短SQL事务内领取发布租约、检查切换许可并逐批确认投影；若ES已切换则继续安全对账直至发布完成。
public class ProductPublicationLeaseService {
    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final ProductRebuildRepository repository;
    // 保存目录投影版本确认服务，由当前对象后续步骤读取。
    private final ProductSearchVersionService versions;
    // 保存商品目录事实查询服务，由当前对象后续步骤读取。
    private final CatalogProductIndexQueryService catalog;
    // 保存追踪标识生成器，由当前对象后续步骤读取。
    private final TraceIdGenerator traces;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;
    // 注入ProductPublicationLeaseService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductPublicationLeaseService(ProductRebuildRepository repository,ProductSearchVersionService versions,
            // 声明或传递catalog（商品目录事实查询服务）、traces（追踪标识生成器）、clock（可注入时钟），保持调用参数与当前业务范围一致。
            CatalogProductIndexQueryService catalog,TraceIdGenerator traces,Clock clock){
        // 保存当前业务的SQL存储端口、目录投影版本确认服务、商品目录事实查询服务、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.repository=repository;
        // 保存目录投影版本确认服务、商品目录事实查询服务、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.versions=versions;
        // 保存商品目录事实查询服务、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.catalog=catalog;
        // 保存追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.traces=traces;
        // 保存可注入时钟，供该对象后续业务步骤使用。
        this.clock=clock;
    }
    // 使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    // 领取一个当前可执行任务，生成随机隔离令牌并设置租约到期时间。
    public Optional<ProductPublicationClaim> claim(String namespace,String owner){
        // 先区分缺失值与已提供值，仅对已提供的可选条件执行后续处理。
        if(owner==null||owner.isBlank()||owner.length()>128)throw new IllegalArgumentException("Invalid publication owner.");
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        var now=now();return repository.claimPublication(namespace,owner,UUID.randomUUID().toString(),now,now.plusSeconds(60));
    }
    // 事务最长5秒。
    @Transactional(timeout=5)
    // 只有任务、worker及隔离令牌仍匹配时才延长租约。
    public boolean heartbeat(ProductPublicationClaim claim){var now=now();return repository.heartbeatPublication(claim,now,now.plusSeconds(60));}
    // 声明只读访问；事务最长5秒。
    @Transactional(readOnly=true,timeout=5)
    // 按商品游标读取有界重建清单，可只读取尚未确认的条目。
    public List<ProductRebuildRepository.Item> items(long jobId,long afterId){return List.copyOf(repository.items(jobId,afterId,100,false));}
    // 声明只读访问；事务最长5秒。
    @Transactional(readOnly=true,timeout=5)
    // 检查重建清单实际行数与任务已处理计数一致。
    public boolean manifestMatches(ProductRebuildJob job){return repository.itemCount(job.id())==job.processedCount();}
    // 使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    // 在切换ES别名前锁定发布凭据，并复核源代际与发布授权者当前权限。
    public boolean permitSwitch(ProductPublicationClaim claim){
        // 取得state：锁定路由和发布任务，校验源/目标代际关系以及发布授权者、租约和契约。
        var state=repository.lockPublication(claim,now());
        // 返回本步骤结果：在切换ES别名前锁定发布凭据，并复核源代际与发布授权者当前权限。
        return state.isPresent()&&state.get().activeGeneration()==claim.job().sourceGeneration()
                &&ProductRebuildAuthorization.mayExecute(repository,claim.job(),claim.publishedBy());
    }
    // 使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    // 在已经确认ES指向目标代际后推进SQL路由；此时权限撤销不能阻止安全对账。
    public boolean activate(ProductPublicationClaim claim){
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        var now=now();
        // 取得state：锁定路由和发布任务，校验源/目标代际关系以及发布授权者、租约和契约。
        var state=repository.lockPublication(claim,now);
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(state.isEmpty())return false;
        // Actual alias already targets the new generation. Revocation must not prevent safety reconciliation.
        // 核验当前活跃代际、当前任务的租约凭据、当前已读取的重建任务快照、来源代际之间的约束，条件不满足时按当前分支拒绝或处理。
        if(state.get().activeGeneration()==claim.job().sourceGeneration())repository.activatePublication(claim,now);
        // 返回肯定结果。
        return true;
    }
    // 使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    // 每批确认最多20条商品投影版本并标记清单；全部确认后将任务置为PUBLISHED并写审计。
    public boolean acknowledgeBatch(ProductPublicationClaim claim){
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        var now=now();
        // 取得state：锁定路由和发布任务，校验源/目标代际关系以及发布授权者、租约和契约。
        var state=repository.lockPublication(claim,now);
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(state.isEmpty()||state.get().activeGeneration()!=claim.job().targetGeneration())return false;
        // 取得本次有界批次：按商品游标读取有界重建清单，可只读取尚未确认的条目。
        var batch=repository.items(claim.job().id(),0,20,true);
        // 遍历本批任务或文档，逐项处理并保持当前批次的业务约束。
        for(var item:batch){
            // 读取当前商品投影版本；若商品已真正移除则以审计记录清单缺失，而不是臆造确认版本。
            var current=catalog.projectionVersion(item.productId());
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(current.isEmpty())repository.audit(claim.publishedBy(),traces.next(),claim.job().id(),"PRODUCT_REBUILD_ITEM_ABSENT","{\"productId\":\""+item.productId()+"\",\"projectedVersion\":"+item.projectedVersion()+"}");
            // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
            else if(!versions.acknowledge(item.productId(),item.projectedVersion()))throw new IllegalStateException("Catalog projection could not be safely acknowledged.");
            // 将已完成目录版本确认的商品清单条目标记为已确认。
            repository.acknowledgeItem(claim.job().id(),item.productId(),now);
        }
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(!repository.items(claim.job().id(),0,1,true).isEmpty())return false;
        // 只有清单数量一致且全部确认后，才将发布任务置为PUBLISHED并释放租约。
        repository.finishPublication(claim,now);
        // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
        repository.audit(claim.publishedBy(),traces.next(),claim.job().id(),"PRODUCT_REBUILD_PUBLISHED","{\"targetGeneration\":"+claim.job().targetGeneration()+",\"processedProducts\":"+claim.job().processedCount()+"}");
        // 返回肯定结果。
        return true;
    }
    // 使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
    // 保持操作尚未确定的状态，记录固定原因并安排下次对账或重试。
    public void defer(ProductPublicationClaim claim,ProductPublicationFailure code){
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        var now=now();
        // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
        if(repository.lockPublication(claim,now).isPresent())repository.deferPublication(claim,code,now.plusSeconds(30),now);
    }
    // 使用UTC得到当前数据库业务时间，避免节点本地时区影响租约。
    private LocalDateTime now(){return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);}
}
