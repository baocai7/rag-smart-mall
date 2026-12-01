// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入IdWorker，生成持久化任务或审计主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入ResultSet，按JDBC类型读取/绑定SQL数据。
import java.sql.ResultSet;
// 引入SQLException，按JDBC类型读取/绑定SQL数据。
import java.sql.SQLException;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入JdbcTemplate，通过参数化JDBC访问数据库。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 要求调用方已经开启事务，使相关队列状态一起提交。
@Transactional(propagation=Propagation.MANDATORY)
// 实现代际分配、任务幂等、租约、预算、检查点及发布清单确认；SQL锁和条件更新隔离过期执行者。
public class JdbcProductRebuildRepository implements ProductRebuildRepository {
    // SQL查询任务的固定投影列，并将二进制哈希转换为十六进制。
    private static final String COLUMNS="j.*,LOWER(HEX(j.request_hash)) AS request_hash_hex,LOWER(HEX(j.contract_hash)) AS contract_hash_hex";
    // 保存参数化SQL执行器，由当前对象后续步骤读取。
    private final JdbcTemplate jdbc;
    // 注入JdbcProductRebuildRepository所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public JdbcProductRebuildRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    // 从SQL核验用户、角色及所需权限当前都有效。
    @Override public boolean mayManage(long actor){
        // 返回本步骤结果：从SQL核验用户、角色及所需权限当前都有效。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.role_code='PLATFORM_ADMIN' AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='maintenance:manage'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """,Boolean.class,actor));
    }
    // 从SQL核验用户具备商品修复入口要求的当前权限。
    @Override public boolean mayRepair(long actor){
        // 返回本步骤结果：从SQL核验用户具备商品修复入口要求的当前权限。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                    AND r.role_code IN ('PRODUCT_OPERATOR','PLATFORM_ADMIN'))
                AND (SELECT COUNT(DISTINCT p.permission_code) FROM sys_user_role ur
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id
                  WHERE ur.user_id=? AND p.permission_code IN ('catalog:manage','index-job:manage'))=2
                """,Boolean.class,actor,actor));
    }
    // 按用户与请求幂等键查找既有任务。
    @Override public Optional<ProductRebuildJob> findRequest(long actor,UUID requestId){
        // 按当前业务规则转换并收集候选，保持排名和窗口边界。
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.requested_by=? AND j.idempotency_key=UNHEX(REPLACE(?,'-',''))",this::row,actor,requestId.toString()).stream().findFirst();
    }
    // 按当前索引命名空间与业务标识读取持久化记录，避免跨部署查阅任务。
    @Override public Optional<ProductRebuildJob> find(long id,String namespace){
        // 按当前业务规则转换并收集候选，保持排名和窗口边界。
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.id=? AND j.namespace=?",this::row,id,namespace).stream().findFirst();
    }
    // 校验分页参数并查询当前权限范围内的任务或日志。
    @Override public List<ProductRebuildJob> list(String namespace,Long beforeId,int limit){
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(limit<1||limit>51||beforeId!=null&&beforeId<=0)throw new IllegalArgumentException("Invalid rebuild history page.");
        // 返回本步骤结果：校验分页参数并查询当前权限范围内的任务或日志。
        return beforeId==null?jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.namespace=? ORDER BY j.id DESC LIMIT ?",this::row,namespace,limit)
                :jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.namespace=? AND j.id<? ORDER BY j.id DESC LIMIT ?",this::row,namespace,beforeId,limit);
    }
    // 限定商品ID查询修复任务历史，采用ID游标避免深分页。
    @Override public List<ProductRebuildJob> listRepairs(String namespace,long productId,Long beforeId,int limit){
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(productId<=0||limit<1||limit>21||beforeId!=null&&beforeId<=0)throw new IllegalArgumentException("Invalid product repair history page.");
        // 计算并保存单路搜索或管理端筛选条件，供当前步骤的后续校验或结果组装使用。
        String query="SELECT "+COLUMNS+" FROM ops_product_index_rebuild j FORCE INDEX (idx_product_repair_product_history) WHERE j.namespace=? AND j.repair_product_id=?";
        // 返回本步骤结果：限定商品ID查询修复任务历史，采用ID游标避免深分页。
        return beforeId==null?jdbc.query(query+" ORDER BY j.id DESC LIMIT ?",this::row,namespace,productId,limit)
                :jdbc.query(query+" AND j.id<? ORDER BY j.id DESC LIMIT ?",this::row,namespace,productId,beforeId,limit);
    }
    // 读取当前命名空间仍在进行的重建或发布任务。
    @Override public Optional<ProductRebuildJob> activeJob(String namespace){
        // 按当前业务规则转换并收集候选，保持排名和窗口边界。
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.active_namespace=?",this::row,namespace).stream().findFirst();
    }
    // 取得指定代际的已发布任务，作为模型契约和修复来源的依据。
    @Override public Optional<ProductRebuildJob> publishedGeneration(String namespace,int generation){
        // 按当前业务规则转换并收集候选，保持排名和窗口边界。
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.namespace=? AND j.target_generation=? AND j.status='PUBLISHED'",this::row,namespace,generation).stream().findFirst();
    }
    // 在已分配重建任务上固定修复商品和已发布来源任务。
    @Override public void configureRepair(long jobId,long productId,long sourceJobId,LocalDateTime now){
        // 核验商品标识、来源重建任务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(productId<=0||sourceJobId<=0)throw new IllegalArgumentException("Invalid repair identity.");
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        requireOne(jdbc.update("""
                UPDATE ops_product_index_rebuild j JOIN ops_product_index_rebuild origin
                  ON origin.id=? AND origin.namespace=j.namespace AND origin.target_generation=j.source_generation
                  AND origin.status='PUBLISHED' AND origin.contract_hash=j.contract_hash AND origin.embedding_dimensions=j.embedding_dimensions
                SET j.repair_product_id=?,j.repair_source_job_id=origin.id,j.updated_at=?
                WHERE j.id=? AND j.status='PENDING' AND j.repair_product_id IS NULL AND j.repair_source_job_id IS NULL
                """,sourceJobId,productId,now,jobId));
    }
    // 检查商品是否已登记在此重建清单。
    @Override public boolean hasItem(long jobId,long productId){return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM ops_product_index_rebuild_item WHERE job_id=? AND product_id=?)",Boolean.class,jobId,productId));}
    // 初始化并锁定命名空间代际状态，序列化新代际分配。
    @Override public State lockState(String namespace,int configuredGeneration,int dimensions,LocalDateTime now){
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        jdbc.update("""
                INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,updated_at)
                VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE namespace=namespace
                """,namespace,configuredGeneration,configuredGeneration,dimensions,now);
        // 返回本步骤结果：初始化并锁定命名空间代际状态，序列化新代际分配。
        return jdbc.query("SELECT active_generation,last_allocated_generation,embedding_dimensions,building_job_id FROM ops_product_index_state WHERE namespace=? FOR UPDATE",
                (r,n)->new State(r.getInt(1),r.getInt(2),r.getInt(3),r.getObject(4,Long.class)),namespace).getFirst();
    }
    // 插入任务、确认范围与请求哈希，保留幂等重放所需原始授权信息。
    @Override public ProductRebuildJob insert(long id,String jobNo,String namespace,long actor,ProductRebuildCommand command,String requestHash,int targetGeneration,int dimensions,String fingerprint,LocalDateTime now){
        // 以绑定参数和状态条件更新记录，受影响行数用于确认并发状态仍满足本次操作。
        jdbc.update("""
                INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,
                    source_generation,target_generation,embedding_dimensions,contract_hash,max_products,max_embedding_calls,created_at,updated_at)
                VALUES (?,?,?,?,UNHEX(REPLACE(?,'-','')),UNHEX(?),?,?,?,UNHEX(?),?,?,?,?)
                """,id,jobNo,namespace,actor,command.requestId().toString(),requestHash,command.expectedActiveGeneration(),targetGeneration,dimensions,fingerprint,command.maxProducts(),command.maxEmbeddingCalls(),now,now);
        // 返回本步骤结果：插入任务、确认范围与请求哈希，保留幂等重放所需原始授权信息。
        return find(id,namespace).orElseThrow();
    }
    // 将新任务绑定为命名空间的在建代际，同时递增路由修订号。
    @Override public void bind(String namespace,long jobId,int targetGeneration,LocalDateTime now){
        // 以绑定参数和状态条件更新记录，受影响行数用于确认并发状态仍满足本次操作。
        requireOne(jdbc.update("UPDATE ops_product_index_state SET building_job_id=?,last_allocated_generation=?,revision=revision+1,updated_at=? WHERE namespace=? AND building_job_id IS NULL AND last_allocated_generation<?",jobId,targetGeneration,now,namespace,targetGeneration));
    }
    // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
    @Override public void audit(long actor,String trace,long jobId,String action,String safeJson){
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        String role=jdbc.queryForObject("""
                SELECT r.role_code FROM sys_user_role ur JOIN sys_role r ON r.id=ur.role_id
                  WHERE ur.user_id=? AND r.status='ACTIVE' AND r.role_code IN ('PLATFORM_ADMIN','PRODUCT_OPERATOR')
                  ORDER BY CASE r.role_code WHEN 'PLATFORM_ADMIN' THEN 0 ELSE 1 END LIMIT 1
                """,String.class,actor);
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (?,?,?,?,?,'PRODUCT_INDEX_REBUILD',?,'SUCCESS',CAST(? AS JSON))
                """,IdWorker.getId(),trace,actor,role,action,Long.toString(jobId),safeJson);
    }
    // 领取一个当前可执行任务，生成随机隔离令牌并设置租约到期时间。
    @Override public Optional<ProductRebuildClaim> claim(String namespace,String owner,String token,LocalDateTime now,LocalDateTime until){
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        var candidates=jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_state s STRAIGHT_JOIN ops_product_index_rebuild j ON s.building_job_id=j.id AND s.namespace=j.namespace WHERE s.namespace=? AND s.active_generation=j.source_generation AND s.embedding_dimensions=j.embedding_dimensions AND j.status IN ('PENDING','BUILDING') AND (j.lease_owner IS NULL OR j.lease_until IS NULL OR j.lease_until<=?) AND (j.next_attempt_at IS NULL OR j.next_attempt_at<=?) ORDER BY j.id LIMIT 1 FOR UPDATE SKIP LOCKED",this::row,namespace,now,now);
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(candidates.isEmpty())return Optional.empty();
        // 计算当前已读取的重建任务快照，使用已经校验过的当前批次或快照字段。
        var job=candidates.getFirst();
        // job.contractFingerprint缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if(job.contractFingerprint()==null){terminate(namespace,job.id(),ProductRebuildFailure.CONTRACT_CHANGED,"FAILED",now);
            // 返回无可用记录，调用方不能把缺失任务当作已持有有效租约。
            return Optional.empty();}
        // 已提供job.leaseOwner时才执行该可选分支，不把缺省值当作有效条件。
        if(job.leaseOwner()!=null){terminate(namespace,job.id(),ProductRebuildFailure.WORKER_LEASE_EXPIRED,"FAILED",now);
            // 返回无可用记录，调用方不能把缺失任务当作已持有有效租约。
            return Optional.empty();}
        // 核验当前已读取的重建任务快照、原始请求用户标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!ProductRebuildAuthorization.mayExecute(this,job,job.requestedBy())){terminate(namespace,job.id(),ProductRebuildFailure.REQUESTOR_PERMISSION_REVOKED,"FAILED",now);
            // 返回无可用记录，调用方不能把缺失任务当作已持有有效租约。
            return Optional.empty();}
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        requireOne(jdbc.update("""
                UPDATE ops_product_index_rebuild SET status='BUILDING',lease_owner=?,lease_token=?,lease_until=?,heartbeat_at=?,
                    started_at=COALESCE(started_at,?),next_attempt_at=NULL,error_code=NULL,updated_at=? WHERE id=?
                """,owner,token,until,now,now,now,job.id()));
        // 返回明确存在的当前结果，保留Optional的缺失语义。
        return Optional.of(new ProductRebuildClaim(find(job.id(),namespace).orElseThrow(),owner,token));
    }
    // 锁定路由及任务，并核验本次worker、令牌、契约与有效期仍匹配。
    @Override public Optional<ProductRebuildJob> lockOwned(ProductRebuildClaim claim,LocalDateTime now){
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        var binding=jdbc.query("SELECT building_job_id,active_generation,embedding_dimensions FROM ops_product_index_state WHERE namespace=? FOR UPDATE",(r,n)->new Binding(r.getObject(1,Long.class),r.getInt(2),r.getInt(3)),claim.job().namespace());
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if(binding.isEmpty() || !java.util.Objects.equals(binding.getFirst().jobId(),claim.job().id()) || binding.getFirst().generation()!=claim.job().sourceGeneration() || binding.getFirst().dimensions()!=claim.job().embeddingDimensions())return Optional.empty();
        // 按当前业务规则转换并收集候选，保持排名和窗口边界。
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.id=? AND j.namespace=? AND j.status='BUILDING' AND j.lease_owner=? AND j.lease_token=? AND j.lease_until>? AND j.source_generation=? AND j.target_generation=? AND j.embedding_dimensions=? AND j.contract_hash=UNHEX(?) FOR UPDATE",this::row,claim.job().id(),claim.job().namespace(),claim.owner(),claim.token(),now,claim.job().sourceGeneration(),claim.job().targetGeneration(),claim.job().embeddingDimensions(),claim.job().contractFingerprint()).stream().findFirst();
    }
    // 只有任务、worker及隔离令牌仍匹配时才延长租约。
    @Override public boolean heartbeat(ProductRebuildClaim claim,LocalDateTime now,LocalDateTime until){
        // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
        if(lockOwned(claim,now).isEmpty())return false;
        // 返回本步骤结果：只有任务、worker及隔离令牌仍匹配时才延长租约。
        return jdbc.update("UPDATE ops_product_index_rebuild SET lease_until=?,heartbeat_at=?,updated_at=? WHERE id=?",until,now,now,claim.job().id())==1;
    }
    // 在预算上限内增加预留模型调用次数，使用条件更新防止并发超支。
    @Override public void reserveEmbeddingCalls(long jobId,int attempts,LocalDateTime now){
        // 使用绑定参数插入当前业务记录，唯一约束负责防止并发重复。
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET embedding_call_count=embedding_call_count+?,updated_at=? WHERE id=? AND status='BUILDING' AND embedding_call_count+?<=max_embedding_calls",attempts,now,jobId,attempts));
    }
    // 在当前任务所有权下记录已完成商品及版本，并推进扫描游标。
    @Override public void checkpoint(long jobId,long productId,long projectedVersion,LocalDateTime now){
        // 使用绑定参数插入当前业务记录，唯一约束负责防止并发重复。
        jdbc.update("INSERT INTO ops_product_index_rebuild_item(job_id,product_id,projected_version,updated_at) VALUES (?,?,?,?)",jobId,productId,projectedVersion,now);
        // 以绑定参数和状态条件更新记录，受影响行数用于确认并发状态仍满足本次操作。
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET processed_count=processed_count+1,scan_after_id=?,updated_at=? WHERE id=? AND scan_after_id<? AND processed_count<max_products AND status='BUILDING'",productId,now,jobId,productId));
    }
    // 本批结束时释放租约，根据是否全部扫描完成转入READY或保留BUILDING。
    @Override public void release(long jobId,boolean ready,LocalDateTime now){
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        requireOne(jdbc.update("""
                UPDATE ops_product_index_rebuild j SET status=?,lease_owner=NULL,lease_token=NULL,lease_until=NULL,heartbeat_at=NULL,updated_at=?
                WHERE id=? AND status='BUILDING' AND processed_count=(SELECT COUNT(*) FROM ops_product_index_rebuild_item i WHERE i.job_id=j.id)
                """,ready?"READY":"BUILDING",now,jobId));
    }
    // 结束尚未发布的失败或取消任务，同时解除在建路由绑定并释放租约。
    @Override public boolean terminate(String namespace,long jobId,ProductRebuildFailure code,String terminalStatus,LocalDateTime now){
        // 核验任务终态之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!Set.of("FAILED","CANCELLED").contains(terminalStatus))throw new IllegalArgumentException("Invalid rebuild terminal state.");
        // 返回本步骤结果：结束尚未发布的失败或取消任务，同时解除在建路由绑定并释放租约。
        return jdbc.update("""
                UPDATE ops_product_index_state s JOIN ops_product_index_rebuild j ON j.id=s.building_job_id
                SET j.status=?,j.error_code=?,j.finished_at=?,j.updated_at=?,j.lease_owner=NULL,j.lease_token=NULL,
                    j.lease_until=NULL,j.heartbeat_at=NULL,j.next_attempt_at=NULL,
                    s.building_job_id=NULL,s.revision=s.revision+1,s.updated_at=?
                WHERE s.namespace=? AND j.namespace=? AND j.id=? AND j.status IN ('PENDING','BUILDING','READY')
                """,terminalStatus,code.name(),now,now,now,namespace,namespace,jobId)>0;
    }
    // 对指定命名空间的重建任务加行锁。
    @Override public Optional<ProductRebuildJob> lockJob(long id,String namespace){
        // 按当前业务规则转换并收集候选，保持排名和窗口边界。
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.id=? AND j.namespace=? FOR UPDATE",this::row,id,namespace).stream().findFirst();
    }
    // 读取此任务最近明确授权发布的用户。
    @Override public Long publisher(long jobId){return jdbc.queryForObject("SELECT published_by FROM ops_product_index_rebuild WHERE id=?",Long.class,jobId);}
    // 把READY任务转为PUBLISHING并记录发布授权者。
    @Override public void beginPublication(long jobId,long actor,LocalDateTime now){
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET status='PUBLISHING',published_by=?,publish_requested_at=?,next_attempt_at=NULL,error_code=NULL,updated_at=? WHERE id=? AND status='READY' AND lease_owner IS NULL",actor,now,now,jobId));
    }
    // 在保持PUBLISHING的前提下更新发布授权者并释放旧租约，让别名对账继续。
    @Override public void reauthorizePublication(long jobId,long actor,LocalDateTime now){
        // An old in-flight ES call can still complete; keep PUBLISHING and let alias reconciliation finish it.
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET published_by=?,publish_requested_at=?,lease_owner=NULL,lease_token=NULL,lease_until=NULL,heartbeat_at=NULL,next_attempt_at=NULL,error_code=NULL,updated_at=? WHERE id=? AND status='PUBLISHING'",actor,now,now,jobId));
    }
    // 领取可恢复的PUBLISHING任务，支持ES已切换而SQL尚未完成的情况。
    @Override public Optional<ProductPublicationClaim> claimPublication(String namespace,String owner,String token,LocalDateTime now,LocalDateTime until){
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        var rows=jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_state s STRAIGHT_JOIN ops_product_index_rebuild j ON s.namespace=j.active_namespace AND s.namespace=j.namespace WHERE s.namespace=? AND j.status='PUBLISHING' AND j.published_by IS NOT NULL AND s.embedding_dimensions=j.embedding_dimensions AND ((s.active_generation=j.source_generation AND s.building_job_id=j.id) OR (s.active_generation=j.target_generation AND s.building_job_id IS NULL)) AND (j.lease_owner IS NULL OR j.lease_until IS NULL OR j.lease_until<=?) AND (j.next_attempt_at IS NULL OR j.next_attempt_at<=?) ORDER BY j.id LIMIT 1 FOR UPDATE SKIP LOCKED",this::row,namespace,now,now);
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(rows.isEmpty())return Optional.empty();
        // 计算当前已读取的重建任务快照，使用已经校验过的当前批次或快照字段。
        var job=rows.getFirst();
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET lease_owner=?,lease_token=?,lease_until=?,heartbeat_at=?,publish_attempts=LEAST(publish_attempts+1,2147483647),updated_at=? WHERE id=?",owner,token,until,now,now,job.id()));
        // 返回明确存在的当前结果，保留Optional的缺失语义。
        return Optional.of(new ProductPublicationClaim(find(job.id(),namespace).orElseThrow(),publisher(job.id()),owner,token));
    }
    // 锁定路由和发布任务，校验源/目标代际关系以及发布授权者、租约和契约。
    @Override public Optional<State> lockPublication(ProductPublicationClaim claim,LocalDateTime now){
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        var j=claim.job();
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        var rows=jdbc.query("SELECT active_generation,last_allocated_generation,embedding_dimensions,building_job_id FROM ops_product_index_state WHERE namespace=? FOR UPDATE",(r,n)->new State(r.getInt(1),r.getInt(2),r.getInt(3),r.getObject(4,Long.class)),j.namespace());
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(rows.isEmpty())return Optional.empty();
        // 取得已确认非空批次中的首个state，沿用查询或召回返回顺序。
        var state=rows.getFirst();
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if(state.dimensions()!=j.embeddingDimensions()||!(state.activeGeneration()==j.sourceGeneration()&&Objects.equals(state.buildingJobId(),j.id())||state.activeGeneration()==j.targetGeneration()&&state.buildingJobId()==null))return Optional.empty();
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        var valid=jdbc.query("SELECT id FROM ops_product_index_rebuild WHERE id=? AND namespace=? AND status='PUBLISHING' AND published_by=? AND lease_owner=? AND lease_token=? AND lease_until>? AND source_generation=? AND target_generation=? AND embedding_dimensions=? AND contract_hash=UNHEX(?) FOR UPDATE",(r,n)->r.getLong(1),j.id(),j.namespace(),claim.publishedBy(),claim.owner(),claim.token(),now,j.sourceGeneration(),j.targetGeneration(),j.embeddingDimensions(),j.contractFingerprint());
        // 返回无可用记录，调用方不能把缺失任务当作已持有有效租约。
        return valid.isEmpty()?Optional.empty():Optional.of(state);
    }
    // 在发布凭据仍有效时续租，防止旧发布worker推进状态。
    @Override public boolean heartbeatPublication(ProductPublicationClaim claim,LocalDateTime now,LocalDateTime until){
        // 只有当前worker及本次隔离令牌仍持有有效租约时才允许推进任务。
        if(lockPublication(claim,now).isEmpty())return false;
        // 返回本步骤结果：在发布凭据仍有效时续租，防止旧发布worker推进状态。
        return jdbc.update("UPDATE ops_product_index_rebuild SET lease_until=?,heartbeat_at=?,updated_at=? WHERE id=?",until,now,now,claim.job().id())==1;
    }
    // 按商品游标读取有界重建清单，可只读取尚未确认的条目。
    @Override public List<Item> items(long jobId,long afterId,int limit,boolean unacknowledgedOnly){
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(afterId<0||limit<1||limit>100)throw new IllegalArgumentException("Invalid rebuild manifest page.");
        // 按当前已校验字段构造Item，交给调用方使用。
        return jdbc.query("SELECT product_id,projected_version FROM ops_product_index_rebuild_item WHERE job_id=? AND product_id>?"+(unacknowledgedOnly?" AND acknowledged=0":"")+" ORDER BY product_id LIMIT ?",(r,n)->new Item(r.getLong(1),r.getLong(2)),jobId,afterId,limit);
    }
    // 统计重建清单中的商品数量，用于发布完整性校验。
    @Override public long itemCount(long jobId){return jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=?",Long.class,jobId);}
    // 以源代际和在建绑定为条件，将SQL活跃路由推进至目标代际。
    @Override public void activatePublication(ProductPublicationClaim claim,LocalDateTime now){
        // 以绑定参数和状态条件更新记录，受影响行数用于确认并发状态仍满足本次操作。
        var j=claim.job();
        // 以绑定参数和状态条件更新记录，受影响行数用于确认并发状态仍满足本次操作。
        requireOne(jdbc.update("UPDATE ops_product_index_state SET active_generation=?,building_job_id=NULL,revision=revision+1,updated_at=? WHERE namespace=? AND active_generation=? AND building_job_id=? AND embedding_dimensions=?",j.targetGeneration(),now,j.namespace(),j.sourceGeneration(),j.id(),j.embeddingDimensions()));
    }
    // 将已完成目录版本确认的商品清单条目标记为已确认。
    @Override public void acknowledgeItem(long jobId,long productId,LocalDateTime now){
        // 以绑定参数和状态条件更新记录，受影响行数用于确认并发状态仍满足本次操作。
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild_item SET acknowledged=1,updated_at=? WHERE job_id=? AND product_id=? AND acknowledged=0",now,jobId,productId));
    }
    // 只有清单数量一致且全部确认后，才将发布任务置为PUBLISHED并释放租约。
    @Override public void finishPublication(ProductPublicationClaim claim,LocalDateTime now){
        // 以绑定参数和状态条件更新记录，受影响行数用于确认并发状态仍满足本次操作。
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild j SET status='PUBLISHED',finished_at=?,updated_at=?,error_code=NULL,next_attempt_at=NULL,lease_owner=NULL,lease_token=NULL,lease_until=NULL,heartbeat_at=NULL WHERE j.id=? AND j.status='PUBLISHING' AND j.processed_count=(SELECT COUNT(*) FROM ops_product_index_rebuild_item i WHERE i.job_id=j.id) AND NOT EXISTS(SELECT 1 FROM ops_product_index_rebuild_item i WHERE i.job_id=j.id AND i.acknowledged=0)",now,now,claim.job().id()));
    }
    // 记录发布固定错误和下次尝试时间，保留PUBLISHING状态用于恢复。
    @Override public void deferPublication(ProductPublicationClaim claim,ProductPublicationFailure code,LocalDateTime next,LocalDateTime now){
        // 以绑定参数和状态条件更新记录，受影响行数用于确认并发状态仍满足本次操作。
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET error_code=?,next_attempt_at=?,updated_at=?,lease_owner=NULL,lease_token=NULL,lease_until=NULL,heartbeat_at=NULL WHERE id=? AND status='PUBLISHING' AND lease_owner=? AND lease_token=?",code.name(),next,now,claim.job().id(),claim.owner(),claim.token()));
    }

    // 命名空间当前在建任务、活跃代际和向量维度。
    private record Binding(Long jobId,int generation,int dimensions) { }
    // 从SQL结果行还原内部任务快照，包含授权、代际、预算和租约。
    private ProductRebuildJob row(ResultSet r,int ignored)throws SQLException{
        // 返回重建任务内部持久化快照对象。
        return new ProductRebuildJob(r.getLong("id"),r.getString("job_no"),r.getString("namespace"),r.getLong("requested_by"),r.getString("request_hash_hex"),r.getInt("source_generation"),r.getInt("target_generation"),r.getInt("embedding_dimensions"),r.getString("contract_hash_hex"),r.getInt("max_products"),r.getInt("max_embedding_calls"),r.getInt("processed_count"),r.getInt("embedding_call_count"),r.getLong("scan_after_id"),r.getString("status"),r.getString("error_code"),r.getString("lease_owner"),r.getString("lease_token"),r.getObject("lease_until",LocalDateTime.class),r.getObject("created_at",LocalDateTime.class),r.getObject("started_at",LocalDateTime.class),r.getObject("finished_at",LocalDateTime.class),r.getObject("repair_product_id",Long.class),r.getObject("repair_source_job_id",Long.class));
    }
    // 要求条件更新恰好命中一行，否则以状态冲突中断当前事务。
    private void requireOne(int count){if(count!=1)throw new IllegalStateException("Rebuild state changed while applying its fenced transaction.");}
}
