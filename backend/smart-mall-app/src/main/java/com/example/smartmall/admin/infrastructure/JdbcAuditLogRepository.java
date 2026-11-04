package com.example.smartmall.admin.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.admin.domain.AuditLogEntry;
import com.example.smartmall.admin.domain.AuditLogQuery;
import com.example.smartmall.admin.domain.AuditLogRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcAuditLogRepository implements AuditLogRepository {
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final AuditLogRedactor redactor;

    public JdbcAuditLogRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.redactor = new AuditLogRedactor(mapper);
    }

    @Override
    public boolean mayRead(long actor) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='audit:read'
                    WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, new MapSqlParameterSource("actor", actor), Boolean.class));
    }

    @Override
    public boolean mayExport(long actor) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='audit:export'
                    WHERE u.id=:actor AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, new MapSqlParameterSource("actor", actor), Boolean.class));
    }

    @Override
    public List<AuditLogEntry> find(AuditLogQuery q) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        MapSqlParameterSource p = new MapSqlParameterSource();
        equal(where,p,"actor_user_id",q.actorUserId(),"actor");
        equal(where,p,"action_code",q.actionCode(),"action");
        equal(where,p,"target_type",q.targetType(),"targetType");
        equal(where,p,"target_id",q.targetId(),"targetId");
        equal(where,p,"result_code",q.resultCode(),"result");
        equal(where,p,"trace_id",q.traceId(),"trace");
        if(q.from()!=null){where.append(" AND created_at >= :from");p.addValue("from",q.from());}
        if(q.to()!=null){where.append(" AND created_at <= :to");p.addValue("to",q.to());}
        if(q.cursorCreatedAt()!=null){where.append(" AND (created_at < :cursorAt OR (created_at = :cursorAt AND id < :cursorId))");p.addValue("cursorAt",q.cursorCreatedAt()).addValue("cursorId",q.cursorId());}
        p.addValue("limit",q.limit());
        return jdbc.query("SELECT id, trace_id, actor_user_id, actor_role_code, action_code, target_type, target_id, result_code, before_json, after_json, created_at FROM sys_audit_log"+where+" ORDER BY created_at DESC, id DESC LIMIT :limit",p,(rs,n)->new AuditLogEntry(
                rs.getLong("id"),rs.getString("trace_id"),rs.getObject("actor_user_id",Long.class),
                rs.getString("actor_role_code"),rs.getString("action_code"),rs.getString("target_type"),
                rs.getString("target_id"),rs.getString("result_code"),redactor.redact(rs.getString("before_json")),
                redactor.redact(rs.getString("after_json")),rs.getTimestamp("created_at").toLocalDateTime()));
    }

    @Override
    public void appendExportRequest(long jobId,long actorUserId,String actorRoleCode,String traceId,
            String scopeJson,String confirmationHash) {
        jdbc.update("INSERT INTO ops_maintenance_job (id,job_no,job_type,scope_json,status,progress_percent,requested_by,confirmation_hash) VALUES (:id,:jobNo,'AUDIT_EXPORT',:scope,'PENDING',0,:actor,UNHEX(:confirmationHash))",
                    new MapSqlParameterSource().addValue("id",jobId)
                            .addValue("jobNo","AUD-EXP-"+Long.toUnsignedString(jobId))
                            .addValue("scope",scopeJson).addValue("actor",actorUserId)
                            .addValue("confirmationHash",confirmationHash));
        jdbc.update("INSERT INTO sys_audit_log (id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json) VALUES (:auditId,:trace,:actor,:role,'AUDIT_EXPORT_REQUESTED','AUDIT_EXPORT',:target,'SUCCESS',NULL,:scope)",
                    new MapSqlParameterSource().addValue("auditId",IdWorker.getId()).addValue("trace",traceId)
                            .addValue("actor",actorUserId).addValue("role",actorRoleCode)
                            .addValue("target",Long.toUnsignedString(jobId)).addValue("scope",scopeJson));
    }

    @Override
    public com.example.smartmall.admin.domain.AuditExportRequest findExportRequest(long jobId) {
        return jdbc.query("SELECT id,job_no,status,progress_percent,requested_by,result_file_id,created_at,finished_at FROM ops_maintenance_job WHERE id=:id AND job_type='AUDIT_EXPORT'",
                new MapSqlParameterSource("id",jobId),rs->rs.next()?new com.example.smartmall.admin.domain.AuditExportRequest(
                        rs.getLong("id"),rs.getString("job_no"),rs.getString("status"),rs.getInt("progress_percent"),
                        rs.getObject("requested_by",Long.class),rs.getObject("result_file_id",Long.class),
                        rs.getTimestamp("created_at").toLocalDateTime(),
                        rs.getTimestamp("finished_at")==null?null:rs.getTimestamp("finished_at").toLocalDateTime()):null);
    }

    @Override
    public boolean decideExport(long jobId, long requesterId, long reviewerId, boolean approve,
            String reason, String traceId) {
        String nextStatus = approve ? "APPROVED" : "REJECTED";
        int changed = jdbc.update("""
                UPDATE ops_maintenance_job
                SET status=:status, approved_by=:reviewer, approved_at=CURRENT_TIMESTAMP(3),
                    rejection_reason=:reason, updated_at=CURRENT_TIMESTAMP(3)
                WHERE id=:id AND job_type='AUDIT_EXPORT' AND status='PENDING' AND requested_by<>:reviewer
                """, new MapSqlParameterSource().addValue("status", nextStatus)
                .addValue("reviewer", reviewerId).addValue("reason", approve ? null : reason)
                .addValue("id", jobId));
        if (changed != 1) return false;
        jdbc.update("""
                INSERT INTO sys_audit_log
                  (id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,
                   result_code,before_json,after_json)
                VALUES (:auditId,:trace,:reviewer,:role,:action,'AUDIT_EXPORT',
                        :target,'SUCCESS',:beforeJson,:afterJson)
                """, new MapSqlParameterSource().addValue("auditId", IdWorker.getId())
                .addValue("trace", traceId).addValue("reviewer", reviewerId)
                .addValue("role", "PLATFORM_ADMIN")
                .addValue("action", approve ? "AUDIT_EXPORT_APPROVED" : "AUDIT_EXPORT_REJECTED")
                .addValue("target", Long.toUnsignedString(jobId))
                .addValue("beforeJson", "{\"status\":\"PENDING\",\"requestedBy\":\""
                        + Long.toUnsignedString(requesterId) + "\"}")
                .addValue("afterJson", "{\"status\":\"" + nextStatus + "\",\"reason\":\""
                        + jsonString(reason) + "\"}"));
        return true;
    }

    @Override
    public AuditExportJob claimApprovedExport(String workerId) {
        int changed = jdbc.update("""
                UPDATE ops_maintenance_job
                   SET status='RUNNING', worker_token=:worker, started_at=CURRENT_TIMESTAMP(3),
                       updated_at=CURRENT_TIMESTAMP(3)
                 WHERE job_type='AUDIT_EXPORT' AND status='APPROVED'
                 ORDER BY created_at, id LIMIT 1
                """, new MapSqlParameterSource().addValue("worker", workerId));
        if (changed != 1) return null;
        return jdbc.query("""
                SELECT id, scope_json, requested_by FROM ops_maintenance_job
                 WHERE job_type='AUDIT_EXPORT' AND status='RUNNING' AND worker_token=:worker
                """, new MapSqlParameterSource("worker", workerId), rs -> rs.next()
                ? new AuditExportJob(rs.getLong("id"), rs.getString("scope_json"), rs.getLong("requested_by"))
                : null);
    }

    @Override
    public List<AuditLogEntry> findForExport(AuditLogQuery q) {
        return find(q);
    }

    @Override
    public boolean completeExport(long jobId, long fileId, LocalDateTime expiresAt) {
        return jdbc.update("""
                UPDATE ops_maintenance_job
                   SET status='SUCCEEDED', progress_percent=100, result_file_id=:fileId,
                       result_expires_at=:expiresAt, finished_at=CURRENT_TIMESTAMP(3),
                       error_message=NULL, updated_at=CURRENT_TIMESTAMP(3)
                 WHERE id=:id AND job_type='AUDIT_EXPORT' AND status='RUNNING'
                """, new MapSqlParameterSource().addValue("id", jobId)
                .addValue("fileId", fileId).addValue("expiresAt", expiresAt)) == 1;
    }

    @Override
    public boolean failExport(long jobId, String errorCode) {
        return jdbc.update("""
                UPDATE ops_maintenance_job
                   SET status='FAILED', error_message=:error, finished_at=CURRENT_TIMESTAMP(3),
                       updated_at=CURRENT_TIMESTAMP(3)
                 WHERE id=:id AND job_type='AUDIT_EXPORT' AND status='RUNNING'
                """, new MapSqlParameterSource().addValue("id", jobId)
                .addValue("error", errorCode)) == 1;
    }

    @Override
    public List<ExpiredAuditExport> findExpiredExports(int limit) {
        return jdbc.query("""
                SELECT j.id, j.result_file_id, f.bucket, f.object_key
                  FROM ops_maintenance_job j LEFT JOIN sys_file_object f ON f.id=j.result_file_id
                 WHERE j.job_type='AUDIT_EXPORT' AND j.status='SUCCEEDED'
                   AND j.result_expires_at IS NOT NULL AND j.result_expires_at <= CURRENT_TIMESTAMP(3)
                 ORDER BY j.result_expires_at, j.id LIMIT :limit
                """, new MapSqlParameterSource("limit", limit), (rs, n) ->
                new ExpiredAuditExport(rs.getLong("id"), rs.getObject("result_file_id", Long.class),
                        rs.getString("bucket"), rs.getString("object_key")));
    }

    @Override
    public boolean markExpired(long jobId) {
        return jdbc.update("""
                UPDATE ops_maintenance_job SET status='EXPIRED', updated_at=CURRENT_TIMESTAMP(3)
                 WHERE id=:id AND job_type='AUDIT_EXPORT' AND status='SUCCEEDED'
                   AND result_expires_at <= CURRENT_TIMESTAMP(3)
                """, new MapSqlParameterSource("id", jobId)) == 1;
    }

    @Override
    public AuditExportDownload findExportDownload(long jobId) {
        return jdbc.query("""
                SELECT j.id, f.object_key, f.content_type, f.original_name, f.size_bytes
                  FROM ops_maintenance_job j JOIN sys_file_object f ON f.id=j.result_file_id
                 WHERE j.id=:id AND j.job_type='AUDIT_EXPORT' AND j.status='SUCCEEDED'
                   AND j.downloaded_at IS NULL AND j.result_expires_at > CURRENT_TIMESTAMP(3)
                   AND f.status='ACTIVE' AND f.deleted_at IS NULL
                """, new MapSqlParameterSource("id", jobId), rs -> rs.next()
                ? new AuditExportDownload(rs.getLong("id"), rs.getString("object_key"),
                        rs.getString("content_type"), rs.getString("original_name"), rs.getLong("size_bytes"))
                : null);
    }

    @Override
    @Transactional
    public boolean markDownloaded(long jobId, long actorId, String traceId) {
        int changed = jdbc.update("""
                UPDATE ops_maintenance_job SET downloaded_at=CURRENT_TIMESTAMP(3), updated_at=CURRENT_TIMESTAMP(3)
                 WHERE id=:id AND job_type='AUDIT_EXPORT' AND status='SUCCEEDED'
                   AND downloaded_at IS NULL AND result_expires_at > CURRENT_TIMESTAMP(3)
                """, new MapSqlParameterSource("id", jobId));
        if (changed != 1) return false;
        jdbc.update("""
                INSERT INTO sys_audit_log
                  (id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (:id,:trace,:actor,'PLATFORM_ADMIN','AUDIT_EXPORT_DOWNLOADED','AUDIT_EXPORT',:target,'SUCCESS',
                        '{\"status\":\"DOWNLOADED\"}')
                """, new MapSqlParameterSource().addValue("id", IdWorker.getId())
                .addValue("trace", traceId).addValue("actor", actorId)
                .addValue("target", Long.toUnsignedString(jobId)));
        return true;
    }

    private String jsonString(String value) {
        try {
            String encoded = mapper.writeValueAsString(value);
            return encoded.substring(1, encoded.length() - 1);
        }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Could not encode audit reason.", ex); }
    }

    @Override
    public int failStaleExports(int maxRunningAgeSeconds, int limit) {
        return jdbc.update("""
                UPDATE ops_maintenance_job
                   SET status='FAILED', error_message='EXPORT_WORKER_TIMEOUT',
                       finished_at=CURRENT_TIMESTAMP(3), updated_at=CURRENT_TIMESTAMP(3)
                 WHERE job_type='AUDIT_EXPORT' AND status='RUNNING'
                   AND COALESCE(started_at, created_at) < TIMESTAMPADD(SECOND, -:age, CURRENT_TIMESTAMP(3))
                 ORDER BY created_at, id LIMIT :limit
                """, new MapSqlParameterSource().addValue("age", maxRunningAgeSeconds).addValue("limit", limit));
    }

    @Override
    public List<FailedExportArtifact> findFailedExportArtifacts(String bucket, int limit) {
        return jdbc.query("""
                SELECT j.id AS job_id, f.id AS file_id, f.object_key
                  FROM ops_maintenance_job j JOIN sys_file_object f
                    ON f.object_key=CONCAT('audit-export/',j.id,'.csv')
                   AND f.created_by=j.requested_by
                 WHERE j.job_type='AUDIT_EXPORT' AND j.status='FAILED'
                   AND f.bucket=:bucket AND f.biz_type='EXPORT' AND f.deleted_at IS NULL
                   AND f.status IN ('UPLOADING','FAILED','ACTIVE')
                 ORDER BY f.created_at, f.id LIMIT :limit
                """, new MapSqlParameterSource().addValue("bucket", bucket).addValue("limit", limit),
                (rs, n) -> new FailedExportArtifact(rs.getLong("job_id"), rs.getLong("file_id"), rs.getString("object_key")));
    }

    @Override
    public boolean markFailedExportArtifactDeleted(long jobId, long fileId, String bucket) {
        return jdbc.update("""
                UPDATE sys_file_object f JOIN ops_maintenance_job j
                    ON f.object_key=CONCAT('audit-export/',j.id,'.csv') AND f.created_by=j.requested_by
                   SET f.status='DELETED', f.deleted_at=CURRENT_TIMESTAMP(3)
                 WHERE j.id=:job AND j.job_type='AUDIT_EXPORT' AND j.status='FAILED'
                   AND f.id=:file AND f.bucket=:bucket AND f.biz_type='EXPORT'
                   AND f.deleted_at IS NULL AND f.status IN ('UPLOADING','FAILED','ACTIVE')
                """, new MapSqlParameterSource().addValue("job", jobId).addValue("file", fileId).addValue("bucket", bucket)) == 1;
    }

    private void equal(StringBuilder where,MapSqlParameterSource p,String column,Object value,String parameter){
        if(value!=null){where.append(" AND ").append(column).append(" = :").append(parameter);p.addValue(parameter,value);}
    }
}
