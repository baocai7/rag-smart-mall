// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入IdWorker，生成持久化任务或审计主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
// 引入*，生成或获取可跨步骤关联的追踪标识。
import com.example.smartmall.shared.trace.*;
// 引入*，表达UTC业务时间、日期范围或持续时间。
import java.time.*;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入DataAccessException，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.DataAccessException;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入TransactionException，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.TransactionException;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

/** SQL-only fenced state changes. No Elasticsearch or model operations may occur here. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
@Transactional(isolation=Isolation.READ_COMMITTED,timeout=5)
// 只在短SQL事务内处理清理任务的权限、幂等、租约、删除次数预留、审计与状态流转；远程索引操作由执行器完成。
public class ProductCleanupTaskService {
    // 保存清理任务状态服务或仓储，由当前对象后续步骤读取。
    private final ProductCleanupRepository tasks;
    // 保存商品重建历史仓储，由当前对象后续步骤读取。
    private final ProductRebuildRepository history;
    // 保存带最新权限的SQL快照服务，由当前对象后续步骤读取。
    private final ProductIndexCleanupSnapshotService snapshots;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;
    // 保存追踪标识生成器，由当前对象后续步骤读取。
    private final TraceIdGenerator traces;
    // 注入ProductCleanupTaskService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductCleanupTaskService(ProductCleanupRepository tasks,ProductRebuildRepository history,ProductIndexCleanupSnapshotService snapshots,ProductSearchIndexProvisioner indexes,Clock clock,TraceIdGenerator traces){this.tasks=tasks;
        // 保存商品重建历史仓储、带最新权限的SQL快照服务、索引契约与代际管理服务、可注入时钟、追踪标识生成器，供该对象后续业务步骤使用。
        this.history=history;
        // 保存带最新权限的SQL快照服务、索引契约与代际管理服务、可注入时钟、追踪标识生成器，供该对象后续业务步骤使用。
        this.snapshots=snapshots;
        // 保存索引契约与代际管理服务、可注入时钟、追踪标识生成器，供该对象后续业务步骤使用。
        this.indexes=indexes;
        // 保存可注入时钟、追踪标识生成器，供该对象后续业务步骤使用。
        this.clock=clock;
        // 保存追踪标识生成器，供该对象后续业务步骤使用。
        this.traces=traces;}
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 同一用户及幂等键必须具有相同请求内容，否则拒绝重放旧任务。
    public Optional<ProductCleanupTask> replay(ProductCleanupCommand c,String hash){
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if(c==null||hash==null||hash.isBlank())throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=snapshots.currentActor();
            // 取得found：按用户与请求幂等键查找既有任务。
            var found=tasks.findRequest(actor,c.requestId());
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);return found.map(t->{same(t,hash);return t;});
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 在命名空间锁与当前权限下创建清理任务；确认索引UUID及候选快照仍有效后才持久化授权。
    public ProductCleanupTask create(ProductCleanupCommand c,String hash,ProductIndexCleanupService.Review review){
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if(c==null||hash==null||hash.isBlank()||review==null)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 用户必须与预览主体相同，并先取得命名空间锁，防止代际变化与创建授权并发交错。
            long actor=snapshots.currentActor();
            // 取得索引命名空间：从当前部署商品索引契约读取命名空间。
            String ns=namespace();
            // 核验当前操作用户标识、已验证目录或知识快照、清理任务状态服务或仓储、索引命名空间之间的约束，条件不满足时按当前分支拒绝或处理。
            if(actor!=review.snapshot().actor()||!tasks.lockNamespace(ns))throw conflict();
            // 取得相同幂等请求键的既有任务：按用户与请求幂等键查找既有任务。
            var existing=tasks.findRequest(actor,c.requestId());
            // 同一请求键已存在时核对哈希，权限复查后重放该任务，不能重复授权。
            if(existing.isPresent()){same(existing.get(),hash);
                // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
                recheck(actor);return existing.get();}
            // 输入中的来源任务、精确索引名、UUID和候选指纹必须与当前预览完全一致。
            var candidate=review.candidate();
            // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
            if(c.sourceJobId()!=review.snapshot().jobs().getFirst().id()||!c.physicalIndex().equals(candidate.physicalIndex())||!c.indexUuid().equals(candidate.indexUuid())||!c.candidateFingerprint().equals(candidate.candidateFingerprint()))throw conflict();
            // 再次确认SQL保护快照，且同一代际/UUID不能已有另一清理任务。
            confirm(review,false);
            // 核对目标仍是原授权UUID且未挂接受保护别名，避免同名索引重建后误操作新实例。
            if(tasks.incarnation(ns,candidate.generation(),candidate.indexUuid()).isPresent())throw conflict();
            // 创建PENDING任务，固定请求者、当前授权者、精确UUID、维度和指纹，尝试数从0开始。
            long id=IdWorker.getId();
            // 计算当前UTC时间，使用已经校验过的当前批次或快照字段。
            var now=now();
            // 计算清理任务快照，使用已经校验过的当前批次或快照字段。
            var t=new ProductCleanupTask(id,"PC-"+id,ns,c.sourceJobId(),actor,actor,hash,candidate.generation(),review.snapshot().jobs().getFirst().embeddingDimensions(),candidate.indexUuid(),candidate.candidateFingerprint(),"PENDING",0,0,null,null,null,null,null,now,null,null);
            // 把任务和清理申请审计一起写入当前事务。
            tasks.insert(t,c.requestId(),now);
            // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
            audit(actor,id,"PRODUCT_INDEX_CLEANUP_REQUESTED","{\"sourceJobId\":\""+c.sourceJobId()+"\",\"generation\":"+t.generation()+",\"indexUuid\":\""+t.indexUuid()+"\"}");
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);return tasks.find(id,ns).orElseThrow();
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 取得当前具备清理维护权限的登录用户。
    public long authenticatedActor(){return snapshots.currentActor();}
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 在当前权限与命名空间范围内读取任务详情。
    public ProductCleanupTask detail(long id){
        // 核验业务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(id<=0)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=snapshots.currentActor();
            // 取得found：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
            var found=tasks.find(id,namespace());
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);return found.orElseThrow(()->notFound());
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 校验分页参数并查询当前权限范围内的任务或日志。
    public List<ProductCleanupTask> list(Long cursor,int limit){
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(cursor!=null&&cursor<=0||limit<1||limit>20)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=snapshots.currentActor();
            // 取得SQL查询结果行：校验分页参数并查询当前权限范围内的任务或日志。
            var rows=tasks.list(namespace(),cursor,limit+1);
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回SQL查询结果行。
            return rows;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 要求任务尚可取消并保持明确授权范围，写入取消终态和审计。
    public ProductCleanupTask cancel(long id){
        // 核验业务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(id<=0)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=snapshots.currentActor();
            // 取得found：按任务ID及命名空间加行锁，后续状态迁移在同一事务内完成。
            var found=tasks.lock(id,namespace());
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw notFound();}
            // 计算并保存当前SQL记录，供当前步骤的后续校验或结果组装使用。
            var row=found.get();
            // 已取消任务允许相同取消请求重放，但仍需复核当前操作权限。
            if(row.status().equals("CANCELLED")){recheck(actor);return row;}
            // 只有未发起过删除的PENDING、DELETING或REVIEW_REQUIRED任务可取消，不能回撤已发生的外部动作。
            if(!Set.of("PENDING","DELETING","REVIEW_REQUIRED").contains(row.status())||row.deleteAttempts()!=0)throw conflict();
            // 结束或取消尚未完成的异步/心跳任务，避免请求结束后继续占用资源。
            tasks.cancel(id,now());
            // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
            audit(actor,id,"PRODUCT_INDEX_CLEANUP_CANCELLED","{}");
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回本步骤结果：要求任务尚可取消并保持明确授权范围，写入取消终态和审计。
            return find(id);
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 在重新复核候选后更新授权者和预览指纹，重置本轮重试计数并重新排队。
    public ProductCleanupTask resume(long id,ProductIndexCleanupService.Review review){
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if(id<=0||review==null)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=snapshots.currentActor();
            // 核验当前操作用户标识、已验证目录或知识快照、清理任务状态服务或仓储、索引命名空间之间的约束，条件不满足时按当前分支拒绝或处理。
            if(actor!=review.snapshot().actor()||!tasks.lockNamespace(namespace()))throw conflict();
            // 取得found：按任务ID及命名空间加行锁，后续状态迁移在同一事务内完成。
            var found=tasks.lock(id,namespace());
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw notFound();}
            // 计算并保存当前SQL记录，供当前步骤的后续校验或结果组装使用。
            var row=found.get();
            // 只允许待复核或已取消任务重新授权，并要求仍是同一来源重建任务。
            if(!Set.of("REVIEW_REQUIRED","CANCELLED").contains(row.status())||row.sourceJobId()!=review.snapshot().jobs().getFirst().id())throw conflict();
            // 重新确认保护快照与删除资格，且物理索引名和原UUID不得变成新的实例。
            confirm(review,false);
            // 核对目标仍是原授权UUID且未挂接受保护别名，避免同名索引重建后误操作新实例。
            if(!row.indexUuid().equals(review.candidate().indexUuid())||!row.index().physicalIndexName().equals(review.candidate().physicalIndex()))throw conflict();
            // 在重新复核候选后更新授权者和预览指纹，重置本轮重试计数并重新排队。
            tasks.resume(id,actor,review.candidate().candidateFingerprint(),now());
            // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
            audit(actor,id,"PRODUCT_INDEX_CLEANUP_REAUTHORIZED","{\"generation\":"+row.generation()+"}");
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);return find(id);
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 领取一个当前可执行任务，生成随机隔离令牌并设置租约到期时间。
    public Optional<ProductCleanupClaim> claim(String owner){if(owner==null||owner.isBlank()||owner.length()>128)throw invalid();
        // 取得当前UTC时间，作为本次条件更新、租约和审计的统一时间基准。
        var now=now();
        // 传递索引命名空间，用于当前结果组装或下一步核验。
        return tasks.claim(namespace(),owner,UUID.randomUUID().toString(),now,now.plusSeconds(60));}
    // 只有任务、worker及隔离令牌仍匹配时才延长租约。
    public boolean heartbeat(ProductCleanupClaim c){var now=now();return tasks.heartbeat(c,now,now.plusSeconds(60));}
    // 在命名空间和任务锁下复核候选与授权，删除前预留一次尝试并写审计。
    public boolean permit(ProductCleanupClaim claim,ProductIndexCleanupService.Review review){
        // 先锁命名空间，再锁定仍归本次令牌持有的任务；失租直接返回false。
        if(!tasks.lockNamespace(namespace()))throw conflict();
        // 取得当前SQL记录：锁定仍匹配任务、授权者、worker、令牌及有效期的清理记录。
        var row=tasks.owned(claim,now());
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(row.isEmpty())return false;
        // 计算并保存清理任务快照，供当前步骤的后续校验或结果组装使用。
        var t=row.get();
        // 每轮最多3次自动删除尝试，累计计数也不能溢出；超限进入待复核而不是无限重试。
        if(t.retryAttempts()>=3||t.deleteAttempts()==Integer.MAX_VALUE){required(t,ProductCleanupFailure.DELETE_RETRY_LIMIT);return false;}
        // 复核当前授权者和来源任务与预览一致，然后以授权者身份确认最新保护事实。
        if(t.authorizedBy()!=review.snapshot().actor()||t.sourceJobId()!=review.snapshot().jobs().getFirst().id())throw conflict();
        // 在租约及当前事实仍有效时提交确认，避免把过期观察结果写成成功。
        confirm(review,true);
        // 删除目标UUID和代际必须继续与已持久化授权匹配。
        if(!review.candidate().indexUuid().equals(t.indexUuid())||review.candidate().generation()!=t.generation())throw conflict();
        // 真正发起远程删除前先预留尝试数并写审计，避免重试漏计已经发出的动作。
        tasks.attempt(t.id(),now());
        // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
        audit(t.authorizedBy(),t.id(),"PRODUCT_INDEX_CLEANUP_DELETE_ATTEMPT","{\"generation\":"+t.generation()+",\"attempt\":"+(t.deleteAttempts()+1)+"}");
        // 返回肯定结果。
        return true;
    }
    // 只允许当前租约持有者写COMPLETED，并把确定删除结果与尝试次数审计记录在同一事务。
    public boolean complete(ProductCleanupClaim c,ProductIndexRemoval.Result outcome){var row=tasks.owned(c,now());
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(row.isEmpty())return false;
        // 只在租约仍有效时确认任务结果并清除租约状态。
        tasks.complete(c.task().id(),outcome,now());
        // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
        audit(row.get().authorizedBy(),c.task().id(),"PRODUCT_INDEX_CLEANUP_COMPLETED","{\"outcome\":\""+outcome.name()+"\",\"deleteAttempts\":"+row.get().deleteAttempts()+"}");return true;}
    // 只有当前租约仍有效时将任务转入待人工复核状态。
    public boolean reviewRequired(ProductCleanupClaim c,ProductCleanupFailure reason){var row=tasks.owned(c,now());
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(row.isEmpty())return false;
        // 写入固定待复核原因并审计，使自动清理暂停。
        required(row.get(),reason);return true;}
    // 当前租约仍有效时记录固定原因并延后30秒重试，释放旧租约等待重新领取。
    public boolean defer(ProductCleanupClaim c,ProductCleanupFailure code){if(tasks.owned(c,now()).isEmpty())return false;
        // 保持操作尚未确定的状态，记录固定原因并安排下次对账或重试。
        tasks.defer(c.task().id(),code.name(),now().plusSeconds(30),now());return true;}
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 查找已有缺失对账确认，只有确认哈希一致时才重放成功结果。
    public Optional<ProductCleanupTask> reconciliationReplay(long id,String hash){
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if(id<=0||hash==null||hash.isBlank())throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=snapshots.currentActor();
            // 取得found：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
            var found=tasks.find(id,namespace());
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw notFound();}
            // 计算并保存清理任务快照，供当前步骤的后续校验或结果组装使用。
            var t=found.get();
            // 仅COMPLETED任务可能重放缺失对账，其他状态返回未命中幂等结果。
            if(!t.status().equals("COMPLETED")){recheck(actor);
                // 返回无可用记录，调用方不能把缺失任务当作已持有有效租约。
                return Optional.empty();}
            // 核对该完成确实来自原UUID缺失对账，且审计中的确认哈希与本次一致。
            validateReconciliationReplay(t,hash);
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回明确存在的当前结果，保留Optional的缺失语义。
            return Optional.of(t);
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 以最新观察确认原UUID缺失，在SQL事务中结束清理任务并写入可重放审计。
    public ProductCleanupTask reconcile(ProductCleanupTask observed,ProductIndexInventory.Observation observation,String hash){
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if(observed==null||observation==null||hash==null||hash.isBlank())throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=snapshots.currentActor();
            // 取得found：按任务ID及命名空间加行锁，后续状态迁移在同一事务内完成。
            var found=tasks.lock(observed.id(),namespace());
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw notFound();}
            // 计算并保存当前SQL记录，供当前步骤的后续校验或结果组装使用。
            var row=found.get();
            // 已完成的同一缺失确认按审计哈希幂等重放，不能用不同观察覆盖既有结论。
            if(row.status().equals("COMPLETED")){validateReconciliationReplay(row,hash);
                // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
                recheck(actor);return row;}
            // 仅待复核/已取消且SQL快照未变化的任务可对账；原UUID仍存在时拒绝确认缺失。
            if(!Set.of("REVIEW_REQUIRED","CANCELLED").contains(row.status())||!row.equals(observed)||observation.present()&&row.indexUuid().equals(observation.indexUuid()))throw conflict();
            // 记录原授权UUID已不存在，不调用ES删除接口，也不授权删除新UUID实例。
            tasks.complete(row.id(),ProductIndexRemoval.Result.ABSENT_CONFIRMED,now());
            // 审计中实际观察UUID为空时写JSON null，有值时写明确UUID字符串。
            String observedUuid=observation.present()?"\""+observation.indexUuid()+"\"":"null";
            // 审计限定ORIGINAL_UUID作用域，并记录缺失或UUID替换原因、观察UUID、确认哈希和原尝试数。
            audit(actor,row.id(),"PRODUCT_INDEX_CLEANUP_RECONCILED","{\"scope\":\"ORIGINAL_UUID\",\"reason\":\""+(observation.present()?"UUID_REPLACED":"INDEX_ABSENT")+"\",\"observedIndexUuid\":"+observedUuid+",\"confirmationHash\":\""+hash+"\",\"reservedDeleteAttempts\":"+row.deleteAttempts()+"}");
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 传递业务标识，用于当前结果组装或下一步核验。
            return find(row.id());
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 只有ABSENT_CONFIRMED且最近缺失对账审计哈希相同才允许重放完成结果。
    private void validateReconciliationReplay(ProductCleanupTask row,String hash){if(!"ABSENT_CONFIRMED".equals(row.outcome())||tasks.reconciliationHash(row.id()).filter(hash::equals).isEmpty())throw conflict();}
    // 写入固定待复核原因并审计，使自动清理暂停。
    private void required(ProductCleanupTask t,ProductCleanupFailure reason){tasks.review(t.id(),reason.name(),now());
        // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
        audit(t.authorizedBy(),t.id(),"PRODUCT_INDEX_CLEANUP_REVIEW_REQUIRED","{\"reason\":\""+reason.name()+"\"}");}
    // 依调用来源复核主体权限，锁定来源重建任务并要求原快照未变、候选仍合格。
    private void confirm(ProductIndexCleanupService.Review review,boolean worker){if(worker)snapshots.confirmForActor(review.snapshot());else snapshots.confirm(review.snapshot());
        // 取得已确认非空批次中的首个original，沿用查询或召回返回顺序。
        var original=review.snapshot().jobs().getFirst();
        // 取得locked：对指定命名空间的重建任务加行锁。
        var locked=history.lockJob(original.id(),namespace()).orElseThrow(()->conflict());
        // 核验从MySQL核验通过的商品卡片表之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!locked.equals(original)||!review.candidate().eligible())throw conflict();}
    // 检查幂等请求哈希一致，禁止同一请求键复用给不同清理范围。
    private void same(ProductCleanupTask t,String hash){if(!t.namespace().equals(namespace())||!t.requestHash().equals(hash))throw conflict();}
    // 根据明确导购条件召回向量候选，并用当前目录事实复核资格。
    private ProductCleanupTask find(long id){return tasks.find(id,namespace()).orElseThrow(()->notFound());}
    // 从当前部署商品索引契约读取命名空间。
    private String namespace(){return indexes.configuredContract().indexPrefix();}
    // 使用UTC得到当前数据库业务时间，避免节点本地时区影响租约。
    private LocalDateTime now(){return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);}
    // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
    private void audit(long actor,long id,String action,String json){tasks.audit(actor,TraceContext.currentTraceId().orElseGet(traces::next),id,action,json);}
    // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
    private void recheck(long actor){if(snapshots.currentActor()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");}
    // 构造状态已变化错误，提示调用方刷新当前预览或任务后重试。
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Cleanup task, index identity or generations changed; refresh and retry.");}
    // 构造输入校验失败错误，拒绝不符合此入口约定的操作。
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup task request.");}
    // 返回固定资源未找到错误，调用前仍复核当前主体权限以避免信息泄露。
    private ApiException notFound(){return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Cleanup task was not found.");}
    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index cleanup admission is temporarily unavailable.");}
}
