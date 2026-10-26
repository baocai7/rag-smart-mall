package com.example.smartmall.file.infrastructure;

import com.example.smartmall.file.domain.FailedProductMediaRepository;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcFailedProductMediaRepository implements FailedProductMediaRepository {
    private final JdbcTemplate jdbc;
    public JdbcFailedProductMediaRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}

    private static final String OWNED_FAILED="created_by=? AND bucket=? AND biz_type='PRODUCT_MEDIA' AND status='FAILED' AND deleted_at IS NULL";
    @Override public long countOwnedFailed(long creator,String bucket){
        return jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE "+OWNED_FAILED,Long.class,creator,bucket);
    }
    @Override public java.util.List<FailedSummary> findOwnedFailed(long creator,String bucket,int page,int size){
        return jdbc.query("SELECT id,created_at,size_bytes,content_type FROM sys_file_object WHERE "+OWNED_FAILED+
                " ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",(r,n)->new FailedSummary(r.getLong("id"),
                r.getObject("created_at",java.time.LocalDateTime.class).toInstant(ZoneOffset.UTC),r.getLong("size_bytes"),r.getString("content_type")),creator,bucket,size,(page-1)*size);
    }
    @Override public boolean canManageCatalog(long actorId){
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='catalog:manage'
                    WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """,Boolean.class,actorId));
    }
    @Override public Optional<String> findOwnedKey(long id,long creator,String bucket){
        return jdbc.query("""
                SELECT object_key FROM sys_file_object
                 WHERE id=? AND created_by=? AND bucket=? AND biz_type='PRODUCT_MEDIA'
                """,(r,n)->r.getString("object_key"),id,creator,bucket).stream().findFirst();
    }
    @Override public Optional<Candidate> lock(long id,long creator,String bucket){
        return jdbc.query("""
                SELECT id,created_by,bucket,object_key,status,created_at,deleted_at FROM sys_file_object
                WHERE id=? AND created_by=? AND bucket=? AND biz_type='PRODUCT_MEDIA' FOR UPDATE
                """,(r,n)->new Candidate(r.getLong("id"),r.getLong("created_by"),r.getString("bucket"),
                r.getString("object_key"),r.getString("status"),r.getObject("created_at",java.time.LocalDateTime.class).toInstant(ZoneOffset.UTC),r.getTimestamp("deleted_at")!=null),id,creator,bucket).stream().findFirst();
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
    @Override public boolean markDeleted(Candidate file){
        return jdbc.update("""
                UPDATE sys_file_object SET status='DELETED',deleted_at=UTC_TIMESTAMP(3)
                 WHERE id=? AND created_by=? AND bucket=? AND object_key=? AND biz_type='PRODUCT_MEDIA'
                   AND status='FAILED' AND deleted_at IS NULL
                """,file.id(),file.creatorId(),file.bucket(),file.objectKey())==1;
    }
}
