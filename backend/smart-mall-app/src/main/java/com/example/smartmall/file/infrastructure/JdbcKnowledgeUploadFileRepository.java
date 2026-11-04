package com.example.smartmall.file.infrastructure;

import com.example.smartmall.file.domain.KnowledgeUploadFileRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeUploadFileRepository implements KnowledgeUploadFileRepository {
    private final JdbcTemplate jdbc;
    public JdbcKnowledgeUploadFileRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Override public State find(long fileId,boolean lock){
        return jdbc.query("""
                SELECT id,created_by,bucket,object_key,original_name,content_type,size_bytes,sha256,status,biz_type,deleted_at
                  FROM sys_file_object WHERE id=?
                """+(lock ? " FOR UPDATE" : ""),rs -> rs.next() ? new State(rs.getLong("id"),rs.getLong("created_by"),
                rs.getString("bucket"),rs.getString("object_key"),rs.getString("original_name"),rs.getString("content_type"),
                rs.getLong("size_bytes"),rs.getBytes("sha256"),rs.getString("status"),rs.getString("biz_type"),rs.getTimestamp("deleted_at")!=null) : null,fileId);
    }
    @Override public boolean hasReferences(long id,String key){
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user WHERE avatar_file_id=?)
                    OR EXISTS(SELECT 1 FROM mall_brand WHERE logo_file_id=?)
                    OR EXISTS(SELECT 1 FROM mall_product_media WHERE file_id=?)
                    OR EXISTS(SELECT 1 FROM mall_after_sale_attachment WHERE file_id=?)
                    OR EXISTS(SELECT 1 FROM mall_review_media WHERE file_id=?)
                    OR EXISTS(SELECT 1 FROM ai_knowledge_version WHERE file_id=?)
                    OR EXISTS(SELECT 1 FROM ops_maintenance_job WHERE result_file_id=?)
                    OR EXISTS(SELECT 1 FROM mall_order_item WHERE image_object_key_snapshot=?)
                """,Boolean.class,id,id,id,id,id,id,id,key));
    }
    @Override public boolean markActive(long id){return jdbc.update("UPDATE sys_file_object SET status='ACTIVE' WHERE id=? AND biz_type='KNOWLEDGE' AND status='UPLOADING' AND deleted_at IS NULL",id)==1;}
    @Override public boolean markFailed(long id){return jdbc.update("UPDATE sys_file_object SET status='FAILED' WHERE id=? AND biz_type='KNOWLEDGE' AND status='UPLOADING' AND deleted_at IS NULL",id)==1;}
}
