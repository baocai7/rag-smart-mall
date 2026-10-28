package com.example.smartmall.search.infrastructure;

import com.example.smartmall.search.domain.*;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProductCleanupRepository implements ProductCleanupRepository {
    private static final String C="c.*,LOWER(HEX(c.request_hash)) request_hash_hex,LOWER(HEX(c.preview_hash)) preview_hash_hex";
    private static final String CLEAR="lease_owner=NULL,lease_token=NULL,lease_until=NULL,heartbeat_at=NULL";
    private final JdbcTemplate jdbc;
    public JdbcProductCleanupRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Override public boolean lockNamespace(String ns){return !jdbc.query("SELECT namespace FROM ops_product_index_state WHERE namespace=? FOR UPDATE",(r,n)->r.getString(1),ns).isEmpty();}
    @Override public Optional<ProductCleanupTask> findRequest(long actor,UUID id){return query("c.requested_by=? AND c.request_key=UNHEX(REPLACE(?,'-',''))",actor,id.toString());}
    @Override public Optional<ProductCleanupTask> find(long id,String ns){return query("c.id=? AND c.namespace=?",id,ns);}
    @Override public Optional<ProductCleanupTask> incarnation(String ns,int generation,String uuid){return query("c.namespace=? AND c.target_generation=? AND c.index_uuid=?",ns,generation,uuid);}
    private Optional<ProductCleanupTask> query(String where,Object...args){return jdbc.query("SELECT "+C+" FROM ops_product_index_cleanup c WHERE "+where,this::row,args).stream().findFirst();}
    @Override public List<ProductCleanupTask> list(String ns,Long cursor,int limit){if(limit<1||limit>21||cursor!=null&&cursor<=0)throw new IllegalArgumentException("Invalid cleanup history.");return cursor==null?jdbc.query("SELECT "+C+" FROM ops_product_index_cleanup c WHERE c.namespace=? ORDER BY c.id DESC LIMIT ?",this::row,ns,limit):jdbc.query("SELECT "+C+" FROM ops_product_index_cleanup c WHERE c.namespace=? AND c.id<? ORDER BY c.id DESC LIMIT ?",this::row,ns,cursor,limit);}
    @Override public Optional<String> reconciliationHash(long id){
        return jdbc.query("SELECT JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.confirmationHash')) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_CLEANUP' AND target_id=? AND action_code='PRODUCT_INDEX_CLEANUP_RECONCILED' ORDER BY id DESC LIMIT 1",(r,n)->r.getString(1),Long.toString(id)).stream().filter(Objects::nonNull).findFirst();
    }
    @Override public void audit(long actor,String trace,long id,String action,String json){jdbc.update("INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json) VALUES (?,?,?,'PLATFORM_ADMIN',?,'PRODUCT_INDEX_CLEANUP',?,'SUCCESS',CAST(? AS JSON))",IdWorker.getId(),trace,actor,action,Long.toString(id),json);}
    @Override public void insert(ProductCleanupTask t,UUID requestId,LocalDateTime now){one(jdbc.update("""
        INSERT INTO ops_product_index_cleanup(id,task_no,namespace,source_job_id,requested_by,authorized_by,request_key,request_hash,target_generation,embedding_dimensions,index_uuid,preview_hash,created_at,updated_at)
        VALUES (?,?,?,?,?,?,UNHEX(REPLACE(?,'-','')),UNHEX(?),?,?,?,UNHEX(?),?,?)
        """,t.id(),t.taskNo(),t.namespace(),t.sourceJobId(),t.requestedBy(),t.authorizedBy(),requestId.toString(),t.requestHash(),t.generation(),t.dimensions(),t.indexUuid(),t.previewHash(),now,now));}
    @Override public Optional<ProductCleanupTask> lock(long id,String ns){return query("c.id=? AND c.namespace=? FOR UPDATE",id,ns);}
    @Override public Optional<ProductCleanupClaim> claim(String ns,String owner,String token,LocalDateTime now,LocalDateTime until){
        var rows=jdbc.query("SELECT "+C+" FROM ops_product_index_cleanup c WHERE c.namespace=? AND c.status IN ('PENDING','DELETING') AND (c.lease_owner IS NULL OR c.lease_until IS NULL OR c.lease_until<=?) AND (c.next_attempt_at IS NULL OR c.next_attempt_at<=?) ORDER BY c.id LIMIT 1 FOR UPDATE SKIP LOCKED",this::row,ns,now,now);
        if(rows.isEmpty())return Optional.empty();var t=rows.getFirst();one(jdbc.update("UPDATE ops_product_index_cleanup SET status='DELETING',lease_owner=?,lease_token=?,lease_until=?,heartbeat_at=?,started_at=COALESCE(started_at,?),next_attempt_at=NULL,updated_at=? WHERE id=?",owner,token,until,now,now,now,t.id()));
        return Optional.of(new ProductCleanupClaim(find(t.id(),ns).orElseThrow(),owner,token));
    }
    @Override public Optional<ProductCleanupTask> owned(ProductCleanupClaim c,LocalDateTime now){return query("c.id=? AND c.namespace=? AND c.status='DELETING' AND c.authorized_by=? AND c.lease_owner=? AND c.lease_token=? AND c.lease_until>? FOR UPDATE",c.task().id(),c.task().namespace(),c.task().authorizedBy(),c.owner(),c.token(),now);}
    @Override public boolean heartbeat(ProductCleanupClaim c,LocalDateTime now,LocalDateTime until){return jdbc.update("UPDATE ops_product_index_cleanup SET lease_until=?,heartbeat_at=?,updated_at=? WHERE id=? AND namespace=? AND status='DELETING' AND authorized_by=? AND lease_owner=? AND lease_token=? AND lease_until>?",until,now,now,c.task().id(),c.task().namespace(),c.task().authorizedBy(),c.owner(),c.token(),now)==1;}
    @Override public void attempt(long id,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET delete_attempt_count=delete_attempt_count+1,retry_attempt_count=retry_attempt_count+1,error_code=NULL,updated_at=? WHERE id=? AND retry_attempt_count<3",now,id));}
    @Override public void complete(long id,ProductIndexRemoval.Result outcome,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET status='COMPLETED',outcome=?,error_code=NULL,finished_at=?,next_attempt_at=NULL,"+CLEAR+",updated_at=? WHERE id=?",outcome.name(),now,now,id));}
    @Override public void review(long id,String error,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET status='REVIEW_REQUIRED',error_code=?,next_attempt_at=NULL,"+CLEAR+",updated_at=? WHERE id=?",error,now,id));}
    @Override public void defer(long id,String error,LocalDateTime next,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET error_code=?,next_attempt_at=?,"+CLEAR+",updated_at=? WHERE id=?",error,next,now,id));}
    @Override public void cancel(long id,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET status='CANCELLED',finished_at=?,next_attempt_at=NULL,"+CLEAR+",updated_at=? WHERE id=? AND delete_attempt_count=0",now,now,id));}
    @Override public void resume(long id,long actor,String hash,LocalDateTime now){one(jdbc.update("UPDATE ops_product_index_cleanup SET status='PENDING',authorized_by=?,preview_hash=UNHEX(?),retry_attempt_count=0,error_code=NULL,finished_at=NULL,next_attempt_at=NULL,"+CLEAR+",updated_at=? WHERE id=? AND status IN ('REVIEW_REQUIRED','CANCELLED')",actor,hash,now,id));}
    private void one(int n){if(n!=1)throw new IllegalStateException("Cleanup state changed.");}
    private ProductCleanupTask row(ResultSet r,int n)throws SQLException{return new ProductCleanupTask(r.getLong("id"),r.getString("task_no"),r.getString("namespace"),r.getLong("source_job_id"),r.getLong("requested_by"),r.getLong("authorized_by"),r.getString("request_hash_hex"),r.getInt("target_generation"),r.getInt("embedding_dimensions"),r.getString("index_uuid"),r.getString("preview_hash_hex"),r.getString("status"),r.getInt("delete_attempt_count"),r.getInt("retry_attempt_count"),r.getString("outcome"),r.getString("error_code"),r.getString("lease_owner"),r.getString("lease_token"),r.getObject("lease_until",LocalDateTime.class),r.getObject("created_at",LocalDateTime.class),r.getObject("started_at",LocalDateTime.class),r.getObject("finished_at",LocalDateTime.class));}
}
