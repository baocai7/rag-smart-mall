// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入IdWorker，生成持久化任务或审计主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入CatalogProductIndexQueryService，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
// 引入EmbeddingContractDescriptor，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入ProductSearchIndexProperties，用于绑定商品搜索索引代际、维度和分词器，结合部署资源前缀构造索引契约。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
// 引入CurrentPrincipalProvider，取得当前登录主体并核验入口权限。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入*，生成或获取可跨步骤关联的追踪标识。
import com.example.smartmall.shared.trace.*;
// 引入StandardCharsets，指定摘要输入使用UTF-8编码。
import java.nio.charset.StandardCharsets;
// 引入MessageDigest，计算稳定摘要或识别摘要算法不可用。
import java.security.MessageDigest;
// 引入*，表达UTC业务时间、日期范围或持续时间。
import java.time.*;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入*，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.*;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入TransactionException，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.TransactionException;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

/** Rebuild application boundary with fresh database authority, idempotency and transactional audit. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 管理全量重建与定点修复的预览、幂等申请、取消和发布申请；以最新SQL权限、代际和模型契约限制执行范围与成本。
public class ProductRebuildService {
    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final ProductRebuildRepository repository;
    // 保存商品目录事实查询服务，由当前对象后续步骤读取。
    private final CatalogProductIndexQueryService catalog;
    // 保存商品代际路由服务，由当前对象后续步骤读取。
    private final ProductIndexRoutingService routes;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 保存商品索引配置，由当前对象后续步骤读取。
    private final ProductSearchIndexProperties indexProperties;
    // 保存模型契约描述服务，由当前对象后续步骤读取。
    private final EmbeddingContractDescriptor embeddings;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductRebuildProperties properties;
    // 保存当前登录主体提供者，由当前对象后续步骤读取。
    private final CurrentPrincipalProvider principals;
    // 保存追踪标识生成器，由当前对象后续步骤读取。
    private final TraceIdGenerator traceIds;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;
    // 注入ProductRebuildService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductRebuildService(ProductRebuildRepository repository,CatalogProductIndexQueryService catalog,
            // 声明或传递routes（商品代际路由服务）、indexes（索引契约与代际管理服务）、indexProperties（商品索引配置），保持调用参数与当前业务范围一致。
            ProductIndexRoutingService routes,ProductSearchIndexProvisioner indexes,ProductSearchIndexProperties indexProperties,
            // 声明或传递embeddings（模型契约描述服务）、properties（当前功能配置）、principals（当前登录主体提供者）、traceIds（追踪标识生成器）、clock（可注入时钟），保持调用参数与当前业务范围一致。
            EmbeddingContractDescriptor embeddings,ProductRebuildProperties properties,CurrentPrincipalProvider principals,TraceIdGenerator traceIds,Clock clock){
        // 保存当前业务的SQL存储端口、商品目录事实查询服务、商品代际路由服务、索引契约与代际管理服务、商品索引配置、模型契约描述服务、当前功能配置、当前登录主体提供者、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.repository=repository;
        // 保存商品目录事实查询服务、商品代际路由服务、索引契约与代际管理服务、商品索引配置、模型契约描述服务、当前功能配置、当前登录主体提供者、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.catalog=catalog;
        // 保存商品代际路由服务、索引契约与代际管理服务、商品索引配置、模型契约描述服务、当前功能配置、当前登录主体提供者、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.routes=routes;
        // 保存索引契约与代际管理服务、商品索引配置、模型契约描述服务、当前功能配置、当前登录主体提供者、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.indexes=indexes;
        // 保存商品索引配置、模型契约描述服务、当前功能配置、当前登录主体提供者、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.indexProperties=indexProperties;
        // 保存模型契约描述服务、当前功能配置、当前登录主体提供者、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.embeddings=embeddings;
        // 保存当前功能配置、当前登录主体提供者、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.properties=properties;
        // 保存当前登录主体提供者、追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.principals=principals;
        // 保存追踪标识生成器、可注入时钟，供该对象后续业务步骤使用。
        this.traceIds=traceIds;
        // 保存可注入时钟，供该对象后续业务步骤使用。
        this.clock=clock;
    }
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 读取当前权限、代际、模型与目录规模，返回绑定当前状态的操作预览。
    public RebuildPreview preview(){
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorize();
            // 执行申请前要求后台重建功能已经明确开启。
            requireEnabled();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var configured=indexes.configuredContract();
            // 取得route：读取当前商品代际路由，无记录时使用配置代际，并校验路由向量维度。
            var route=routes.resolve(configured);
            // 取得当前模型契约：组合当前分词器与模型描述，核验维度已固定且可用于当前索引。
            var model=contract(configured);
            // 取得counts：读取目录商品总量和潜在可搜索数量，作为付费重建预算的上界依据。
            var counts=counts();
            // 将RebuildPreview对象作为当前业务处理结果。
            var result=new RebuildPreview(route.activeGeneration(),model.fingerprint(),configured.embeddingDimensions(),counts.products(),counts.potentiallySearchableProducts(),model.maximumAttempts(),upperCalls(counts.potentiallySearchableProducts(),model.maximumAttempts()),10000,40000);
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回当前业务处理结果。
            return result;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 核验明确操作范围与幂等键，持久化经当前权限及预算检查后的任务申请。
    public RebuildView request(ProductRebuildCommand command){
        // 已经过边界校验的操作命令缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if(command==null)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorize();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var configured=indexes.configuredContract();
            // 取得确认内容哈希：对重建申请的用户、命名空间、预期代际、契约及预算求哈希。
            String hash=requestHash(actor,configured.indexPrefix(),command);
            // 取得相同幂等请求键的既有任务：按用户与请求幂等键查找既有任务。
            var existing=repository.findRequest(actor,command.requestId());
            // 同一请求键已有任务时先核对请求哈希，再复核当前权限并幂等重放结果。
            if(existing.isPresent()){
                // 取得校验哈希后的原任务结果：同一用户及幂等键必须具有相同请求内容，否则拒绝重放旧任务。
                var replayed=replay(existing.get(),configured.indexPrefix(),hash);
                // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
                recheck(actor);
                // 返回校验哈希后的原任务结果。
                return replayed;
            }
            // 执行申请前要求后台重建功能已经明确开启。
            requireEnabled();
            // 在创建或访问正式商品索引前要求向量维度已经锁定。
            configured.requireProvisionable();
            // 取得当前模型契约：组合当前分词器与模型描述，核验维度已固定且可用于当前索引。
            var model=contract(configured);
            // 取得state：初始化并锁定命名空间代际状态，序列化新代际分配。
            var state=repository.lockState(configured.indexPrefix(),configured.version(),configured.embeddingDimensions(),now());
            // A concurrent same-key request may have committed while namespace locking waited.
            // 取得相同幂等请求键的既有任务：按用户与请求幂等键查找既有任务。
            existing=repository.findRequest(actor,command.requestId());
            // 同一请求键已有任务时先核对请求哈希，再复核当前权限并幂等重放结果。
            if(existing.isPresent()){
                // 取得校验哈希后的原任务结果：同一用户及幂等键必须具有相同请求内容，否则拒绝重放旧任务。
                var replayed=replay(existing.get(),configured.indexPrefix(),hash);
                // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
                recheck(actor);
                // 返回校验哈希后的原任务结果。
                return replayed;
            }
            // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
            if(state.activeGeneration()!=command.expectedActiveGeneration() || state.dimensions()!=configured.embeddingDimensions()
                    || !model.fingerprint().equals(command.expectedContractFingerprint()) || state.buildingJobId()!=null || state.lastAllocatedGeneration()==Integer.MAX_VALUE)throw conflict();
            // 取得counts：读取目录商品总量和潜在可搜索数量，作为付费重建预算的上界依据。
            var counts=counts();
            // 检查向量元素有限、可表示为float32且不全为零，保证余弦检索输入有效。
            if(counts.products()>command.maxProducts() || upperCalls(counts.potentiallySearchableProducts(),model.maximumAttempts())>command.maxEmbeddingCalls())throw new ApiException(ErrorCode.VALIDATION_FAILED,"Confirmed rebuild limits do not cover the current catalog upper bound.");
            // 生成任务或审计记录主键；标识分配不依赖外部请求传入的任意ID。
            long id=IdWorker.getId();
            // 以命名空间最后已分配代际加1分配新代，避免复用历史失败代际的索引身份。
            int target=state.lastAllocatedGeneration()+1;
            // 取得当前已读取的重建任务快照：插入任务、确认范围与请求哈希，保留幂等重放所需原始授权信息。
            var job=repository.insert(id,"PR-"+id,configured.indexPrefix(),actor,command,hash,target,configured.embeddingDimensions(),model.fingerprint(),now());
            // 将新任务绑定为命名空间的在建代际，同时递增路由修订号。
            repository.bind(configured.indexPrefix(),id,target,now());
            // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
            repository.audit(actor,trace(),id,"PRODUCT_REBUILD_REQUESTED","{\"sourceGeneration\":"+job.sourceGeneration()+",\"targetGeneration\":"+target+",\"maxProducts\":"+job.maxProducts()+",\"maxEmbeddingCalls\":"+job.maxEmbeddingCalls()+"}");
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);return view(job);
        // 并发请求触发唯一约束时转换为状态冲突，避免重复创建同一业务任务。
        }catch(DuplicateKeyException e){throw conflict();}catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 为平台管理端返回目标商品的修复范围及模型调用预算预览。
    public RepairPreview previewRepair(long productId){
        // 返回本步骤结果：为平台管理端返回目标商品的修复范围及模型调用预算预览。
        return previewRepairFor(productId,false);
    }
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 为商品作用域修复入口返回经过修复权限校验的预算预览。
    public RepairPreview previewScopedRepair(long productId){
        // 返回本步骤结果：为商品作用域修复入口返回经过修复权限校验的预算预览。
        return previewRepairFor(productId,true);
    }
    // 核验已发布修复源与当前模型契约，读取商品状态并计算目标调用上界。
    private RepairPreview previewRepairFor(long productId,boolean scoped){
        // 核验商品标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(productId<=0)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=scoped?authorizeRepair():authorize();
            // 执行申请前要求后台重建功能已经明确开启。
            requireEnabled();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var configured=indexes.configuredContract();
            // 取得route：读取当前商品代际路由，无记录时使用配置代际，并校验路由向量维度。
            var route=routes.resolve(configured);
            // 取得当前模型契约：组合当前分词器与模型描述，核验维度已固定且可用于当前索引。
            var model=contract(configured);
            // 只接受与当前模型契约、维度一致的已发布代际作为修复来源。
            verifiedRepairSource(configured.indexPrefix(),route.activeGeneration(),model.fingerprint(),configured.embeddingDimensions());
            // 读取当前商品目录快照，区分商品存在但不再可索引与记录真正缺失。
            var product=catalog.snapshot(productId);
            // 取得counts：读取目录商品总量和潜在可搜索数量，作为付费重建预算的上界依据。
            var counts=counts();
            // 商品作用域入口复核修复权限，平台入口复核维护权限；随后才允许返回或继续提交。
            if(scoped)recheckRepair(actor);else recheck(actor);
            // 商品记录确实缺失才返回资源未找到；当前商品是否可索引由快照的可选投影表达。
            var found=product.orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Repair product was not found."));
            // 返回RepairPreview对象。
            return new RepairPreview(Long.toString(productId),route.activeGeneration(),model.fingerprint(),configured.embeddingDimensions(),counts.products(),found.product().isPresent(),model.maximumAttempts(),found.product().isPresent()?model.maximumAttempts():0,10000,4);
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 申请一个指定商品的定点修复，保留来源代际和成本确认信息。
    public RebuildView requestRepair(ProductRepairCommand command){
        // 返回本步骤结果：申请一个指定商品的定点修复，保留来源代际和成本确认信息。
        return requestRepairFor(command,false);
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 使用商品修复权限及当前商品范围创建定点修复任务。
    public RebuildView requestScopedRepair(ProductRepairCommand command){
        // 返回本步骤结果：使用商品修复权限及当前商品范围创建定点修复任务。
        return requestRepairFor(command,true);
    }
    // 复核当前权限、幂等键、代际、修复源及预算，固定目标商品后分配新的修复代际。
    private RebuildView requestRepairFor(ProductRepairCommand command,boolean scoped){
        // 已经过边界校验的操作命令缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if(command==null)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=scoped?authorizeRepair():authorize();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var configured=indexes.configuredContract();
            // 取得确认内容哈希：对用户、商品、代际、契约与预算求哈希，用于修复申请幂等冲突判断。
            String hash=repairHash(actor,configured.indexPrefix(),command);
            // 取得相同幂等请求键的既有任务：按用户与请求幂等键查找既有任务。
            var existing=repository.findRequest(actor,command.requestId());
            // 同一请求键已有任务时先核对请求哈希，再复核当前权限并幂等重放结果。
            if(existing.isPresent()){
                // 取得校验哈希后的原任务结果：同一用户及幂等键必须具有相同请求内容，否则拒绝重放旧任务。
                var replayed=replay(existing.get(),configured.indexPrefix(),hash);
                // 商品作用域入口复核修复权限，平台入口复核维护权限；随后才允许返回或继续提交。
                if(scoped)recheckRepair(actor);else recheck(actor);
                // 返回校验哈希后的原任务结果。
                return replayed;
            }
            // 执行申请前要求后台重建功能已经明确开启。
            requireEnabled();
            // 在创建或访问正式商品索引前要求向量维度已经锁定。
            configured.requireProvisionable();
            // 取得当前模型契约：组合当前分词器与模型描述，核验维度已固定且可用于当前索引。
            var model=contract(configured);
            // 取得state：初始化并锁定命名空间代际状态，序列化新代际分配。
            var state=repository.lockState(configured.indexPrefix(),configured.version(),configured.embeddingDimensions(),now());
            // 取得相同幂等请求键的既有任务：按用户与请求幂等键查找既有任务。
            existing=repository.findRequest(actor,command.requestId());
            // 同一请求键已有任务时先核对请求哈希，再复核当前权限并幂等重放结果。
            if(existing.isPresent()){
                // 取得校验哈希后的原任务结果：同一用户及幂等键必须具有相同请求内容，否则拒绝重放旧任务。
                var replayed=replay(existing.get(),configured.indexPrefix(),hash);
                // 商品作用域入口复核修复权限，平台入口复核维护权限；随后才允许返回或继续提交。
                if(scoped)recheckRepair(actor);else recheck(actor);
                // 返回校验哈希后的原任务结果。
                return replayed;
            }
            // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
            if(state.activeGeneration()!=command.expectedActiveGeneration()||state.dimensions()!=configured.embeddingDimensions()||state.buildingJobId()!=null
                    ||state.lastAllocatedGeneration()==Integer.MAX_VALUE||!model.fingerprint().equals(command.expectedContractFingerprint()))throw conflict();
            // 取得来源文档或索引：只接受与当前模型契约、维度一致的已发布代际作为修复来源。
            var source=verifiedRepairSource(configured.indexPrefix(),state.activeGeneration(),model.fingerprint(),configured.embeddingDimensions());
            // 读取当前商品目录快照，区分商品存在但不再可索引与记录真正缺失。
            var product=catalog.snapshot(command.productId());
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(product.isEmpty()){
                // 商品作用域入口复核修复权限，平台入口复核维护权限；随后才允许返回或继续提交。
                if(scoped)recheckRepair(actor);else recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Repair product was not found.");
            }
            // 检查向量元素有限、可表示为float32且不全为零，保证余弦检索输入有效。
            if(counts().products()>command.maxProducts()||(product.get().product().isPresent()&&model.maximumAttempts()>command.maxEmbeddingCalls()))
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.VALIDATION_FAILED,"Confirmed repair limits do not cover the catalog copy and selected product calls.");
            // 生成任务或审计记录主键；标识分配不依赖外部请求传入的任意ID。
            long id=IdWorker.getId();
            // 以命名空间最后已分配代际加1分配新代，避免复用历史失败代际的索引身份。
            int target=state.lastAllocatedGeneration()+1;
            // 将全量重建的明确确认输入对象作为allocation。
            var allocation=new ProductRebuildCommand(command.requestId(),command.expectedActiveGeneration(),command.expectedContractFingerprint(),command.maxProducts(),command.maxEmbeddingCalls(),"REBUILD");
            // 插入任务、确认范围与请求哈希，保留幂等重放所需原始授权信息。
            repository.insert(id,"PR-"+id,configured.indexPrefix(),actor,allocation,hash,target,configured.embeddingDimensions(),model.fingerprint(),now());
            // 在已分配重建任务上固定修复商品和已发布来源任务。
            repository.configureRepair(id,command.productId(),source.id(),now());
            // 将新任务绑定为命名空间的在建代际，同时递增路由修订号。
            repository.bind(configured.indexPrefix(),id,target,now());
            // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
            repository.audit(actor,trace(),id,"PRODUCT_REPAIR_REQUESTED","{\"productId\":\""+command.productId()+"\",\"sourceGeneration\":"+state.activeGeneration()+",\"targetGeneration\":"+target+",\"maxEmbeddingCalls\":"+command.maxEmbeddingCalls()+"}");
            // 商品作用域入口复核修复权限，平台入口复核维护权限；随后才允许返回或继续提交。
            if(scoped)recheckRepair(actor);else recheck(actor);
            // 返回本步骤结果：复核当前权限、幂等键、代际、修复源及预算，固定目标商品后分配新的修复代际。
            return view(repository.find(id,configured.indexPrefix()).orElseThrow());
        // 并发请求触发唯一约束时转换为状态冲突，避免重复创建同一业务任务。
        }catch(DuplicateKeyException e){throw conflict();}catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 只接受与当前模型契约、维度一致的已发布代际作为修复来源。
    private ProductRebuildJob verifiedRepairSource(String namespace,int generation,String fingerprint,int dimensions){
        // 返回本步骤结果：只接受与当前模型契约、维度一致的已发布代际作为修复来源。
        return repository.publishedGeneration(namespace,generation).filter(j->Objects.equals(j.contractFingerprint(),fingerprint)&&j.embeddingDimensions()==dimensions)
                .orElseThrow(()->new ApiException(ErrorCode.STATE_CONFLICT,"Repair requires a published generation with the current model contract; complete a full rebuild first."));
    }
    // 对用户、商品、代际、契约与预算求哈希，用于修复申请幂等冲突判断。
    private String repairHash(long actor,String namespace,ProductRepairCommand command){
        // 声明或传递value（待校验值），保持调用参数与当前业务范围一致。
        try{String value="REPAIR|"+actor+"|"+namespace+"|"+command.productId()+"|"+command.expectedActiveGeneration()+"|"+command.expectedContractFingerprint()+"|"+command.maxProducts()+"|"+command.maxEmbeddingCalls();
            // 返回本步骤结果：对用户、商品、代际、契约与预算求哈希，用于修复申请幂等冲突判断。
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        // 运行时若缺少SHA-256算法则停止处理，不以其他摘要替代既定契约。
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable.");}
    }
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexRepairPreview")
    // 定点修复前需确认的目标商品、来源代际、契约及成本上界。
    public record RepairPreview(String productId,int activeGeneration,String contractFingerprint,int dimensions,long products,boolean targetIndexable,
            // 声明或传递maximumAttemptsPerProduct（单商品模型调用次数上界）、maximumCallReservation（本次最多预留的模型调用次数）、maximumProductsLimit（允许确认的商品上限）、maximumEmbeddingCallLimit（允许确认的模型调用上限），保持调用参数与当前业务范围一致。
            int maximumAttemptsPerProduct,long maximumCallReservation,int maximumProductsLimit,int maximumEmbeddingCallLimit) { }

    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 校验分页参数并查询当前权限范围内的任务或日志。
    public RebuildPage list(Long beforeId,int limit){
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(beforeId!=null&&beforeId<=0||limit<1||limit>50)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorize();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var rows=repository.list(indexes.configuredContract().indexPrefix(),beforeId,limit+1);
            // 计算结果列表：把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
            var items=rows.stream().limit(limit).map(ProductRebuildService::view).toList();
            // 将RebuildPage对象作为当前业务处理结果。
            var result=new RebuildPage(items,rows.size()>limit?items.getLast().id():null);
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回当前业务处理结果。
            return result;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductRebuildPage")
    // 按ID游标分页的重建或修复任务历史。
    public record RebuildPage(List<RebuildView> items,String nextCursor) { }

    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 限定商品ID查询修复任务历史，采用ID游标避免深分页。
    public RebuildPage listRepairs(long productId,Long beforeId,int limit){
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(productId<=0||beforeId!=null&&beforeId<=0||limit<1||limit>20)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorizeRepair();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var rows=repository.listRepairs(indexes.configuredContract().indexPrefix(),productId,beforeId,limit+1);
            // 计算结果列表：把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
            var items=rows.stream().limit(limit).map(ProductRebuildService::view).toList();
            // 将RebuildPage对象作为当前业务处理结果。
            var result=new RebuildPage(items,rows.size()>limit?items.getLast().id():null);
            // 返回定点修复结果前再次核验用户及修复权限。
            recheckRepair(actor);
            // 返回当前业务处理结果。
            return result;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 读取任务后再次验证它属于当前商品作用域。
    public RebuildView detailRepair(long productId,long jobId){
        // 核验商品标识、索引任务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(productId<=0||jobId<=0)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorizeRepair();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var found=repository.find(jobId,indexes.configuredContract().indexPrefix());
            // 返回定点修复结果前再次核验用户及修复权限。
            recheckRepair(actor);
            // 权限复核后要求目标任务存在，再执行商品范围与任务阶段检查。
            var job=found.orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found."));
            // 校验任务确实是当前商品的定点修复，禁止借任务ID越过商品范围。
            requireScope(job,productId);return view(job);
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }

    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 在当前权限与命名空间范围内读取任务详情。
    public RebuildView detail(long jobId){
        // 核验索引任务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(jobId<=0)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorize();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var found=repository.find(jobId,indexes.configuredContract().indexPrefix());
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回固定业务错误码及安全说明，不暴露底层存储异常内容。
            return view(found.orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found.")));
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 要求任务尚可取消并保持明确授权范围，写入取消终态和审计。
    public RebuildView cancel(long jobId){
        // 核验索引任务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(jobId<=0)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorize();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var prefix=indexes.configuredContract().indexPrefix();
            // 取得found：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
            var found=repository.find(jobId,prefix);
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found.");}
            // 取出已确认存在的任务或商品状态快照，后续在锁或二次核验下使用。
            var job=found.get();
            // 初始化并锁定命名空间代际状态，序列化新代际分配。
            repository.lockState(job.namespace(),job.sourceGeneration(),job.embeddingDimensions(),now());
            // 取得当前已读取的重建任务快照：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
            job=repository.find(jobId,prefix).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found."));
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if("CANCELLED".equals(job.status())){recheck(actor);return view(job);}
            // 核验当前业务的SQL存储端口、当前已读取的重建任务快照、索引命名空间、业务标识之间的约束，条件不满足时按当前分支拒绝或处理。
            if(!repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.CANCELLED_BY_ADMIN,"CANCELLED",now()))throw conflict();
            // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
            repository.audit(actor,trace(),job.id(),"PRODUCT_REBUILD_CANCELLED","{\"targetGeneration\":"+job.targetGeneration()+"}");
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回固定业务错误码及安全说明，不暴露底层存储异常内容。
            return view(repository.find(jobId,prefix).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found.")));
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 仅取消属于指定商品且尚未进入不可取消状态的修复任务，并写审计。
    public RebuildView cancelRepair(long productId,long jobId){
        // 核验商品标识、索引任务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(productId<=0||jobId<=0)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorizeRepair();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var prefix=indexes.configuredContract().indexPrefix();
            // 取得found：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
            var found=repository.find(jobId,prefix);
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){recheckRepair(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found.");}
            // 取出已确认存在的任务或商品状态快照，后续在锁或二次核验下使用。
            var job=found.get();
            // 校验任务确实是当前商品的定点修复，禁止借任务ID越过商品范围。
            requireScope(job,productId);
            // 初始化并锁定命名空间代际状态，序列化新代际分配。
            repository.lockState(job.namespace(),job.sourceGeneration(),job.embeddingDimensions(),now());
            // 取得当前已读取的重建任务快照：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
            job=repository.find(jobId,prefix).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found."));
            // 校验任务确实是当前商品的定点修复，禁止借任务ID越过商品范围。
            requireScope(job,productId);
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if("CANCELLED".equals(job.status())){recheckRepair(actor);return view(job);}
            // 核验当前业务的SQL存储端口、当前已读取的重建任务快照、索引命名空间、业务标识之间的约束，条件不满足时按当前分支拒绝或处理。
            if(!repository.terminate(job.namespace(),job.id(),ProductRebuildFailure.CANCELLED_BY_OPERATOR,"CANCELLED",now()))throw conflict();
            // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
            repository.audit(actor,trace(),job.id(),"PRODUCT_REPAIR_CANCELLED","{\"targetGeneration\":"+job.targetGeneration()+"}");
            // 返回定点修复结果前再次核验用户及修复权限。
            recheckRepair(actor);
            // 返回固定业务错误码及安全说明，不暴露底层存储异常内容。
            return view(repository.find(jobId,prefix).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found.")));
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 核验任务、路由、清单与当前授权，记录或重新授权明确的代际发布申请。
    public RebuildView requestPublication(long jobId,ProductRebuildPublishCommand command){
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if(jobId<=0||command==null)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorize();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var prefix=indexes.configuredContract().indexPrefix();
            // 取得found：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
            var found=repository.find(jobId,prefix);
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found.");}
            // 取出已确认存在的任务或商品状态快照，后续在锁或二次核验下使用。
            var job=found.get();
            // 取得state：初始化并锁定命名空间代际状态，序列化新代际分配。
            var state=repository.lockState(job.namespace(),job.sourceGeneration(),job.embeddingDimensions(),now());
            // 取得当前已读取的重建任务快照：对指定命名空间的重建任务加行锁。
            job=repository.lockJob(jobId,job.namespace()).orElse(null);
            // 当前已读取的重建任务快照缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
            if(job==null){recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found.");}
            // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
            if(job.sourceGeneration()!=command.sourceGeneration()||job.targetGeneration()!=command.targetGeneration()||!Objects.equals(job.contractFingerprint(),command.contractFingerprint()))throw conflict();
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if("PUBLISHED".equals(job.status())){recheck(actor);return view(job);}
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if("PUBLISHING".equals(job.status())){
                // 取得执行线程原有日志追踪上下文：读取此任务最近明确授权发布的用户。
                var previous=repository.publisher(job.id());
                // 执行线程原有日志追踪上下文缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
                if(previous==null)throw conflict();
                // 核验当前业务的SQL存储端口、当前已读取的重建任务快照、执行线程原有日志追踪上下文之间的约束，条件不满足时按当前分支拒绝或处理。
                if(ProductRebuildAuthorization.mayExecute(repository,job,previous)){recheck(actor);return view(job);}
                // 执行申请前要求后台重建功能已经明确开启。
                requireEnabled();
                // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
                var model=contract(indexes.configuredContract());
                // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
                if(!model.fingerprint().equals(job.contractFingerprint()))throw conflict();
                // 在保持PUBLISHING的前提下更新发布授权者并释放旧租约，让别名对账继续。
                repository.reauthorizePublication(job.id(),actor,now());
                // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
                repository.audit(actor,trace(),job.id(),"PRODUCT_REBUILD_PUBLICATION_REAUTHORIZED","{\"targetGeneration\":"+job.targetGeneration()+"}");
                // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
                recheck(actor);return view(find(jobId));
            }
            // 执行申请前要求后台重建功能已经明确开启。
            requireEnabled();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var configured=indexes.configuredContract();
            // 取得当前模型契约：组合当前分词器与模型描述，核验维度已固定且可用于当前索引。
            var model=contract(configured);
            // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
            if(!"READY".equals(job.status())||state.activeGeneration()!=job.sourceGeneration()||!Objects.equals(state.buildingJobId(),job.id())
                    ||state.dimensions()!=job.embeddingDimensions()||!model.fingerprint().equals(job.contractFingerprint())
                    ||repository.itemCount(job.id())!=job.processedCount())throw conflict();
            // 把READY任务转为PUBLISHING并记录发布授权者。
            repository.beginPublication(job.id(),actor,now());
            // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
            repository.audit(actor,trace(),job.id(),"PRODUCT_REBUILD_PUBLISH_REQUESTED","{\"sourceGeneration\":"+job.sourceGeneration()+",\"targetGeneration\":"+job.targetGeneration()+"}");
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);return view(find(jobId));
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }
    // 使用独立短事务读取或提交当前事实；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长10秒。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 在商品作用域和代际、契约均匹配时记录修复发布申请。
    public RebuildView requestRepairPublication(long productId,long jobId,ProductRebuildPublishCommand command){
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if(productId<=0||jobId<=0||command==null)throw invalid();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=authorizeRepair();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var prefix=indexes.configuredContract().indexPrefix();
            // 取得found：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
            var found=repository.find(jobId,prefix);
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){recheckRepair(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found.");}
            // 取出已确认存在的任务或商品状态快照，后续在锁或二次核验下使用。
            var job=found.get();
            // 校验任务确实是当前商品的定点修复，禁止借任务ID越过商品范围。
            requireScope(job,productId);
            // 取得state：初始化并锁定命名空间代际状态，序列化新代际分配。
            var state=repository.lockState(job.namespace(),job.sourceGeneration(),job.embeddingDimensions(),now());
            // 取得当前已读取的重建任务快照：对指定命名空间的重建任务加行锁。
            job=repository.lockJob(jobId,job.namespace()).orElse(null);
            // 当前已读取的重建任务快照缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
            if(job==null){recheckRepair(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found.");}
            // 校验任务确实是当前商品的定点修复，禁止借任务ID越过商品范围。
            requireScope(job,productId);
            // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
            if(job.sourceGeneration()!=command.sourceGeneration()||job.targetGeneration()!=command.targetGeneration()||!Objects.equals(job.contractFingerprint(),command.contractFingerprint()))throw conflict();
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if("PUBLISHED".equals(job.status())){recheckRepair(actor);return view(job);}
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if("PUBLISHING".equals(job.status())){
                // 取得执行线程原有日志追踪上下文：读取此任务最近明确授权发布的用户。
                var previous=repository.publisher(job.id());
                // 执行线程原有日志追踪上下文缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
                if(previous==null)throw conflict();
                // 核验当前业务的SQL存储端口、当前已读取的重建任务快照、执行线程原有日志追踪上下文之间的约束，条件不满足时按当前分支拒绝或处理。
                if(ProductRebuildAuthorization.mayExecute(repository,job,previous)){recheckRepair(actor);return view(job);}
                // 执行申请前要求后台重建功能已经明确开启。
                requireEnabled();
                // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
                var model=contract(indexes.configuredContract());
                // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
                if(!model.fingerprint().equals(job.contractFingerprint()))throw conflict();
                // 在保持PUBLISHING的前提下更新发布授权者并释放旧租约，让别名对账继续。
                repository.reauthorizePublication(job.id(),actor,now());
                // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
                repository.audit(actor,trace(),job.id(),"PRODUCT_REPAIR_PUBLICATION_REAUTHORIZED","{\"targetGeneration\":"+job.targetGeneration()+"}");
                // 返回定点修复结果前再次核验用户及修复权限。
                recheckRepair(actor);return view(find(jobId));
            }
            // 执行申请前要求后台重建功能已经明确开启。
            requireEnabled();
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var configured=indexes.configuredContract();
            // 取得当前模型契约：组合当前分词器与模型描述，核验维度已固定且可用于当前索引。
            var model=contract(configured);
            // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
            if(!"READY".equals(job.status())||state.activeGeneration()!=job.sourceGeneration()||!Objects.equals(state.buildingJobId(),job.id())
                    ||state.dimensions()!=job.embeddingDimensions()||!model.fingerprint().equals(job.contractFingerprint())
                    ||repository.itemCount(job.id())!=job.processedCount())throw conflict();
            // 把READY任务转为PUBLISHING并记录发布授权者。
            repository.beginPublication(job.id(),actor,now());
            // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
            repository.audit(actor,trace(),job.id(),"PRODUCT_REPAIR_PUBLISH_REQUESTED","{\"sourceGeneration\":"+job.sourceGeneration()+",\"targetGeneration\":"+job.targetGeneration()+"}");
            // 返回定点修复结果前再次核验用户及修复权限。
            recheckRepair(actor);return view(find(jobId));
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        }catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e){throw unavailable();}
    }

    // 根据明确导购条件召回向量候选，并用当前目录事实复核资格。
    private ProductRebuildJob find(long id){if(id<=0)throw invalid();
        // 返回固定业务错误码及安全说明，不暴露底层存储异常内容。
        return repository.find(id,indexes.configuredContract().indexPrefix()).orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Rebuild job was not found."));}
    // 声明或传递id（业务标识）、productId（商品标识），保持调用参数与当前业务范围一致。
    private ProductRebuildJob findScoped(long id,Long productId){var job=find(id);
        // 校验任务确实是当前商品的定点修复，禁止借任务ID越过商品范围。
        requireScope(job,productId);return job;}
    // 校验任务确实是当前商品的定点修复，禁止借任务ID越过商品范围。
    private void requireScope(ProductRebuildJob job,Long productId){
        // 已提供商品标识时才执行该可选分支，不把缺省值当作有效条件。
        if(productId!=null){if(productId<=0)throw invalid();
            // 区分定点修复与全量重建；修复任务额外核验已发布向量来源或商品作用域。
            if(!job.isRepair()||!productId.equals(job.repairProductId()))throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product repair job was not found.");}
    }
    // 同一用户及幂等键必须具有相同请求内容，否则拒绝重放旧任务。
    private RebuildView replay(ProductRebuildJob job,String namespace,String hash){if(!namespace.equals(job.namespace())||!MessageDigest.isEqual(job.requestHash().getBytes(StandardCharsets.US_ASCII),hash.getBytes(StandardCharsets.US_ASCII)))throw conflict();return view(job);}
    // 组合当前分词器与模型描述，核验维度已固定且可用于当前索引。
    private EmbeddingContractDescriptor.Contract contract(ProductSearchIndexContract configured){var model=embeddings.describe(indexProperties.analyzer());
        // 模型连接参数尚未完整配置时停止执行，不能发起预留之外的模型操作。
        if(!model.configured()||!Objects.equals(model.dimensions(),configured.embeddingDimensions()))throw unavailable();return model;}
    // 读取目录商品总量和潜在可搜索数量，作为付费重建预算的上界依据。
    private CatalogProductIndexQueryService.ProjectionCounts counts(){var counts=catalog.projectionCounts();
        // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
        if(counts.products()<0||counts.potentiallySearchableProducts()<0||counts.potentiallySearchableProducts()>counts.products())throw unavailable();return counts;}
    // 用潜在可搜索商品数乘单商品最多调用次数，计算模型预算上界。
    private long upperCalls(long count,int attempts){try{return Math.multiplyExact(count,(long)attempts);}catch(ArithmeticException e){return Long.MAX_VALUE;}}
    // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
    private void recheck(long actor){if(authorize()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");}
    // 返回定点修复结果前再次核验用户及修复权限。
    private void recheckRepair(long actor){if(authorizeRepair()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current product repair permission is required.");}
    // 从当前登录主体取出用户ID，并通过SQL重新核验当前操作权限。
    private long authorize(){long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 声明或传递e（捕获到的内部异常），保持调用参数与当前业务范围一致。
        try{if(!repository.mayManage(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");
            // 声明或传递e（捕获到的内部异常），保持调用参数与当前业务范围一致。
            return actor;}catch(DataAccessException|IllegalStateException|IllegalArgumentException e){throw unavailable();}}
    // 读取登录用户并核验商品定点修复权限。
    private long authorizeRepair(){long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 声明或传递e（捕获到的内部异常），保持调用参数与当前业务范围一致。
        try{if(!repository.mayRepair(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Current product repair permission is required.");
            // 声明或传递e（捕获到的内部异常），保持调用参数与当前业务范围一致。
            return actor;}catch(DataAccessException|IllegalStateException|IllegalArgumentException e){throw unavailable();}}
    // 执行申请前要求后台重建功能已经明确开启。
    private void requireEnabled(){if(!properties.enabled())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product rebuild execution is not enabled.");}
    // 对重建申请的用户、命名空间、预期代际、契约及预算求哈希。
    private String requestHash(long actor,String namespace,ProductRebuildCommand c){try{String text=actor+"|"+namespace+"|"+c.expectedActiveGeneration()+"|"+c.expectedContractFingerprint()+"|"+c.maxProducts()+"|"+c.maxEmbeddingCalls()+"|REBUILD";
            // 按当前已校验字段构造IllegalStateException，交给调用方使用。
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable.");}}
    // 复用当前追踪标识，缺失时生成审计追踪标识。
    private String trace(){return TraceContext.currentTraceId().orElseGet(traceIds::next);}
    // 使用UTC得到当前数据库业务时间，避免节点本地时区影响租约。
    private LocalDateTime now(){return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);}
    // 构造状态已变化错误，提示调用方刷新当前预览或任务后重试。
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Rebuild request, generation or state changed; refresh and retry.");}
    // 构造输入校验失败错误，拒绝不符合此入口约定的操作。
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid rebuild request.");}
    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product rebuild admission is temporarily unavailable.");}
    // 将内部任务快照转换成安全对外视图，隐藏租约令牌和请求哈希并限制错误码。
    public static RebuildView view(ProductRebuildJob j){String code=j.errorCode();
        // 核验固定错误码或规格码之间的约束，条件不满足时按当前分支拒绝或处理。
        if(code!=null&&!"BUILDING_INDEX_UNAVAILABLE".equals(code)){try{ProductRebuildFailure.valueOf(code);}catch(IllegalArgumentException e){try{ProductPublicationFailure.valueOf(code);}catch(IllegalArgumentException unknown){code="REBUILD_FAILED";}}}return new RebuildView(Long.toString(j.id()),j.jobNo(),j.status(),j.sourceGeneration(),j.targetGeneration(),j.embeddingDimensions(),j.maxProducts(),j.maxEmbeddingCalls(),j.processedCount(),j.reservedEmbeddingCalls(),j.contractFingerprint(),code,j.createdAt(),j.startedAt(),j.finishedAt(),j.isRepair()?"PRODUCT_REPAIR":"FULL_REBUILD",j.repairProductId()==null?null:Long.toString(j.repairProductId()));}
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductRebuildPreview")
    // 全量重建前需明确确认的当前代际、契约、商品规模及模型调用预算。
    public record RebuildPreview(int activeGeneration,String contractFingerprint,int dimensions,long products,long potentiallySearchableProducts,int maximumAttemptsPerProduct,long maximumCallReservation,int maximumProductsLimit,int maximumEmbeddingCallLimit) { }
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductRebuildView")
    // 重建与修复任务的安全对外视图，隐藏请求哈希和worker租约。
    public record RebuildView(String id,String jobNo,String status,int sourceGeneration,int targetGeneration,int dimensions,int maxProducts,int maxEmbeddingCalls,int processedProducts,int reservedEmbeddingCalls,String contractFingerprint,String errorCode,LocalDateTime createdAt,LocalDateTime startedAt,LocalDateTime finishedAt,String operation,String repairProductId) { }
}
