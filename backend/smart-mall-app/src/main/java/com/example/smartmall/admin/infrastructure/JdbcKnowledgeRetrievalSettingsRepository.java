package com.example.smartmall.admin.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.admin.domain.KnowledgeRetrievalSettingsRepository;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeRetrievalSettingsRepository implements KnowledgeRetrievalSettingsRepository {
    // One public policy document and three exact legacy reference keys; never read arbitrary keys/value_cipher.
    private static final String KEY="rag.knowledge-retrieval-policy";
    private static final String COLUMNS="id,version_no,value_json,is_sensitive,status,effective_at";
    private final JdbcTemplate jdbc;
    public JdbcKnowledgeRetrievalSettingsRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Override public boolean mayManage(long actor) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='PLATFORM_ADMIN'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='config:manage'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """,Boolean.class,actor));
    }
    @Override public Optional<Version> active() {
        return jdbc.query("SELECT "+COLUMNS+" FROM sys_config WHERE config_key=? AND status='ACTIVE'",this::row,KEY).stream().findFirst();
    }
    @Override public List<LegacyValue> legacy() {
        return jdbc.query("SELECT config_key,version_no,value_json,is_sensitive,status,effective_at FROM sys_config WHERE config_key IN ('rag.similarity_threshold','rag.bm25_top_k','rag.knn_top_k') AND status='ACTIVE' ORDER BY config_key",
                (r,i)->{var at=r.getObject("effective_at",LocalDateTime.class);return new LegacyValue(r.getString("config_key"),r.getInt("version_no"),r.getString("value_json"),r.getBoolean("is_sensitive"),r.getString("status"),at==null?null:at.toInstant(ZoneOffset.UTC));});
    }
    @Override public List<Version> history() {
        return jdbc.query("SELECT "+COLUMNS+" FROM sys_config WHERE config_key=? AND status IN ('ACTIVE','RETIRED') ORDER BY version_no DESC LIMIT 20",this::row,KEY);
    }
    @Override public boolean retire(int expected) {
        return jdbc.update("UPDATE sys_config SET status='RETIRED' WHERE config_key=? AND version_no=? AND status='ACTIVE'",KEY,expected)==1;
    }
    @Override public int nextVersion() {
        Long max=jdbc.queryForObject("SELECT COALESCE(MAX(version_no),0) FROM sys_config WHERE config_key=?",Long.class,KEY);
        return max==null || max>=Integer.MAX_VALUE ? -1 : max.intValue()+1;
    }
    @Override public Version insert(int version,String json,long actor) {
        long id=IdWorker.getId();
        jdbc.update("INSERT INTO sys_config(id,config_key,version_no,value_json,is_sensitive,status,effective_at,created_by) VALUES (?,?,?,CAST(? AS JSON),0,'ACTIVE',UTC_TIMESTAMP(3),?)",id,KEY,version,json,actor);
        return jdbc.query("SELECT "+COLUMNS+" FROM sys_config WHERE id=? AND config_key=?",this::row,id,KEY).getFirst();
    }
    @Override public void audit(long actor,String trace,long id,String before,String after) {
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json)
                VALUES (?,? ,?,'PLATFORM_ADMIN','SYS_CONFIG_UPDATE','KNOWLEDGE_RETRIEVAL_SETTINGS',?,'SUCCESS',CAST(? AS JSON),CAST(? AS JSON))
                """,IdWorker.getId(),trace,actor,Long.toString(id),before,after);
    }
    private Version row(java.sql.ResultSet r,int index)throws java.sql.SQLException {
        LocalDateTime at=r.getObject("effective_at",LocalDateTime.class);
        return new Version(r.getLong("id"),r.getInt("version_no"),r.getString("value_json"),r.getBoolean("is_sensitive"),r.getString("status"),at==null?null:at.toInstant(ZoneOffset.UTC));
    }
}
