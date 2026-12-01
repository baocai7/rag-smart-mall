// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入IdWorker，生成持久化任务或审计主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入*，按JDBC类型读取/绑定SQL数据。
import java.sql.*;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入JdbcTemplate，通过参数化JDBC访问数据库。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 将清理任务、UUID身份、幂等键和租约存入SQL，领取时跳过已锁行，受保护更新同时限制状态、授权者和令牌。
public class JdbcProductCleanupRepository implements ProductCleanupRepository {
    // 清理任务固定投影列，附带请求哈希和预览哈希的十六进制值。
    private static final String C="c.*,LOWER(HEX(c.request_hash)) request_hash_hex,LOWER(HEX(c.preview_hash)) preview_hash_hex";
    // 清除worker、隔离令牌、租约到期及心跳字段的固定SQL片段。
    private static final String CLEAR="lease_owner=NULL,lease_token=NULL,lease_until=NULL,heartbeat_at=NULL";
    // 保存参数化SQL执行器，由当前对象后续步骤读取。
    private final JdbcTemplate jdbc;
    // 注入JdbcProductCleanupRepository所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public JdbcProductCleanupRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    // 锁定当前索引命名空间，序列化代际相关清理操作。
    @Override public boolean lockNamespace(String ns){return !jdbc.query("SELECT namespace FROM ops_product_index_state WHERE namespace=? FOR UPDATE",(r,n)->r.getString(1),ns).isEmpty();}
    // 按用户与请求幂等键查找既有任务。
    @Override public Optional<ProductCleanupTask> findRequest(long actor,UUID id){return query("c.requested_by=? AND c.request_key=UNHEX(REPLACE(?,'-',''))",actor,id.toString());}
    // 按当前索引命名空间与业务标识读取持久化记录，避免跨部署查阅任务。
    @Override public Optional<ProductCleanupTask> find(long id,String ns){return query("c.id=? AND c.namespace=?",id,ns);}
    // 查找同一代际及UUID的既有清理任务，防止重复授权同一索引实例。
    @Override public Optional<ProductCleanupTask> incarnation(String ns,int generation,String uuid){return query("c.namespace=? AND c.target_generation=? AND c.index_uuid=?",ns,generation,uuid);}
    // 使用服务端构造的条件片段和绑定参数读取清理任务。
    private Optional<ProductCleanupTask> query(String where,Object...args){return jdbc.query("SELECT "+C+" FROM ops_product_index_cleanup c WHERE "+where,this::row,args).stream().findFirst();}
    // 校验分页参数并查询当前权限范围内的任务或日志。
    @Override public List<ProductCleanupTask> list(String ns,Long cursor,int limit){if(limit<1||limit>21||cursor!=null&&cursor<=0)throw new IllegalArgumentException("Invalid cleanup history.");
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        return cursor==null?jdbc.query("SELECT "+C+" FROM ops_product_index_cleanup c WHERE c.namespace=? ORDER BY c.id DESC LIMIT ?",this::row,ns,limit):jdbc.query("SELECT "+C+" FROM ops_product_index_cleanup c WHERE c.namespace=? AND c.id<? ORDER BY c.id DESC LIMIT ?",this::row,ns,cursor,limit);}
    // 从最近的缺失对账审计读取确认哈希，支持相同确认的幂等重放。
    @Override public Optional<String> reconciliationHash(long id){
        // 过滤缺失或不符合当前条件的数据，避免非法投影进入最终结果。
        return jdbc.query("SELECT JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.confirmationHash')) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_CLEANUP' AND target_id=? AND action_code='PRODUCT_INDEX_CLEANUP_RECONCILED' ORDER BY id DESC LIMIT 1",(r,n)->r.getString(1),Long.toString(id)).stream().filter(Objects::nonNull).findFirst();
    }
    // 生成任务或审计记录主键；标识分配不依赖外部请求传入的任意ID。
    @Override public void audit(long actor,String trace,long id,String action,String json){jdbc.update("INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json) VALUES (?,?,?,'PLATFORM_ADMIN',?,'PRODUCT_INDEX_CLEANUP',?,'SUCCESS',CAST(? AS JSON))",IdWorker.getId(),trace,actor,action,Long.toString(id),json);}
    // 插入任务、确认范围与请求哈希，保留幂等重放所需原始授权信息。
    @Override public void insert(ProductCleanupTask t,UUID requestId,LocalDateTime now){one(jdbc.update("""
        INSERT INTO ops_product_index_cleanup(id,task_no,namespace,source_job_id,requested_by,authorized_by,request_key,request_hash,target_generation,embedding_dimensions,index_uuid,preview_hash,created_at,updated_at)
        VALUES (?,?,?,?,?,?,UNHEX(REPLACE(?,'-','')),UNHEX(?),?,?,?,UNHEX(?),?,?)
        """,t.id(),t.taskNo(),t.namespace(),t.sourceJobId(),t.requestedBy(),t.authorizedBy(),requestId.toString(),t.requestHash(),t.generation(),t.dimensions(),t.indexUuid(),t.previewHash(),now,now));}
    // 按任务ID及命名空间加行锁，后续状态迁移在同一事务内完成。
    @Override public Optional<ProductCleanupTask> lock(long id,String ns){return query("c.id=? AND c.namespace=? FOR UPDATE",id,ns);}
    // 领取一个当前可执行任务，生成随机隔离令牌并设置租约到期时间。
    @Override public Optional<ProductCleanupClaim> claim(String ns,String owner,String token,LocalDateTime now,LocalDateTime until){
        // 锁定目标数据库记录，后续状态判断和更新在同一事务中完成；SKIP LOCKED时跳过其他worker已占用的任务。
        var rows=jdbc.query("SELECT "+C+" FROM ops_product_index_cleanup c WHERE c.namespace=? AND c.status IN ('PENDING','DELETING') AND (c.lease_owner IS NULL OR c.lease_until IS NULL OR c.lease_until<=?) AND (c.next_attempt_at IS NULL OR c.next_attempt_at<=?) ORDER BY c.id LIMIT 1 FOR UPDATE SKIP LOCKED",this::row,ns,now,now);
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(rows.isEmpty())return Optional.empty();
        // 计算清理任务快照，使用已经校验过的当前批次或快照字段。
        var t=rows.getFirst();
        // 以绑定参数和状态条件更新记录，受影响行数用于确认并发状态仍满足本次操作。
        one(jdbc.update("UPDATE ops_product_index_cleanup SET status='DELETING',lease_owner=?,lease_token=?,lease_until=?,heartbeat_at=?,started_at=COALESCE(started_at,?),next_attempt_at=NULL,updated_at=? WHERE id=?",owner,token,until,now,now,now,t.id()));
        // 返回明确存在的当前结果，保留Optional的缺失语义。
        return Optional.of(new ProductCleanupClaim(find(t.id(),ns).orElseThrow(),owner,token));
    }
    // 锁定仍匹配任务、授权者、worker、令牌及有效期的清理记录。
    @Override public Optional<ProductCleanupTask> owned(ProductCleanupClaim c,LocalDateTime now){return query("c.id=? AND c.namespace=? AND c.status='DELETING' AND c.authorized_by=? AND c.lease_owner=? AND c.lease_token=? AND c.lease_until>? FOR UPDATE",c.task().id(),c.task().namespace(),c.task().authorizedBy(),c.owner(),c.token(),now);}
    // 只有任务、worker及隔离令牌仍匹配时才延长租约。
    @Override public boolean heartbeat(ProductCleanupClaim c,LocalDateTime now,LocalDateTime until){return jdbc.update("UPDATE ops_product_index_cleanup SET lease_until=?,heartbeat_at=?,updated_at=? WHERE id=? AND namespace=? AND status='DELETING' AND authorized_by=? AND lease_owner=? AND lease_token=? AND lease_until>?",until,now,now,c.task().id(),c.task().namespace(),c.task().authorizedBy(),c.owner(),c.token(),now)==1;}
    // 在真实删除前递增累计和本轮尝试计数，防止失败重试绕过预算。
    @Override public void attempt(long id,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET delete_attempt_count=delete_attempt_count+1,retry_attempt_count=retry_attempt_count+1,error_code=NULL,updated_at=? WHERE id=? AND retry_attempt_count<3",now,id));}
    // 只在租约仍有效时确认任务结果并清除租约状态。
    @Override public void complete(long id,ProductIndexRemoval.Result outcome,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET status='COMPLETED',outcome=?,error_code=NULL,finished_at=?,next_attempt_at=NULL,"+CLEAR+",updated_at=? WHERE id=?",outcome.name(),now,now,id));}
    // 暂停自动执行并进入REVIEW_REQUIRED，清除当前租约等待新的明确确认。
    @Override public void review(long id,String error,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET status='REVIEW_REQUIRED',error_code=?,next_attempt_at=NULL,"+CLEAR+",updated_at=? WHERE id=?",error,now,id));}
    // 保持操作尚未确定的状态，记录固定原因并安排下次对账或重试。
    @Override public void defer(long id,String error,LocalDateTime next,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET error_code=?,next_attempt_at=?,"+CLEAR+",updated_at=? WHERE id=?",error,next,now,id));}
    // 要求任务尚可取消并保持明确授权范围，写入取消终态和审计。
    @Override public void cancel(long id,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET status='CANCELLED',finished_at=?,next_attempt_at=NULL,"+CLEAR+",updated_at=? WHERE id=? AND delete_attempt_count=0",now,now,id));}
    // 在重新复核候选后更新授权者和预览指纹，重置本轮重试计数并重新排队。
    @Override public void resume(long id,long actor,String hash,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET status='PENDING',authorized_by=?,preview_hash=UNHEX(?),retry_attempt_count=0,error_code=NULL,finished_at=NULL,next_attempt_at=NULL,"+CLEAR+",updated_at=? WHERE id=? AND status IN ('REVIEW_REQUIRED','CANCELLED')",actor,hash,now,id));}
    // 要求状态更新恰好影响一条记录，避免丢失并发状态变化。
    private void one(int n){if(n!=1)throw new IllegalStateException("Cleanup state changed.");}
    // 从SQL结果行还原内部任务快照，包含授权、代际、预算和租约。
    private ProductCleanupTask row(ResultSet r,int n)throws SQLException{return new ProductCleanupTask(r.getLong("id"),r.getString("task_no"),r.getString("namespace"),r.getLong("source_job_id"),r.getLong("requested_by"),r.getLong("authorized_by"),r.getString("request_hash_hex"),r.getInt("target_generation"),r.getInt("embedding_dimensions"),r.getString("index_uuid"),r.getString("preview_hash_hex"),r.getString("status"),r.getInt("delete_attempt_count"),r.getInt("retry_attempt_count"),r.getString("outcome"),r.getString("error_code"),r.getString("lease_owner"),r.getString("lease_token"),r.getObject("lease_until",LocalDateTime.class),r.getObject("created_at",LocalDateTime.class),r.getObject("started_at",LocalDateTime.class),r.getObject("finished_at",LocalDateTime.class));}
}
