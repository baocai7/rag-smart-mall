package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeVersionWriteRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.shared.error.*;
import java.util.HexFormat;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcKnowledgeVersionWriteRepository implements KnowledgeVersionWriteRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcKnowledgeVersionWriteRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override public SourceState findSource(long sourceId,boolean lock){
        return jdbcTemplate.query("SELECT id,status,version FROM ai_knowledge_source WHERE id=? AND deleted_at IS NULL"+(lock ? " FOR UPDATE" : ""),
                rs -> rs.next() ? new SourceState(rs.getLong(1),rs.getString(2),rs.getInt(3)) : null,sourceId);
    }
    @Override public boolean registered(long versionId,long sourceId,long fileId,long jobId,long actorId,byte[] hash,String trace){
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM ai_knowledge_version v
                  JOIN ops_index_job j ON j.knowledge_version_id=v.id AND j.id=? AND j.job_type='KNOWLEDGE_INDEX' AND j.requested_by=?
                  JOIN sys_audit_log a ON a.target_type='AI_KNOWLEDGE_VERSION' AND a.target_id=CAST(v.id AS CHAR)
                    AND a.action_code='KNOWLEDGE_VERSION_RECEIVED' AND a.result_code='SUCCESS' AND a.actor_user_id=? AND a.trace_id=?
                 WHERE v.id=? AND v.source_id=? AND v.file_id=? AND v.content_hash=?
                   AND JSON_UNQUOTE(JSON_EXTRACT(a.after_json,'$.fileId'))=CAST(v.file_id AS CHAR)
                   AND JSON_UNQUOTE(JSON_EXTRACT(a.after_json,'$.jobId'))=CAST(j.id AS CHAR))
                """,Boolean.class,jobId,actorId,actorId,trace,versionId,sourceId,fileId,hash));
    }
    @Override public void auditReceived(long actorId,String role,String trace,long sourceId,long versionId,int versionNo,long fileId,long jobId,byte[] hash,long sizeBytes){
        jdbcTemplate.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (?,?,?,?,'KNOWLEDGE_VERSION_RECEIVED','AI_KNOWLEDGE_VERSION',?,'SUCCESS',
                  JSON_OBJECT('sourceId',?,'versionId',?,'versionNo',?,'fileId',?,'jobId',?,'status','PENDING','contentSha256',?,'sizeBytes',?))
                """,IdWorker.getId(),trace,actorId,role,Long.toString(versionId),Long.toString(sourceId),Long.toString(versionId),versionNo,
                Long.toString(fileId),Long.toString(jobId),HexFormat.of().formatHex(hash),sizeBytes);
    }

    @Override
    public boolean sourceAvailable(long sourceId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_source WHERE id = ? AND deleted_at IS NULL",
                Integer.class,
                sourceId);
        return count != null && count == 1;
    }

    @Override
    public boolean contentHashExists(long sourceId, byte[] contentHash) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id = ? AND content_hash = ?",
                Integer.class,
                sourceId,
                contentHash);
        return count != null && count > 0;
    }

    @Override public int receivedVersionNo(long versionId){return jdbcTemplate.queryForObject("SELECT version_no FROM ai_knowledge_version WHERE id=?",Integer.class,versionId);}

    @Override
    public int nextVersionNo(long sourceId) {
        Long maximum = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) FROM ai_knowledge_version WHERE source_id = ?",
                Long.class,
                sourceId);
        if(maximum!=null && maximum>=Integer.MAX_VALUE)throw new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge source version limit is reached.");
        return (maximum == null ? 0 : maximum.intValue()) + 1;
    }

    @Override
    public void insert(long id, long sourceId, int versionNo, long fileId, byte[] contentHash) {
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_version
                    (id, source_id, version_no, file_id, content_hash, status)
                VALUES (?, ?, ?, ?, ?, 'UPLOADED')
                """, id, sourceId, versionNo, fileId, contentHash);
    }
}
