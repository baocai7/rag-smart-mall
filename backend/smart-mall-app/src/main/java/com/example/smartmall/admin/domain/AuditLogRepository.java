package com.example.smartmall.admin.domain;

import java.util.List;
import java.time.LocalDateTime;

public interface AuditLogRepository {
    boolean mayRead(long actor);
    boolean mayExport(long actor);
    List<AuditLogEntry> find(AuditLogQuery query);

    void appendExportRequest(long jobId, long actorUserId, String actorRoleCode, String traceId,
            String scopeJson, String confirmationHash);

    AuditExportRequest findExportRequest(long jobId);
    boolean decideExport(long jobId, long requesterId, long reviewerId, boolean approve,
            String reason, String traceId);

    AuditExportJob claimApprovedExport(String workerId);
    List<AuditLogEntry> findForExport(AuditLogQuery query);
    boolean completeExport(long jobId, long fileId, LocalDateTime expiresAt);
    boolean failExport(long jobId, String errorCode);
    List<ExpiredAuditExport> findExpiredExports(int limit);
    boolean markExpired(long jobId);
    AuditExportDownload findExportDownload(long jobId);
    boolean markDownloaded(long jobId, long actorId, String traceId);
    int failStaleExports(int maxRunningAgeSeconds, int limit);
    List<FailedExportArtifact> findFailedExportArtifacts(String bucket, int limit);
    boolean markFailedExportArtifactDeleted(long jobId, long fileId, String bucket);

    record AuditExportJob(long id, String scopeJson, long requestedBy) {}
    record FailedExportArtifact(long jobId, long fileId, String objectKey) {}
    record ExpiredAuditExport(long id, Long fileId, String bucket, String objectKey) {}
    record AuditExportDownload(long id, String objectKey, String contentType,
            String originalName, long sizeBytes) {}
}
