// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
// 引入StandardCharsets，指定摘要输入使用UTF-8编码。
import java.nio.charset.StandardCharsets;
// 引入MessageDigest，计算稳定摘要或识别摘要算法不可用。
import java.security.MessageDigest;
// 引入*，表达UTC业务时间、日期范围或持续时间。
import java.time.*;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入Supplier，提供集合、白名单、标识或基础数据工具。
import java.util.function.Supplier;
// 引入DataAccessException，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.DataAccessException;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

/** ES metadata observation and an audit-backed SQL conclusion. This service has no removal port. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
@Transactional(propagation=Propagation.NEVER)
// 只观察索引当前身份并确认原授权UUID已不存在，将结果审计入库；该流程不发起新的索引删除。
public class ProductCleanupReconciliationService {
    // 保存清理任务状态服务或仓储，由当前对象后续步骤读取。
    private final ProductCleanupTaskService tasks;
    // 保存ES索引身份观察端口，由当前对象后续步骤读取。
    private final ProductIndexInventory inventory;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;
    // 注入ProductCleanupReconciliationService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductCleanupReconciliationService(ProductCleanupTaskService tasks,ProductIndexInventory inventory,Clock clock){this.tasks=tasks;
        // 保存ES索引身份观察端口、可注入时钟，供该对象后续业务步骤使用。
        this.inventory=inventory;
        // 保存可注入时钟，供该对象后续业务步骤使用。
        this.clock=clock;}
    // 读取当前权限、代际、模型与目录规模，返回绑定当前状态的操作预览。
    public ReconciliationPreview preview(long id){
        // 核验业务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(id<=0)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup task request.");
        // 返回本步骤结果：读取当前权限、代际、模型与目录规模，返回绑定当前状态的操作预览。
        return safe(()->{
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=tasks.authenticatedActor();
            // 取得清理任务快照：在当前权限与命名空间范围内读取任务详情。
            var t=tasks.detail(id);
            // 取得ES索引身份观察结果：只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
            var o=inventory.inspect(t.index());
            // 取得页码或单路结果页：读取当前权限、代际、模型与目录规模，返回绑定当前状态的操作预览。
            var page=preview(t,o);
            // 核验清理任务状态服务或仓储、当前操作用户标识之间的约束，条件不满足时按当前分支拒绝或处理。
            if(tasks.authenticatedActor()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required.");
            // 返回页码或单路结果页。
            return page;
        });
    }
    // 核对原UUID缺失确认及观察指纹，二次读取ES观察一致后才在SQL中结束原UUID任务，不发起删除。
    public ProductCleanupAdmissionService.TaskView confirm(long id,ProductCleanupAbsenceConfirmation c){if(c==null)throw invalid();return safe(()->{
        // 取得清理任务快照：在当前权限与命名空间范围内读取任务详情。
        var t=tasks.detail(id);
            // 核对目标仍是原授权UUID且未挂接受保护别名，避免同名索引重建后误操作新实例。
            if(!t.index().physicalIndexName().equals(c.physicalIndex())||!t.indexUuid().equals(c.indexUuid()))throw conflict();
            // 取得确认内容哈希：对原始UUID与用户确认的观察指纹求哈希，识别重复缺失对账确认。
            String hash=confirmationHash(t,c);
        // 取得replay：查找已有缺失对账确认，只有确认哈希一致时才重放成功结果。
        var replay=tasks.reconciliationReplay(id,hash);if(replay.isPresent())return ProductCleanupAdmissionService.view(replay.get());
        // 取得ES索引身份观察结果：只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
        var o=inventory.inspect(t.index());
            // 取得preview：读取当前权限、代际、模型与目录规模，返回绑定当前状态的操作预览。
            var preview=preview(t,o);
        // 确认模型契约或操作指纹仍与用户审阅时一致，拒绝把旧确认用于变化后的状态。
        if(!preview.canReconcile()||!Objects.equals(o.indexUuid(),c.observedIndexUuid())||!preview.observationFingerprint().equals(c.observationFingerprint()))throw conflict();
        // 核验ES索引身份观察端口、清理任务快照、目标索引契约、ES索引身份观察结果之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!inventory.inspect(t.index()).equals(o))throw conflict();
        // 返回本步骤结果：在租约及当前事实仍有效时提交确认，避免把过期观察结果写成成功。
        return ProductCleanupAdmissionService.view(tasks.reconcile(t,o,hash));
    });}
    // 读取当前权限、代际、模型与目录规模，返回绑定当前状态的操作预览。
    private ReconciliationPreview preview(ProductCleanupTask t,ProductIndexInventory.Observation o){String mode=!o.present()?"INDEX_ABSENT":t.indexUuid().equals(o.indexUuid())?"ORIGINAL_PRESENT":"UUID_REPLACED";
        // 返回ReconciliationPreview对象。
        return new ReconciliationPreview(Long.toString(t.id()),t.index().physicalIndexName(),t.indexUuid(),t.status(),o.present(),o.indexUuid(),o.hasAliases(),mode,Set.of("REVIEW_REQUIRED","CANCELLED").contains(t.status())&&!mode.equals("ORIGINAL_PRESENT"),observationHash(t,o),LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC));}
    // 对任务状态、授权者、UUID和ES当前观察求哈希，绑定缺失对账预览。
    private String observationHash(ProductCleanupTask t,ProductIndexInventory.Observation o){return digest("CLEANUP_OBSERVATION_V1|"+t.namespace()+"|"+t.id()+"|"+t.status()+"|"+t.authorizedBy()+"|"+t.generation()+"|"+t.indexUuid()+"|"+t.deleteAttempts()+"|"+t.retryAttempts()+"|"+t.outcome()+"|"+o);}
    // 对原始UUID与用户确认的观察指纹求哈希，识别重复缺失对账确认。
    private String confirmationHash(ProductCleanupTask t,ProductCleanupAbsenceConfirmation c){return digest("CLEANUP_RECONCILIATION_V1|"+t.namespace()+"|"+t.id()+"|"+c.physicalIndex()+"|"+c.indexUuid()+"|"+c.observedIndexUuid()+"|"+c.observationFingerprint());}
    // 对UTF-8文本计算SHA-256十六进制摘要。
    private String digest(String s){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable.");}}
    // 统一映射底层异常，业务校验错误原样保留，重复键映射为状态冲突。
    private <T>T safe(Supplier<T> operation){try{return operation.get();}catch(ApiException e){throw e;}catch(DataAccessException|IllegalArgumentException|IllegalStateException e){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Cleanup observation could not be confirmed.");}}
    // 构造输入校验失败错误，拒绝不符合此入口约定的操作。
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid cleanup absence confirmation.");}
    // 构造状态已变化错误，提示调用方刷新当前预览或任务后重试。
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Original UUID, observation or cleanup task changed; refresh and confirm again.");}
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupReconciliationPreview")
    // 原授权索引UUID缺失对账预览，绑定任务状态与当前观察指纹。
    public record ReconciliationPreview(String taskId,String physicalIndex,String indexUuid,String taskStatus,boolean indexPresent,String observedIndexUuid,boolean currentIndexHasAliases,String observation,boolean canReconcile,String observationFingerprint,LocalDateTime observedAt) { }
}
