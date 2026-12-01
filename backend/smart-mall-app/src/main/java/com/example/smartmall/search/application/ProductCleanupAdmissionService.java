// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
// 引入StandardCharsets，指定摘要输入使用UTF-8编码。
import java.nio.charset.StandardCharsets;
// 引入MessageDigest，计算稳定摘要或识别摘要算法不可用。
import java.security.MessageDigest;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入Supplier，提供集合、白名单、标识或基础数据工具。
import java.util.function.Supplier;
// 引入*，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.*;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
@Transactional(propagation=Propagation.NEVER)
// 承接管理员对具体物理索引及UUID的清理确认，重新检查候选指纹并创建或恢复清理任务；请求重放通过哈希保持幂等。
public class ProductCleanupAdmissionService {
    // 保存清理任务状态服务或仓储，由当前对象后续步骤读取。
    private final ProductCleanupTaskService tasks;
    // 保存清理候选复核服务，由当前对象后续步骤读取。
    private final ProductIndexCleanupService previews;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductCleanupProperties properties;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 注入ProductCleanupAdmissionService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductCleanupAdmissionService(ProductCleanupTaskService tasks,ProductIndexCleanupService previews,ProductCleanupProperties properties,ProductSearchIndexProvisioner indexes){this.tasks=tasks;
        // 保存清理候选复核服务、当前功能配置、索引契约与代际管理服务，供该对象后续业务步骤使用。
        this.previews=previews;
        // 保存当前功能配置、索引契约与代际管理服务，供该对象后续业务步骤使用。
        this.properties=properties;
        // 保存索引契约与代际管理服务，供该对象后续业务步骤使用。
        this.indexes=indexes;}
    // 核验明确操作范围与幂等键，持久化经当前权限及预算检查后的任务申请。
    public TaskView request(ProductCleanupCommand command){if(command==null)throw invalid();return safe(()->{
        // 取得确认内容哈希：将清理确认的稳定业务字段求哈希，用于同一请求幂等重放。
        String hash=hash(command);
            // 取得replay：同一用户及幂等键必须具有相同请求内容，否则拒绝重放旧任务。
            var replay=tasks.replay(command,hash);if(replay.isPresent())return view(replay.get());
            // 要求清理执行开关已开启后才接受新的清理授权。
            enabled();
            // 取得review：为一个明确来源任务重新生成清理候选及其SQL快照。
            var review=previews.reviewTarget(command.sourceJobId());
        // 要求操作确认中的索引名、UUID和候选指纹与最新可清理候选完全一致。
        match(review,command.physicalIndex(),command.indexUuid(),command.candidateFingerprint());return view(tasks.create(command,hash,review));});}
    // 在当前权限与命名空间范围内读取任务详情。
    public TaskView detail(long id){return safe(()->view(tasks.detail(id)));}
    // 校验分页参数并查询当前权限范围内的任务或日志。
    public TaskPage list(Long cursor,int limit){return safe(()->{var rows=tasks.list(cursor,limit);
            // 计算结果列表：从当前候选提取每页条数、业务标识并转换为下一步需要的模型。
            var items=rows.stream().limit(limit).map(ProductCleanupAdmissionService::view).toList();
            // 返回TaskPage对象。
            return new TaskPage(items,rows.size()>limit?items.getLast().id():null);});}
    // 要求任务尚可取消并保持明确授权范围，写入取消终态和审计。
    public TaskView cancel(long id){return safe(()->view(tasks.cancel(id)));}
    // 在重新复核候选后更新授权者和预览指纹，重置本轮重试计数并重新排队。
    public TaskView resume(long id,ProductCleanupResumeCommand command){if(command==null)throw invalid();
        // 传递是否启用后台执行、当前状态、来源重建任务标识、物理索引名称、索引实例UUID、清理候选指纹，用于当前结果组装或下一步核验。
        return safe(()->{var t=tasks.detail(id);
            // 要求清理执行开关已开启后才接受新的清理授权。
            enabled();
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if(!Set.of("REVIEW_REQUIRED","CANCELLED").contains(t.status()))throw conflict();
            // 取得review：为一个明确来源任务重新生成清理候选及其SQL快照。
            var review=previews.reviewTarget(t.sourceJobId());
            // 要求操作确认中的索引名、UUID和候选指纹与最新可清理候选完全一致。
            match(review,command.physicalIndex(),command.indexUuid(),command.candidateFingerprint());return view(tasks.resume(id,review));});}
    // 要求操作确认中的索引名、UUID和候选指纹与最新可清理候选完全一致。
    private void match(ProductIndexCleanupService.Review r,String physical,String uuid,String fingerprint){var c=r.candidate();
        // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
        if(!c.eligible()||!Objects.equals(c.physicalIndex(),physical)||!Objects.equals(c.indexUuid(),uuid)||!Objects.equals(c.candidateFingerprint(),fingerprint))throw conflict();}
    // 将清理确认的稳定业务字段求哈希，用于同一请求幂等重放。
    private String hash(ProductCleanupCommand c){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(("CLEANUP_V1|"+indexes.configuredContract().indexPrefix()+"|"+c.sourceJobId()+"|"+c.physicalIndex()+"|"+c.indexUuid()+"|"+c.candidateFingerprint()).getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable.");}}
    // 要求清理执行开关已开启后才接受新的清理授权。
    private void enabled(){if(!properties.enabled())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index cleanup execution is not enabled.");}
    // 统一映射底层异常，业务校验错误原样保留，重复键映射为状态冲突。
    private <T>T safe(Supplier<T> operation){try{return operation.get();}catch(ApiException e){throw e;}catch(DuplicateKeyException e){throw conflict();}catch(DataAccessException|IllegalStateException|IllegalArgumentException e){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index cleanup admission is temporarily unavailable.");}}
    // 构造输入校验失败错误，拒绝不符合此入口约定的操作。
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup confirmation.");}
    // 构造状态已变化错误，提示调用方刷新当前预览或任务后重试。
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Cleanup candidate or task changed; refresh and confirm again.");}
    // 将内部任务快照转换成安全对外视图，隐藏租约令牌和请求哈希并限制错误码。
    public static TaskView view(ProductCleanupTask t){String error=t.errorCode();
        // 已提供error时才执行该可选分支，不把缺省值当作有效条件。
        if(error!=null)try{ProductCleanupFailure.valueOf(error);}catch(IllegalArgumentException e){error="CLEANUP_REVIEW_REQUIRED";}
        // 返回TaskView对象。
        return new TaskView(Long.toString(t.id()),t.taskNo(),Long.toString(t.sourceJobId()),t.index().physicalIndexName(),t.indexUuid(),t.generation(),t.status(),t.deleteAttempts(),t.retryAttempts(),t.outcome(),error,Long.toString(t.requestedBy()),Long.toString(t.authorizedBy()),t.createdAt(),t.startedAt(),t.finishedAt());}
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupTask")
    // 清理任务的安全对外视图，不包含租约令牌或请求哈希。
    public record TaskView(String id,String taskNo,String sourceJobId,String physicalIndex,String indexUuid,int generation,String status,int reservedDeleteAttempts,int retryWindowAttempts,String outcome,String errorCode,String requestedBy,String authorizedBy,LocalDateTime createdAt,LocalDateTime startedAt,LocalDateTime finishedAt) { }
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupTaskPage")
    // 按ID游标返回清理任务历史。
    public record TaskPage(List<TaskView> items,String nextCursor) { }
}
