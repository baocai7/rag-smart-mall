package com.example.smartmall.file.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeUploadCleanupRepository implements KnowledgeUploadCleanupRepository {
    private final JdbcTemplate jdbc;
    public JdbcKnowledgeUploadCleanupRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    private static final String FILE="SELECT id,created_by,bucket,object_key,original_name,content_type,size_bytes,sha256,status,created_at,deleted_at FROM sys_file_object WHERE created_by=? AND bucket=? AND biz_type='KNOWLEDGE' ";
    @Override public FileRow findOwned(long id,long owner,String bucket,boolean lock){
        return jdbc.query(FILE+"AND id=?"+(lock?" FOR UPDATE":""),rs -> rs.next()?file(rs):null,owner,bucket,id);
    }
    @Override public List<FileRow> listOwned(long owner,String bucket,Long cursor,int limit){
        return jdbc.query(FILE+"AND status IN ('FAILED','UPLOADING') AND deleted_at IS NULL "+(cursor==null?"":"AND id<? ")+"ORDER BY id DESC LIMIT ?",
                (rs,n)->file(rs),cursor==null?new Object[]{owner,bucket,limit}:new Object[]{owner,bucket,cursor,limit});
    }
    @Override public Task findTask(long fileId,boolean lock){
        return jdbc.query("SELECT * FROM ops_knowledge_upload_cleanup WHERE file_id=?"+(lock?" FOR UPDATE":""),rs -> rs.next()?new Task(rs.getLong("id"),rs.getLong("file_id"),rs.getLong("owner_user_id"),rs.getString("file_fingerprint"),rs.getString("status"),rs.getInt("delete_attempt_count"),rs.getString("lease_token"),rs.getObject("lease_until",LocalDateTime.class),rs.getString("outcome"),rs.getString("error_code"),rs.getObject("created_at",LocalDateTime.class),rs.getObject("updated_at",LocalDateTime.class),rs.getObject("finished_at",LocalDateTime.class)):null,fileId);
    }
    @Override public void insert(long id,long fileId,long owner,String fingerprint,LocalDateTime now){jdbc.update("INSERT INTO ops_knowledge_upload_cleanup(id,file_id,owner_user_id,file_fingerprint,status,created_at,updated_at) VALUES (?,?,?,?,'PENDING',?,?)",id,fileId,owner,fingerprint,now,now);}
    @Override public void save(long id,String status,int attempts,String token,LocalDateTime leaseUntil,String outcome,String error,LocalDateTime finished,LocalDateTime now){
        if(jdbc.update("UPDATE ops_knowledge_upload_cleanup SET status=?,delete_attempt_count=?,lease_token=?,lease_until=?,outcome=?,error_code=?,finished_at=?,updated_at=? WHERE id=?",status,attempts,token,leaseUntil,outcome,error,finished,now,id)!=1)throw new IllegalStateException("Cleanup intent update did not match.");
    }
    @Override public boolean failUploading(long fileId){return jdbc.update("UPDATE sys_file_object SET status='FAILED' WHERE id=? AND biz_type='KNOWLEDGE' AND status='UPLOADING' AND deleted_at IS NULL",fileId)==1;}
    @Override public boolean markDeleted(long fileId,LocalDateTime now){return jdbc.update("UPDATE sys_file_object SET status='DELETED',deleted_at=? WHERE id=? AND biz_type='KNOWLEDGE' AND status='FAILED' AND deleted_at IS NULL",now,fileId)==1;}
    @Override public void audit(String action,long taskId,long fileId,long actor,String role,String trace,String status,int attempts,String outcome,String error){
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (?,?,?,?,?,'KNOWLEDGE_UPLOAD_CLEANUP',?,'SUCCESS',JSON_OBJECT('fileId',?,'status',?,'deleteAttemptCount',?,'outcome',?,'errorCode',?))
                """,IdWorker.getId(),trace,actor,role,action,Long.toString(taskId),Long.toString(fileId),status,attempts,outcome,error);
    }
    @Override public boolean hasCompletionReceipt(long taskId,long fileId){
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM sys_audit_log WHERE target_type='KNOWLEDGE_UPLOAD_CLEANUP' AND target_id=? AND action_code='KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED' AND result_code='SUCCESS' AND JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.fileId'))=? AND JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.status'))='COMPLETED')",Boolean.class,Long.toString(taskId),Long.toString(fileId)));
    }
    private static FileRow file(java.sql.ResultSet rs)throws java.sql.SQLException{return new FileRow(rs.getLong("id"),rs.getLong("created_by"),rs.getString("bucket"),rs.getString("object_key"),rs.getString("original_name"),rs.getString("content_type"),rs.getLong("size_bytes"),rs.getBytes("sha256"),rs.getString("status"),rs.getObject("created_at",LocalDateTime.class),rs.getObject("deleted_at",LocalDateTime.class));}
}
