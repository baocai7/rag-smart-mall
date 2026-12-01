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
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入DataAccessException，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.DataAccessException;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

/** Bounded review of known task targets; a preview is never authority to delete an index. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 把数据库中的代际保护事实与ES的索引UUID、别名观察合并成清理候选，生成绑定当前状态的确认指纹。
public class ProductIndexCleanupService {
    // 历史代际至少保留7天，且仍需通过活跃、配置、回滚、在建及别名等保护检查。
    public static final int RETENTION_DAYS=7;
    // 保存带最新权限的SQL快照服务，由当前对象后续步骤读取。
    private final ProductIndexCleanupSnapshotService snapshots;
    // 保存ES索引身份观察端口，由当前对象后续步骤读取。
    private final ProductIndexInventory inventory;
    // 注入ProductIndexCleanupService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductIndexCleanupService(ProductIndexCleanupSnapshotService snapshots,ProductIndexInventory inventory){this.snapshots=snapshots;
        // 保存ES索引身份观察端口，供该对象后续业务步骤使用。
        this.inventory=inventory;}
    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation=Propagation.NEVER)
    // 读取当前权限、代际、模型与目录规模，返回绑定当前状态的操作预览。
    public CleanupPage preview(Long cursor,int limit){return guarded(()->snapshots.load(cursor,limit),limit,true).page();}
    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation=Propagation.NEVER)
    // 为一个明确来源任务重新生成清理候选及其SQL快照。
    public Review reviewTarget(long id){return guarded(()->snapshots.loadTarget(id),1,true);}
    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation=Propagation.NEVER)
    // 以保存的授权者身份复核当前清理资格，不复用过期权限。
    public Review reviewForActor(long actor,long id){return guarded(()->snapshots.loadTargetForActor(actor,id),1,false);}
    // 先读取SQL保护快照，再观察ES；最后复查两侧，拒绝混合不同时间的代际事实。
    private Review guarded(java.util.function.Supplier<ProductIndexCleanupSnapshotService.Snapshot> load,int limit,boolean authenticated){
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 加载授权和路由快照，记录实际读别名当前指向的代际。
            var snapshot=load.get();
            // 取得read：核验读别名只有一个合法目标且保持既定过滤条件，再解析其索引代际。
            int read=inventory.readGeneration(snapshot.configured());
            // 核验SQL路由与ES读代际关系，再准备当前页候选。
            verifyRead(snapshot,read);
            // 创建可追加的结果列表，按本步骤处理顺序收集数据。
            var items=new ArrayList<CleanupCandidate>();
            // 遍历当前批次数据，逐项处理并保持当前批次的业务约束。
            for(var job:snapshot.jobs().stream().limit(limit).toList()){
                // 来源任务必须仍属于本部署命名空间，禁止跨命名空间提供清理候选。
                if(!job.namespace().equals(snapshot.configured().indexPrefix()))throw new IllegalStateException("Cleanup namespace changed.");
                // 将商品索引的命名、代际和向量维度契约对象作为目标索引契约。
                var index=new ProductSearchIndexContract(job.namespace(),job.targetGeneration(),job.embeddingDimensions());
                // 观察该代际的实际UUID和别名，逐项累计所有保护原因。
                var observed=inventory.inspect(index);
                // 创建可追加的reasons，按本步骤处理顺序收集数据。
                var reasons=new ArrayList<Protection>();
                // 正在承接当前业务写入/读取的活跃代际不能清理。
                if(job.targetGeneration()==snapshot.route().activeGeneration())reasons.add(Protection.ACTIVE_GENERATION);
                // 配置中的初始或固定代际保留，避免初始化再次依赖已被删除的索引。
                if(job.targetGeneration()==snapshot.configured().version())reasons.add(Protection.CONFIGURED_GENERATION);
                // 上一代已发布来源可能用于回滚，必须保留。
                if(Objects.equals(job.targetGeneration(),snapshot.rollbackGeneration()))reasons.add(Protection.ROLLBACK_GENERATION);
                // 正在构建的新代际不能清理。
                if(Objects.equals(job.targetGeneration(),snapshot.route().buildingGeneration()))reasons.add(Protection.BUILDING_GENERATION);
                // 发布尚未对账完成时，源代际与目标代际都受保护，不能假定其中一侧已经无用。
                var intent=snapshot.intent();
                // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
                if(intent!=null&&"PUBLISHING".equals(intent.status())&&(job.targetGeneration()==intent.sourceGeneration()||job.targetGeneration()==intent.targetGeneration()))reasons.add(Protection.UNRESOLVED_PUBLICATION);
                // 来源任务只有PUBLISHED、FAILED或CANCELLED终态才可能成为候选。
                if(!Set.of("PUBLISHED","FAILED","CANCELLED").contains(job.status()))reasons.add(Protection.TASK_NOT_TERMINAL);
                // 没有明确完成时间时无法确认保留期已过，必须保护该索引。
                if(job.finishedAt()==null)reasons.add(Protection.COMPLETION_TIME_UNKNOWN);
                // 结束距观察时刻不足7天时仍处保留期，不提供删除资格。
                else if(job.finishedAt().isAfter(snapshot.observedAt().minusDays(RETENTION_DAYS)))reasons.add(Protection.RETENTION_PERIOD);
                // 只要此物理索引仍挂有任意别名就保护，不能只检查商品读别名。
                if(observed.hasAliases())reasons.add(Protection.INDEX_HAS_ALIASES);
                // 只有实际存在且完全没有保护原因的索引才能被明确确认清理。
                boolean eligible=observed.present()&&reasons.isEmpty();
                // 组装索引身份、来源任务与全部保护原因；仅合格候选生成确认指纹。
                items.add(new CleanupCandidate(Long.toString(job.id()),job.targetGeneration(),job.status(),job.finishedAt(),index.physicalIndexName(),observed.present(),observed.indexUuid(),eligible,List.copyOf(reasons),eligible?fingerprint(snapshot,job,observed):null));
            }
            // Neither a changing SQL route nor a changing actual alias can produce a successful mixed observation.
            // ES观察前后读代际必须一致，否则本次预览应返回状态冲突。
            if(inventory.readGeneration(snapshot.configured())!=read)throw new ApiException(ErrorCode.STATE_CONFLICT,"Read generation changed during cleanup preview.");
            // 前台使用当前用户复核，后台则按保存的授权者复核同一份SQL快照。
            if(authenticated)snapshots.confirm(snapshot);else snapshots.confirmForActor(snapshot);
            // 返回Review对象。
            return new Review(snapshot,new CleanupPage(items,snapshot.jobs().size()>limit?items.getLast().jobId():null,snapshot.route().activeGeneration(),read,snapshot.route().revision(),snapshot.rollbackGeneration(),RETENTION_DAYS,snapshot.observedAt()));
        // 保留已明确分类的业务错误，避免统一包装时丢失权限或状态冲突语义。
        }catch(ApiException e){throw e;}
        // 保留已明确分类的业务错误，避免统一包装时丢失权限或状态冲突语义。
        catch(DataAccessException|IllegalStateException|IllegalArgumentException e){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index cleanup preview is temporarily unavailable.");}
    }
    // 检查SQL活跃路由与ES读代际一致，或属于可解释的发布中短暂差异。
    private void verifyRead(ProductIndexCleanupSnapshotService.Snapshot s,int read){
        // 实际读代际与SQL活跃代一致即可；否则只允许进入可解释的发布中对账分支。
        if(read==s.route().activeGeneration())return;
        // 取得intent：只保留与清理保护有关的任务ID、状态及源目标代际作为复核依据。
        var intent=s.intent();
        // 只有PUBLISHING且SQL仍在源代、ES已到目标代的短暂状态被接受，其余差异均拒绝。
        if(intent==null||!"PUBLISHING".equals(intent.status())||s.route().activeGeneration()!=intent.sourceGeneration()||read!=intent.targetGeneration())
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Actual read alias differs from SQL routing.");
    }
    // 候选指纹绑定路由、发布意图、回滚代际、任务状态/完成时间、UUID和保留期。
    private String fingerprint(ProductIndexCleanupSnapshotService.Snapshot s,ProductRebuildJob j,ProductIndexInventory.Observation o){
        // 把所有会改变清理资格的固定事实拼成版本化摘要输入。
        try{String value="CLEANUP_PREVIEW_V1|"+s.configured().indexPrefix()+"|"+s.route()+"|"+s.intent()+"|"+s.rollbackGeneration()+"|"+j.id()+"|"+j.status()+"|"+j.targetGeneration()+"|"+j.finishedAt()+"|"+o.indexUuid()+"|"+RETENTION_DAYS;
            // 计算SHA-256，后续确认时必须与重新读取的候选完全一致。
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        // 运行时若缺少SHA-256算法则停止处理，不以其他摘要替代既定契约。
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable.");}
    }
    // 清理候选及用于后续复核的SQL观察快照。
    public record Review(ProductIndexCleanupSnapshotService.Snapshot snapshot,CleanupPage page){public CleanupCandidate candidate(){return page.items().getFirst();}}
    // 分别保护活跃、配置、回滚、在建及发布中代际，以及非终态、时间未知、保留期内和带别名的索引。
    public enum Protection{ACTIVE_GENERATION,CONFIGURED_GENERATION,ROLLBACK_GENERATION,BUILDING_GENERATION,UNRESOLVED_PUBLICATION,TASK_NOT_TERMINAL,COMPLETION_TIME_UNKNOWN,RETENTION_PERIOD,INDEX_HAS_ALIASES}
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupCandidate")
    // 一个历史代际的索引身份、保护原因与可清理结论。
    public record CleanupCandidate(String jobId,int generation,String jobStatus,LocalDateTime finishedAt,String physicalIndex,boolean indexPresent,String indexUuid,boolean eligible,List<Protection> protections,String candidateFingerprint) { }
    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupPage")
    // 可清理索引候选及下一页ID游标。
    public record CleanupPage(List<CleanupCandidate> items,String nextCursor,int activeGeneration,int observedReadGeneration,long routingRevision,Integer rollbackGeneration,int retentionDays,LocalDateTime observedAt) { }
}
