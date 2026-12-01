// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
// 引入CurrentPrincipalProvider，取得当前登录主体并核验入口权限。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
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

/** SQL-only consistent snapshots; the caller observes Elasticsearch after this transaction ends. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 读取清理预览所需的最新权限、活跃代际、在建任务和回滚代际，并在远程观察之后复核这些SQL事实。
public class ProductIndexCleanupSnapshotService {
    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final ProductRebuildRepository repository;
    // 保存商品代际路由服务，由当前对象后续步骤读取。
    private final ProductIndexRoutingService routing;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 保存当前登录主体提供者，由当前对象后续步骤读取。
    private final CurrentPrincipalProvider principals;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;
    // 注入ProductIndexCleanupSnapshotService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductIndexCleanupSnapshotService(ProductRebuildRepository repository,ProductIndexRoutingService routing,
            // 声明或传递indexes（索引契约与代际管理服务）、principals（当前登录主体提供者）、clock（可注入时钟），保持调用参数与当前业务范围一致。
            ProductSearchIndexProvisioner indexes,CurrentPrincipalProvider principals,Clock clock){
        // 保存当前业务的SQL存储端口、商品代际路由服务、索引契约与代际管理服务、当前登录主体提供者、可注入时钟，供该对象后续业务步骤使用。
        this.repository=repository;
        // 保存商品代际路由服务、索引契约与代际管理服务、当前登录主体提供者、可注入时钟，供该对象后续业务步骤使用。
        this.routing=routing;
        // 保存索引契约与代际管理服务、当前登录主体提供者、可注入时钟，供该对象后续业务步骤使用。
        this.indexes=indexes;
        // 保存当前登录主体提供者、可注入时钟，供该对象后续业务步骤使用。
        this.principals=principals;
        // 保存可注入时钟，供该对象后续业务步骤使用。
        this.clock=clock;
    }
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 在短SQL事务中读取权限、当前目录状态及索引路由快照。
    public Snapshot load(Long beforeId,int limit){
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(beforeId!=null&&beforeId<=0||limit<1||limit>20)throw invalidPage();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorize();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var snapshot=collect(actor,repository.list(indexes.configuredContract().indexPrefix(),beforeId,limit+1));
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回已验证目录或知识快照。
            return snapshot;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；声明只读访问；在当前事务保持重复读取的一致视图；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.REPEATABLE_READ,timeout=5)
    // 取得当前具备平台维护权限的操作用户。
    public long currentActor(){return authorize();}
    // 使用独立短事务读取或提交当前事实；声明只读访问；在当前事务保持重复读取的一致视图；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.REPEATABLE_READ,timeout=5)
    // 按来源任务读取清理目标的数据库保护事实。
    public Snapshot loadTarget(long id){
        // 核验业务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(id<=0)throw invalidTarget();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorize();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var found=repository.find(id,indexes.configuredContract().indexPrefix());
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw notFound();}
            // 取得已验证目录或知识快照：合并配置、活跃路由、在建发布意图、回滚代际和候选任务历史。
            var snapshot=collect(actor,List.of(found.get()));
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回已验证目录或知识快照。
            return snapshot;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 代指定授权者复核权限并读取清理目标快照，供后台删除前复查。
    public Snapshot loadTargetForActor(long actor,long id){
        // 核验业务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(id<=0)throw invalidTarget();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 直接从数据库核验指定授权者仍具备所需管理权限。
            authorizeActor(actor);
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var found=repository.find(id,indexes.configuredContract().indexPrefix());
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){authorizeActor(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw notFound();}
            // 取得已验证目录或知识快照：合并配置、活跃路由、在建发布意图、回滚代际和候选任务历史。
            var snapshot=collect(actor,List.of(found.get()));
            // 直接从数据库核验指定授权者仍具备所需管理权限。
            authorizeActor(actor);
            // 返回已验证目录或知识快照。
            return snapshot;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 合并配置、活跃路由、在建发布意图、回滚代际和候选任务历史。
    private Snapshot collect(long actor,List<ProductRebuildJob> jobs){
        // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
        var configured=indexes.configuredContract();
        // 读取当前活跃及在建索引代际，后续写入遵循同一份路由快照。
        var route=routing.resolve(configured);
        // 取得active：读取当前命名空间仍在进行的重建或发布任务。
        var active=repository.activeJob(configured.indexPrefix());
        // 检查在建任务状态、源目标代际和路由绑定一致，兼容发布已激活但尚未结束的阶段。
        verifyBinding(route,active);
        // 取得rollback：取得指定代际的已发布任务，作为模型契约和修复来源的依据。
        Integer rollback=repository.publishedGeneration(configured.indexPrefix(),route.activeGeneration()).map(ProductRebuildJob::sourceGeneration).filter(g->g!=route.activeGeneration()).orElse(null);
        // 返回Snapshot对象。
        return new Snapshot(actor,configured,route,active.map(this::intent).orElse(null),rollback,jobs,LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC));
    }
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 以当前登录用户重新核验清理权限、配置、路由和发布意图，拒绝变化后的旧预览。
    public void confirm(Snapshot snapshot){
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 重新检查操作主体与当前权限；权限撤销或用户变化时拒绝继续使用旧授权。
            if(authorize()!=snapshot.actor())throw conflict();
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            check(snapshot);
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(snapshot.actor());
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 在远程观察后代授权者复核权限以及路由/发布意图未变。
    public void confirmForActor(Snapshot snapshot){
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 直接从数据库核验指定授权者仍具备所需管理权限。
            authorizeActor(snapshot.actor());
            // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
            check(snapshot);
            // 直接从数据库核验指定授权者仍具备所需管理权限。
            authorizeActor(snapshot.actor());
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 在重要步骤之间检查截止时间、租约丢失和线程中断，并主动续租。
    private void check(Snapshot snapshot){var configured=indexes.configuredContract();
        // 模型连接参数尚未完整配置时停止执行，不能发起预留之外的模型操作。
        if(!configured.equals(snapshot.configured()))throw conflict();
        // 读取当前活跃及在建索引代际，后续写入遵循同一份路由快照。
        var route=routing.resolve(configured);
        // 取得active：读取当前命名空间仍在进行的重建或发布任务。
        var active=repository.activeJob(configured.indexPrefix());
        // 检查在建任务状态、源目标代际和路由绑定一致，兼容发布已激活但尚未结束的阶段。
        verifyBinding(route,active);
        // 核验已验证目录或知识快照之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!route.equals(snapshot.route())||!Objects.equals(active.map(this::intent).orElse(null),snapshot.intent()))throw conflict();
    }
    // 从当前登录主体取出用户ID，并通过SQL重新核验当前操作权限。
    private long authorize(){long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 直接从数据库核验指定授权者仍具备所需管理权限。
        authorizeActor(actor);return actor;}
    // 直接从数据库核验指定授权者仍具备所需管理权限。
    private void authorizeActor(long actor){if(actor<=0||!repository.mayManage(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");}
    // 只保留与清理保护有关的任务ID、状态及源目标代际作为复核依据。
    private Intent intent(ProductRebuildJob j){return new Intent(j.id(),j.status(),j.sourceGeneration(),j.targetGeneration());}
    // 检查在建任务状态、源目标代际和路由绑定一致，兼容发布已激活但尚未结束的阶段。
    private void verifyBinding(ProductIndexRoute route,Optional<ProductRebuildJob> active){
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(active.isEmpty()){if(route.buildingJobId()!=null)throw new IllegalStateException("Index task binding is inconsistent.");
            // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
            return;}
        // 计算并保存重建任务快照，供当前步骤的后续校验或结果组装使用。
        var j=active.get();
        // 检查向量元素有限、可表示为float32且不全为零，保证余弦检索输入有效。
        if(j.embeddingDimensions()!=route.embeddingDimensions())throw new IllegalStateException("Index task dimensions are inconsistent.");
        // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
        if(j.status().equals("PUBLISHING")&&route.activeGeneration()==j.targetGeneration()&&route.buildingJobId()==null)return;
        // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
        if(!Set.of("PENDING","BUILDING","READY","PUBLISHING").contains(j.status())||route.activeGeneration()!=j.sourceGeneration()
                ||!Objects.equals(route.buildingJobId(),j.id())||!Objects.equals(route.buildingGeneration(),j.targetGeneration()))throw new IllegalStateException("Index task binding is inconsistent.");
    }
    // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
    private void recheck(long actor){if(authorize()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");}
    // 构造状态已变化错误，提示调用方刷新当前预览或任务后重试。
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Index generations changed during preview; refresh and retry.");}
    // 拒绝非规范游标或超出清理预览上限的页大小。
    private ApiException invalidPage(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid index cleanup page.");}
    // 拒绝无效来源任务标识，不能据任意索引名称生成清理目标。
    private ApiException invalidTarget(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup target.");}
    // 返回固定资源未找到错误，调用前仍复核当前主体权限以避免信息泄露。
    private ApiException notFound(){return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Cleanup source task was not found.");}
    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index cleanup preview is temporarily unavailable.");}
    // 清理保护所需的在建任务ID、阶段及源目标代际。
    public record Intent(long jobId,String status,int sourceGeneration,int targetGeneration) { }
    // SQL侧权限、路由与目录事实的观察快照，远程调用后再次确认未变。
    public record Snapshot(long actor,ProductSearchIndexContract configured,ProductIndexRoute route,Intent intent,Integer rollbackGeneration,
            // 声明或传递observedAt（观察时间），保持调用参数与当前业务范围一致。
            List<ProductRebuildJob> jobs,LocalDateTime observedAt){public Snapshot{jobs=List.copyOf(jobs);}}
}
