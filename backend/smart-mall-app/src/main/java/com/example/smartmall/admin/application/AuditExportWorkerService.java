package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.AuditLogEntry;
import com.example.smartmall.admin.domain.AuditLogQuery;
import com.example.smartmall.admin.domain.AuditLogRepository;
import com.example.smartmall.file.application.FileObjectStorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "smart-mall.admin.audit-export", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class AuditExportWorkerService {
    private static final int MAX_EXPORT_ROWS = 100_000;
    private static final Logger log = LoggerFactory.getLogger(AuditExportWorkerService.class);
    private final AuditLogRepository repository;
    private final FileObjectStorageService storage;
    private final ObjectMapper mapper;
    private final int maxRunningAgeSeconds;

    @org.springframework.beans.factory.annotation.Autowired
    public AuditExportWorkerService(AuditLogRepository repository, FileObjectStorageService storage,
            ObjectMapper mapper,
            @org.springframework.beans.factory.annotation.Value("${smart-mall.admin.audit-export.max-running-age-seconds:900}") int maxRunningAgeSeconds) {
        if (maxRunningAgeSeconds < 1) throw new IllegalArgumentException("Audit export running age must be positive");
        this.repository = repository;
        this.storage = storage;
        this.mapper = mapper;
        this.maxRunningAgeSeconds = maxRunningAgeSeconds;
    }

    public AuditExportWorkerService(AuditLogRepository repository, FileObjectStorageService storage, ObjectMapper mapper) {
        this(repository, storage, mapper, 900);
    }

    @Scheduled(initialDelayString = "${smart-mall.admin.audit-export.initial-delay-ms:15000}",
            fixedDelayString = "${smart-mall.admin.audit-export.scan-interval-ms:10000}")
    public void poll() {
        String token = "audit-" + UUID.randomUUID();
        AuditLogRepository.AuditExportJob job = repository.claimApprovedExport(token);
        if (job == null) return;
        Path source = null;
        long fileId = 0;
        String objectKey = null;
        boolean activated = false;
        try {
            source = Files.createTempFile("audit-export-", ".csv");
            List<AuditLogEntry> rows = repository.findForExport(query(job.scopeJson()));
            if (rows.size() > MAX_EXPORT_ROWS) {
                throw new IllegalStateException("Audit export exceeds the row limit.");
            }
            writeCsv(source, rows);
            byte[] bytes = Files.readAllBytes(source);
            fileId = storage.nextId();
            objectKey = "audit-export/" + Long.toUnsignedString(job.id()) + ".csv";
            storage.createUploading(fileId, objectKey, "audit-export-" + job.id() + ".csv",
                    "text/csv; charset=utf-8", bytes.length, sha256(bytes), "EXPORT", job.requestedBy());
            storage.put(objectKey, source, "text/csv; charset=utf-8");
            storage.activate(fileId);
            activated = true;
            if (!repository.completeExport(job.id(), fileId, LocalDateTime.now(ZoneOffset.UTC).plusHours(24))) {
                cleanupArtifact(fileId, objectKey, true);
                repository.failExport(job.id(), "EXPORT_COMPLETION_CONFLICT");
                log.warn("audit_export_completion_lost jobId={}", Long.toUnsignedString(job.id()));
            }
        } catch (Exception ex) {
            if (fileId != 0) {
                cleanupArtifact(fileId, objectKey, activated);
            }
            repository.failExport(job.id(), "EXPORT_GENERATION_FAILED");
            log.error("audit_export_failed jobId={} exceptionType={}",
                    Long.toUnsignedString(job.id()), ex.getClass().getSimpleName());
        } finally {
            if (source != null) try { Files.deleteIfExists(source); } catch (IOException ignored) { }
        }
    }

    @Scheduled(initialDelayString = "${smart-mall.admin.audit-export.cleanup-initial-delay-ms:60000}",
            fixedDelayString = "${smart-mall.admin.audit-export.cleanup-interval-ms:60000}")
    public void cleanupExpired() {
        for (AuditLogRepository.ExpiredAuditExport expired : repository.findExpiredExports(50)) {
            try {
                if (expired.objectKey() != null) storage.delete(expired.objectKey());
                if (expired.fileId() != null) storage.deleteMetadata(expired.fileId());
                if (!repository.markExpired(expired.id())) continue;
            } catch (RuntimeException ex) {
                log.error("audit_export_cleanup_failed jobId={} exceptionType={}",
                        Long.toUnsignedString(expired.id()), ex.getClass().getSimpleName());
            }
        }
    }

    @Scheduled(initialDelayString = "${smart-mall.admin.audit-export.cleanup-initial-delay-ms:60000}",
            fixedDelayString = "${smart-mall.admin.audit-export.cleanup-interval-ms:60000}")
    public void cleanupFailedArtifacts() {
        // Recovery terminates jobs past the configured age; it never regenerates an approved export.
        repository.failStaleExports(maxRunningAgeSeconds, 50);
        for (AuditLogRepository.FailedExportArtifact artifact : repository.findFailedExportArtifacts(storage.bucket(), 50)) {
            try {
                storage.delete(artifact.objectKey());
                repository.markFailedExportArtifactDeleted(artifact.jobId(), artifact.fileId(), storage.bucket());
            } catch (RuntimeException failure) {
                // Keep metadata eligible for the next scan if storage or metadata cleanup failed.
                log.warn("audit_export_failed_artifact_cleanup_failed jobId={} fileId={} exceptionType={}",
                        artifact.jobId(), artifact.fileId(), failure.getClass().getSimpleName());
            }
        }
    }

    private AuditLogQuery query(String scopeJson) throws IOException {
        JsonNode filters = mapper.readTree(scopeJson).path("filters");
        return new AuditLogQuery(longValue(filters, "actorUserId"), text(filters, "actionCode"),
                text(filters, "targetType"), text(filters, "targetId"), text(filters, "resultCode"),
                text(filters, "traceId"), date(filters, "from"), date(filters, "to"), null, null, MAX_EXPORT_ROWS + 1);
    }

    private void writeCsv(Path target, List<AuditLogEntry> rows) throws IOException {
        try (BufferedWriter out = Files.newBufferedWriter(target, StandardCharsets.UTF_8)) {
            out.write("id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json,created_at\n");
            for (AuditLogEntry row : rows) {
                List<String> values = List.of(Long.toUnsignedString(row.id()), safe(row.traceId()),
                        row.actorUserId() == null ? "" : Long.toUnsignedString(row.actorUserId()),
                        safe(row.actorRoleCode()), safe(row.actionCode()), safe(row.targetType()), safe(row.targetId()),
                        safe(row.resultCode()), safe(row.beforeJson()), safe(row.afterJson()), row.createdAt().toString());
                out.write(values.stream().map(this::csv).reduce((a, b) -> a + "," + b).orElse(""));
                out.write('\n');
            }
        }
    }

    private String csv(String value) {
        if (value == null) return "";
        int firstSignificant = 0;
        while (firstSignificant < value.length()
                && (Character.isWhitespace(value.charAt(firstSignificant))
                        || Character.isISOControl(value.charAt(firstSignificant)))) {
            firstSignificant++;
        }
        if (firstSignificant < value.length() && "=+-@".indexOf(value.charAt(firstSignificant)) >= 0) {
            value = "'" + value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private void cleanupArtifact(long fileId, String objectKey, boolean activated) {
        if (objectKey != null) {
            try { storage.delete(objectKey); } catch (RuntimeException cleanupError) {
                log.error("audit_export_object_cleanup_failed fileId={} exceptionType={}",
                        Long.toUnsignedString(fileId), cleanupError.getClass().getSimpleName());
            }
        }
        try { storage.fail(fileId); } catch (RuntimeException ignored) { }
        if (activated) {
            try { storage.deleteMetadata(fileId); } catch (RuntimeException cleanupError) {
                log.error("audit_export_metadata_cleanup_failed fileId={} exceptionType={}",
                        Long.toUnsignedString(fileId), cleanupError.getClass().getSimpleName());
            }
        }
    }

    private static String safe(String value) { return value == null ? "" : value; }

    private byte[] sha256(byte[] bytes) throws Exception { return MessageDigest.getInstance("SHA-256").digest(bytes); }
    private static String text(JsonNode node, String name) { return node.hasNonNull(name) ? node.get(name).asText() : null; }
    private static Long longValue(JsonNode node, String name) {
        String value = text(node, name); return value == null ? null : Long.parseUnsignedLong(value);
    }
    private static LocalDateTime date(JsonNode node, String name) {
        String value = text(node, name); return value == null ? null : LocalDateTime.parse(value);
    }
}
