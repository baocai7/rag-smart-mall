package com.example.smartmall.search.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.search.domain.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;

@Repository
@Transactional(propagation=Propagation.MANDATORY)
public class JdbcProductRebuildRepository implements ProductRebuildRepository {
    private static final String COLUMNS="j.*,LOWER(HEX(j.request_hash)) AS request_hash_hex,LOWER(HEX(j.contract_hash)) AS contract_hash_hex";
    private final JdbcTemplate jdbc;
    public JdbcProductRebuildRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Override public boolean mayManage(long actor){
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.role_code='PLATFORM_ADMIN' AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='maintenance:manage'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """,Boolean.class,actor));
    }
    @Override public boolean mayRepair(long actor){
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
    @Override public Optional<ProductRebuildJob> findRequest(long actor,UUID requestId){
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.requested_by=? AND j.idempotency_key=UNHEX(REPLACE(?,'-',''))",this::row,actor,requestId.toString()).stream().findFirst();
    }
    @Override public Optional<ProductRebuildJob> find(long id,String namespace){
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.id=? AND j.namespace=?",this::row,id,namespace).stream().findFirst();
    }
    @Override public List<ProductRebuildJob> list(String namespace,Long beforeId,int limit){
        if(limit<1||limit>51||beforeId!=null&&beforeId<=0)throw new IllegalArgumentException("Invalid rebuild history page.");
        return beforeId==null?jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.namespace=? ORDER BY j.id DESC LIMIT ?",this::row,namespace,limit)
                :jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.namespace=? AND j.id<? ORDER BY j.id DESC LIMIT ?",this::row,namespace,beforeId,limit);
    }
    @Override public List<ProductRebuildJob> listRepairs(String namespace,long productId,Long beforeId,int limit){
        if(productId<=0||limit<1||limit>21||beforeId!=null&&beforeId<=0)throw new IllegalArgumentException("Invalid product repair history page.");
        String query="SELECT "+COLUMNS+" FROM ops_product_index_rebuild j FORCE INDEX (idx_product_repair_product_history) WHERE j.namespace=? AND j.repair_product_id=?";
        return beforeId==null?jdbc.query(query+" ORDER BY j.id DESC LIMIT ?",this::row,namespace,productId,limit)
                :jdbc.query(query+" AND j.id<? ORDER BY j.id DESC LIMIT ?",this::row,namespace,productId,beforeId,limit);
    }
    @Override public Optional<ProductRebuildJob> activeJob(String namespace){
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.active_namespace=?",this::row,namespace).stream().findFirst();
    }
    @Override public Optional<ProductRebuildJob> publishedGeneration(String namespace,int generation){
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.namespace=? AND j.target_generation=? AND j.status='PUBLISHED'",this::row,namespace,generation).stream().findFirst();
    }
    @Override public void configureRepair(long jobId,long productId,long sourceJobId,LocalDateTime now){
        if(productId<=0||sourceJobId<=0)throw new IllegalArgumentException("Invalid repair identity.");
        requireOne(jdbc.update("""
                UPDATE ops_product_index_rebuild j JOIN ops_product_index_rebuild origin
                  ON origin.id=? AND origin.namespace=j.namespace AND origin.target_generation=j.source_generation
                  AND origin.status='PUBLISHED' AND origin.contract_hash=j.contract_hash AND origin.embedding_dimensions=j.embedding_dimensions
                SET j.repair_product_id=?,j.repair_source_job_id=origin.id,j.updated_at=?
                WHERE j.id=? AND j.status='PENDING' AND j.repair_product_id IS NULL AND j.repair_source_job_id IS NULL
                """,sourceJobId,productId,now,jobId));
    }
    @Override public boolean hasItem(long jobId,long productId){return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM ops_product_index_rebuild_item WHERE job_id=? AND product_id=?)",Boolean.class,jobId,productId));}
    @Override public State lockState(String namespace,int configuredGeneration,int dimensions,LocalDateTime now){
        jdbc.update("""
                INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,updated_at)
                VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE namespace=namespace
                """,namespace,configuredGeneration,configuredGeneration,dimensions,now);
        return jdbc.query("SELECT active_generation,last_allocated_generation,embedding_dimensions,building_job_id FROM ops_product_index_state WHERE namespace=? FOR UPDATE",
                (r,n)->new State(r.getInt(1),r.getInt(2),r.getInt(3),r.getObject(4,Long.class)),namespace).getFirst();
    }
    @Override public ProductRebuildJob insert(long id,String jobNo,String namespace,long actor,ProductRebuildCommand command,String requestHash,int targetGeneration,int dimensions,String fingerprint,LocalDateTime now){
        jdbc.update("""
                INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,
                    source_generation,target_generation,embedding_dimensions,contract_hash,max_products,max_embedding_calls,created_at,updated_at)
                VALUES (?,?,?,?,UNHEX(REPLACE(?,'-','')),UNHEX(?),?,?,?,UNHEX(?),?,?,?,?)
                """,id,jobNo,namespace,actor,command.requestId().toString(),requestHash,command.expectedActiveGeneration(),targetGeneration,dimensions,fingerprint,command.maxProducts(),command.maxEmbeddingCalls(),now,now);
        return find(id,namespace).orElseThrow();
    }
    @Override public void bind(String namespace,long jobId,int targetGeneration,LocalDateTime now){
        requireOne(jdbc.update("UPDATE ops_product_index_state SET building_job_id=?,last_allocated_generation=?,revision=revision+1,updated_at=? WHERE namespace=? AND building_job_id IS NULL AND last_allocated_generation<?",jobId,targetGeneration,now,namespace,targetGeneration));
    }
    @Override public void audit(long actor,String trace,long jobId,String action,String safeJson){
        String role=jdbc.queryForObject("""
                SELECT r.role_code FROM sys_user_role ur JOIN sys_role r ON r.id=ur.role_id
                  WHERE ur.user_id=? AND r.status='ACTIVE' AND r.role_code IN ('PLATFORM_ADMIN','PRODUCT_OPERATOR')
                  ORDER BY CASE r.role_code WHEN 'PLATFORM_ADMIN' THEN 0 ELSE 1 END LIMIT 1
                """,String.class,actor);
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (?,?,?,?,?,'PRODUCT_INDEX_REBUILD',?,'SUCCESS',CAST(? AS JSON))
                """,IdWorker.getId(),trace,actor,role,action,Long.toString(jobId),safeJson);
    }
    @Override public Optional<ProductRebuildClaim> claim(String namespace,String owner,String token,LocalDateTime now,LocalDateTime until){
        var candidates=jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_state s STRAIGHT_JOIN ops_product_index_rebuild j ON s.building_job_id=j.id AND s.namespace=j.namespace WHERE s.namespace=? AND s.active_generation=j.source_generation AND s.embedding_dimensions=j.embedding_dimensions AND j.status IN ('PENDING','BUILDING') AND (j.lease_owner IS NULL OR j.lease_until IS NULL OR j.lease_until<=?) AND (j.next_attempt_at IS NULL OR j.next_attempt_at<=?) ORDER BY j.id LIMIT 1 FOR UPDATE SKIP LOCKED",this::row,namespace,now,now);
        if(candidates.isEmpty())return Optional.empty();var job=candidates.getFirst();
        if(job.contractFingerprint()==null){terminate(namespace,job.id(),ProductRebuildFailure.CONTRACT_CHANGED,"FAILED",now);return Optional.empty();}
        if(job.leaseOwner()!=null){terminate(namespace,job.id(),ProductRebuildFailure.WORKER_LEASE_EXPIRED,"FAILED",now);return Optional.empty();}
        if(!ProductRebuildAuthorization.mayExecute(this,job,job.requestedBy())){terminate(namespace,job.id(),ProductRebuildFailure.REQUESTOR_PERMISSION_REVOKED,"FAILED",now);return Optional.empty();}
        requireOne(jdbc.update("""
                UPDATE ops_product_index_rebuild SET status='BUILDING',lease_owner=?,lease_token=?,lease_until=?,heartbeat_at=?,
                    started_at=COALESCE(started_at,?),next_attempt_at=NULL,error_code=NULL,updated_at=? WHERE id=?
                """,owner,token,until,now,now,now,job.id()));
        return Optional.of(new ProductRebuildClaim(find(job.id(),namespace).orElseThrow(),owner,token));
    }
    @Override public Optional<ProductRebuildJob> lockOwned(ProductRebuildClaim claim,LocalDateTime now){
        var binding=jdbc.query("SELECT building_job_id,active_generation,embedding_dimensions FROM ops_product_index_state WHERE namespace=? FOR UPDATE",(r,n)->new Binding(r.getObject(1,Long.class),r.getInt(2),r.getInt(3)),claim.job().namespace());
        if(binding.isEmpty() || !java.util.Objects.equals(binding.getFirst().jobId(),claim.job().id()) || binding.getFirst().generation()!=claim.job().sourceGeneration() || binding.getFirst().dimensions()!=claim.job().embeddingDimensions())return Optional.empty();
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.id=? AND j.namespace=? AND j.status='BUILDING' AND j.lease_owner=? AND j.lease_token=? AND j.lease_until>? AND j.source_generation=? AND j.target_generation=? AND j.embedding_dimensions=? AND j.contract_hash=UNHEX(?) FOR UPDATE",this::row,claim.job().id(),claim.job().namespace(),claim.owner(),claim.token(),now,claim.job().sourceGeneration(),claim.job().targetGeneration(),claim.job().embeddingDimensions(),claim.job().contractFingerprint()).stream().findFirst();
    }
    @Override public boolean heartbeat(ProductRebuildClaim claim,LocalDateTime now,LocalDateTime until){
        if(lockOwned(claim,now).isEmpty())return false;
        return jdbc.update("UPDATE ops_product_index_rebuild SET lease_until=?,heartbeat_at=?,updated_at=? WHERE id=?",until,now,now,claim.job().id())==1;
    }
    @Override public void reserveEmbeddingCalls(long jobId,int attempts,LocalDateTime now){
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET embedding_call_count=embedding_call_count+?,updated_at=? WHERE id=? AND status='BUILDING' AND embedding_call_count+?<=max_embedding_calls",attempts,now,jobId,attempts));
    }
    @Override public void checkpoint(long jobId,long productId,long projectedVersion,LocalDateTime now){
        jdbc.update("INSERT INTO ops_product_index_rebuild_item(job_id,product_id,projected_version,updated_at) VALUES (?,?,?,?)",jobId,productId,projectedVersion,now);
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET processed_count=processed_count+1,scan_after_id=?,updated_at=? WHERE id=? AND scan_after_id<? AND processed_count<max_products AND status='BUILDING'",productId,now,jobId,productId));
    }
    @Override public void release(long jobId,boolean ready,LocalDateTime now){
        requireOne(jdbc.update("""
                UPDATE ops_product_index_rebuild j SET status=?,lease_owner=NULL,lease_token=NULL,lease_until=NULL,heartbeat_at=NULL,updated_at=?
                WHERE id=? AND status='BUILDING' AND processed_count=(SELECT COUNT(*) FROM ops_product_index_rebuild_item i WHERE i.job_id=j.id)
                """,ready?"READY":"BUILDING",now,jobId));
    }
    @Override public boolean terminate(String namespace,long jobId,ProductRebuildFailure code,String terminalStatus,LocalDateTime now){
        if(!Set.of("FAILED","CANCELLED").contains(terminalStatus))throw new IllegalArgumentException("Invalid rebuild terminal state.");
        return jdbc.update("""
                UPDATE ops_product_index_state s JOIN ops_product_index_rebuild j ON j.id=s.building_job_id
                SET j.status=?,j.error_code=?,j.finished_at=?,j.updated_at=?,j.lease_owner=NULL,j.lease_token=NULL,
                    j.lease_until=NULL,j.heartbeat_at=NULL,j.next_attempt_at=NULL,
                    s.building_job_id=NULL,s.revision=s.revision+1,s.updated_at=?
                WHERE s.namespace=? AND j.namespace=? AND j.id=? AND j.status IN ('PENDING','BUILDING','READY')
                """,terminalStatus,code.name(),now,now,now,namespace,namespace,jobId)>0;
    }
    @Override public Optional<ProductRebuildJob> lockJob(long id,String namespace){
        return jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_rebuild j WHERE j.id=? AND j.namespace=? FOR UPDATE",this::row,id,namespace).stream().findFirst();
    }
    @Override public Long publisher(long jobId){return jdbc.queryForObject("SELECT published_by FROM ops_product_index_rebuild WHERE id=?",Long.class,jobId);}
    @Override public void beginPublication(long jobId,long actor,LocalDateTime now){
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET status='PUBLISHING',published_by=?,publish_requested_at=?,next_attempt_at=NULL,error_code=NULL,updated_at=? WHERE id=? AND status='READY' AND lease_owner IS NULL",actor,now,now,jobId));
    }
    @Override public void reauthorizePublication(long jobId,long actor,LocalDateTime now){
        // An old in-flight ES call can still complete; keep PUBLISHING and let alias reconciliation finish it.
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET published_by=?,publish_requested_at=?,lease_owner=NULL,lease_token=NULL,lease_until=NULL,heartbeat_at=NULL,next_attempt_at=NULL,error_code=NULL,updated_at=? WHERE id=? AND status='PUBLISHING'",actor,now,now,jobId));
    }
    @Override public Optional<ProductPublicationClaim> claimPublication(String namespace,String owner,String token,LocalDateTime now,LocalDateTime until){
        var rows=jdbc.query("SELECT "+COLUMNS+" FROM ops_product_index_state s STRAIGHT_JOIN ops_product_index_rebuild j ON s.namespace=j.active_namespace AND s.namespace=j.namespace WHERE s.namespace=? AND j.status='PUBLISHING' AND j.published_by IS NOT NULL AND s.embedding_dimensions=j.embedding_dimensions AND ((s.active_generation=j.source_generation AND s.building_job_id=j.id) OR (s.active_generation=j.target_generation AND s.building_job_id IS NULL)) AND (j.lease_owner IS NULL OR j.lease_until IS NULL OR j.lease_until<=?) AND (j.next_attempt_at IS NULL OR j.next_attempt_at<=?) ORDER BY j.id LIMIT 1 FOR UPDATE SKIP LOCKED",this::row,namespace,now,now);
        if(rows.isEmpty())return Optional.empty();var job=rows.getFirst();
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET lease_owner=?,lease_token=?,lease_until=?,heartbeat_at=?,publish_attempts=LEAST(publish_attempts+1,2147483647),updated_at=? WHERE id=?",owner,token,until,now,now,job.id()));
        return Optional.of(new ProductPublicationClaim(find(job.id(),namespace).orElseThrow(),publisher(job.id()),owner,token));
    }
    @Override public Optional<State> lockPublication(ProductPublicationClaim claim,LocalDateTime now){
        var j=claim.job();var rows=jdbc.query("SELECT active_generation,last_allocated_generation,embedding_dimensions,building_job_id FROM ops_product_index_state WHERE namespace=? FOR UPDATE",(r,n)->new State(r.getInt(1),r.getInt(2),r.getInt(3),r.getObject(4,Long.class)),j.namespace());
        if(rows.isEmpty())return Optional.empty();var state=rows.getFirst();
        if(state.dimensions()!=j.embeddingDimensions()||!(state.activeGeneration()==j.sourceGeneration()&&Objects.equals(state.buildingJobId(),j.id())||state.activeGeneration()==j.targetGeneration()&&state.buildingJobId()==null))return Optional.empty();
        var valid=jdbc.query("SELECT id FROM ops_product_index_rebuild WHERE id=? AND namespace=? AND status='PUBLISHING' AND published_by=? AND lease_owner=? AND lease_token=? AND lease_until>? AND source_generation=? AND target_generation=? AND embedding_dimensions=? AND contract_hash=UNHEX(?) FOR UPDATE",(r,n)->r.getLong(1),j.id(),j.namespace(),claim.publishedBy(),claim.owner(),claim.token(),now,j.sourceGeneration(),j.targetGeneration(),j.embeddingDimensions(),j.contractFingerprint());
        return valid.isEmpty()?Optional.empty():Optional.of(state);
    }
    @Override public boolean heartbeatPublication(ProductPublicationClaim claim,LocalDateTime now,LocalDateTime until){
        if(lockPublication(claim,now).isEmpty())return false;
        return jdbc.update("UPDATE ops_product_index_rebuild SET lease_until=?,heartbeat_at=?,updated_at=? WHERE id=?",until,now,now,claim.job().id())==1;
    }
    @Override public List<Item> items(long jobId,long afterId,int limit,boolean unacknowledgedOnly){
        if(afterId<0||limit<1||limit>100)throw new IllegalArgumentException("Invalid rebuild manifest page.");
        return jdbc.query("SELECT product_id,projected_version FROM ops_product_index_rebuild_item WHERE job_id=? AND product_id>?"+(unacknowledgedOnly?" AND acknowledged=0":"")+" ORDER BY product_id LIMIT ?",(r,n)->new Item(r.getLong(1),r.getLong(2)),jobId,afterId,limit);
    }
    @Override public long itemCount(long jobId){return jdbc.queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild_item WHERE job_id=?",Long.class,jobId);}
    @Override public void activatePublication(ProductPublicationClaim claim,LocalDateTime now){
        var j=claim.job();requireOne(jdbc.update("UPDATE ops_product_index_state SET active_generation=?,building_job_id=NULL,revision=revision+1,updated_at=? WHERE namespace=? AND active_generation=? AND building_job_id=? AND embedding_dimensions=?",j.targetGeneration(),now,j.namespace(),j.sourceGeneration(),j.id(),j.embeddingDimensions()));
    }
    @Override public void acknowledgeItem(long jobId,long productId,LocalDateTime now){
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild_item SET acknowledged=1,updated_at=? WHERE job_id=? AND product_id=? AND acknowledged=0",now,jobId,productId));
    }
    @Override public void finishPublication(ProductPublicationClaim claim,LocalDateTime now){
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild j SET status='PUBLISHED',finished_at=?,updated_at=?,error_code=NULL,next_attempt_at=NULL,lease_owner=NULL,lease_token=NULL,lease_until=NULL,heartbeat_at=NULL WHERE j.id=? AND j.status='PUBLISHING' AND j.processed_count=(SELECT COUNT(*) FROM ops_product_index_rebuild_item i WHERE i.job_id=j.id) AND NOT EXISTS(SELECT 1 FROM ops_product_index_rebuild_item i WHERE i.job_id=j.id AND i.acknowledged=0)",now,now,claim.job().id()));
    }
    @Override public void deferPublication(ProductPublicationClaim claim,ProductPublicationFailure code,LocalDateTime next,LocalDateTime now){
        requireOne(jdbc.update("UPDATE ops_product_index_rebuild SET error_code=?,next_attempt_at=?,updated_at=?,lease_owner=NULL,lease_token=NULL,lease_until=NULL,heartbeat_at=NULL WHERE id=? AND status='PUBLISHING' AND lease_owner=? AND lease_token=?",code.name(),next,now,claim.job().id(),claim.owner(),claim.token()));
    }

    private record Binding(Long jobId,int generation,int dimensions) { }
    private ProductRebuildJob row(ResultSet r,int ignored)throws SQLException{
        return new ProductRebuildJob(r.getLong("id"),r.getString("job_no"),r.getString("namespace"),r.getLong("requested_by"),r.getString("request_hash_hex"),r.getInt("source_generation"),r.getInt("target_generation"),r.getInt("embedding_dimensions"),r.getString("contract_hash_hex"),r.getInt("max_products"),r.getInt("max_embedding_calls"),r.getInt("processed_count"),r.getInt("embedding_call_count"),r.getLong("scan_after_id"),r.getString("status"),r.getString("error_code"),r.getString("lease_owner"),r.getString("lease_token"),r.getObject("lease_until",LocalDateTime.class),r.getObject("created_at",LocalDateTime.class),r.getObject("started_at",LocalDateTime.class),r.getObject("finished_at",LocalDateTime.class),r.getObject("repair_product_id",Long.class),r.getObject("repair_source_job_id",Long.class));
    }
    private void requireOne(int count){if(count!=1)throw new IllegalStateException("Rebuild state changed while applying its fenced transaction.");}
}
