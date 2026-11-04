package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.AuditLogEntry;
import com.example.smartmall.admin.domain.AuditLogPage;
import com.example.smartmall.admin.domain.AuditLogQuery;
import com.example.smartmall.admin.domain.AuditLogRepository;
import com.example.smartmall.admin.domain.AuditExportRequest;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.io.InputStream;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import com.example.smartmall.file.application.FileObjectStorageService;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {
    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 100;
    private static final Set<String> RESULTS = Set.of("SUCCESS", "FAILED", "DENIED");
    private final AuditLogRepository repository;
    private final ObjectMapper mapper;
    private final TraceIdGenerator ids;
    private final FileObjectStorageService fileStorage;
    private final CurrentPrincipalProvider principals;

    @org.springframework.beans.factory.annotation.Autowired
    public AuditLogService(AuditLogRepository repository, ObjectMapper mapper, TraceIdGenerator ids,
            FileObjectStorageService fileStorage, CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.mapper = mapper;
        this.ids = ids;
        this.fileStorage = fileStorage;
        this.principals = principals;
    }

    public AuditLogService(AuditLogRepository repository, ObjectMapper mapper, TraceIdGenerator ids,
            CurrentPrincipalProvider principals) {
        this(repository, mapper, ids, null, principals);
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public AuditLogPage list(String actorUserId, String actionCode, String targetType, String targetId,
            String resultCode, String traceId, String from, String to, String cursor, String limit) {
        AuditLogQuery query = query(actorUserId, actionCode, targetType, targetId, resultCode,
                traceId, from, to, cursor, limit);
        try {
            long actor = authorize();
            List<AuditLogEntry> rows = repository.find(query);
            boolean more = rows.size() > query.limit() - 1;
            List<AuditLogEntry> items = more ? rows.subList(0, query.limit() - 1) : rows;
            var page = new AuditLogPage(items, more, more ? encode(items.getLast()) : null);
            recheck(actor);
            return page;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        if (!repository.mayRead(actor)) {
            throw denied();
        }
        return actor;
    }

    private void recheckExport(long actor) {
        if (authorizeExport() != actor) {
            throw deniedExport();
        }
    }

    private long authorizeExport() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        if (!repository.mayExport(actor)) {
            throw deniedExport();
        }
        return actor;
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current audit permission is required.");
    }

    private ApiException deniedExport() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current audit export permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Audit logs are currently unavailable.");
    }

    private AuditLogQuery query(String actorUserId, String actionCode, String targetType, String targetId,
            String resultCode, String traceId, String from, String to, String cursor, String limit) {
        Long actor = optionalId(actorUserId, "actorUserId");
        String result = normalize(resultCode);
        if (result != null && !RESULTS.contains(result)) {
            throw validation("resultCode must be SUCCESS, FAILED, or DENIED.");
        }
        String action = boundedUpper(actionCode, "actionCode", 64);
        String target = boundedUpper(targetType, "targetType", 64);
        String targetValue = boundedRaw(targetId, "targetId", 64);
        String trace = boundedRaw(traceId, "traceId", 26);
        LocalDateTime start = date(from, "from");
        LocalDateTime end = date(to, "to");
        if (start != null && end != null && start.isAfter(end)) throw validation("from must not be after to.");
        int pageSize = positive(limit, DEFAULT_LIMIT, MAX_LIMIT, "limit");
        Cursor decoded = decode(cursor);
        return new AuditLogQuery(actor, action, target, targetValue,
                result, trace, start, end, decoded == null ? null : decoded.createdAt(),
                decoded == null ? null : decoded.id(), pageSize + 1);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ExportRequestResult requestExport(long actorId, Set<String> roles, String reason,
            String confirmationText,
            String actorUserId, String actionCode, String targetType, String targetId,
            String resultCode, String traceId, String from, String to) {
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.length() < 20 || cleanReason.length() > 500) {
            throw validation("reason must contain between 20 and 500 characters.");
        }
        if (!"EXPORT AUDIT LOGS".equals(confirmationText)) {
            throw validation("confirmationText must exactly match EXPORT AUDIT LOGS.");
        }
        query(actorUserId, actionCode, targetType, targetId, resultCode, traceId, from, to, null, "1");
        Map<String, Object> filters = new LinkedHashMap<>();
        put(filters, "actorUserId", actorUserId); put(filters, "actionCode", actionCode);
        put(filters, "targetType", targetType); put(filters, "targetId", targetId);
        put(filters, "resultCode", resultCode); put(filters, "traceId", traceId);
        put(filters, "from", from); put(filters, "to", to);
        try {
            long actor = authorize();
            if (actor != actorId) throw denied();
            long id = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
            String role = roles.contains("PLATFORM_ADMIN") ? "PLATFORM_ADMIN"
                    : roles.stream().sorted().findFirst().orElse(null);
            String requestTraceId = TraceContext.currentTraceId().orElseGet(ids::next);
            Map<String, Object> scope = new LinkedHashMap<>();
            scope.put("filters", filters);
            scope.put("reason", cleanReason);
            scope.put("redacted", true);
            repository.appendExportRequest(id, actor, role, requestTraceId, mapper.writeValueAsString(scope),
                    confirmationHash(id, confirmationText));
            recheck(actor);
            return new ExportRequestResult(Long.toUnsignedString(id), "PENDING");
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Export request could not be recorded.");
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public AuditExportRequest exportRequest(String requestId) {
        Long parsed = optionalId(requestId, "requestId");
        if (parsed == null) throw validation("requestId is required.");
        try {
            long actor = authorize();
            AuditExportRequest request = repository.findExportRequest(parsed);
            if (request == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Audit export request was not found.");
            }
            recheck(actor);
            return request;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ExportDecisionResult decideExport(String requestId, long reviewerId, boolean approve,
            String reason) {
        Long parsed = optionalId(requestId, "requestId");
        if (parsed == null) throw validation("requestId is required.");
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.length() < 5 || cleanReason.length() > 500) {
            throw validation("decision reason must contain between 5 and 500 characters.");
        }
        try {
            long actor = authorizeExport();
            if (actor != reviewerId) throw deniedExport();
            AuditExportRequest request = repository.findExportRequest(parsed);
            if (request == null) {
                recheckExport(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Audit export request was not found.");
            }
            if (request.requestedBy() != null && request.requestedBy() == reviewerId) {
                throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION,
                        "The requester cannot approve their own audit export.");
            }
            String traceId = TraceContext.currentTraceId().orElseGet(ids::next);
            if (!repository.decideExport(parsed, request.requestedBy() == null ? 0 : request.requestedBy(),
                    actor, approve, cleanReason.isBlank() ? null : cleanReason, traceId)) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Audit export request is no longer pending.");
            }
            recheckExport(actor);
            return new ExportDecisionResult(Long.toUnsignedString(parsed), approve ? "APPROVED" : "REJECTED");
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ExportDownload downloadExport(String requestId, long actorId) {
        Long parsed = optionalId(requestId, "requestId");
        if (parsed == null) throw validation("requestId is required.");
        InputStream stream = null;
        try {
            long actor = authorizeExport();
            if (actor != actorId) throw deniedExport();
            AuditLogRepository.AuditExportDownload download = repository.findExportDownload(parsed);
            if (download == null) {
                recheckExport(actor);
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Audit export is unavailable, expired, or already downloaded.");
            }
            stream = fileStorage.get(download.objectKey());
            String traceId = TraceContext.currentTraceId().orElseGet(ids::next);
            if (!repository.markDownloaded(parsed, actor, traceId)) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        "Audit export is unavailable, expired, or already downloaded.");
            }
            recheckExport(actor);
            return new ExportDownload(stream, download.contentType(), download.originalName(), download.sizeBytes());
        } catch (DataAccessException | TransactionException e) {
            closeQuietly(stream);
            throw unavailable();
        } catch (RuntimeException ex) {
            closeQuietly(stream);
            throw ex;
        }
    }

    private void closeQuietly(InputStream stream) {
        if (stream == null) return;
        try { stream.close(); } catch (java.io.IOException ignored) { }
    }

    private String confirmationHash(long id, String confirmationText) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest((Long.toUnsignedString(id) + ":" + confirmationText.trim())
                            .getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Export request could not be recorded.");
        }
    }

    private String encode(AuditLogEntry item) {
        String value = item.createdAt().toInstant(ZoneOffset.UTC).toEpochMilli() + ":" + Long.toUnsignedString(item.id());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private Cursor decode(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
            String[] pieces = decoded.split(":", -1);
            if (pieces.length != 2) throw new IllegalArgumentException();
            long millis = Long.parseLong(pieces[0]);
            long id = Long.parseUnsignedLong(pieces[1]);
            if (millis < 0 || id <= 0) throw new IllegalArgumentException();
            return new Cursor(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), ZoneOffset.UTC), id);
        } catch (RuntimeException ex) {
            throw validation("cursor is invalid.");
        }
    }
    private Long optionalId(String v, String f) { if (v == null || v.isBlank()) return null; try { long n=Long.parseUnsignedLong(v.trim()); if(n<=0) throw new NumberFormatException(); return n; } catch(NumberFormatException e){ throw validation(f+" must be a positive integer."); } }
    private String boundedUpper(String v, String f, int max) { String n=normalize(v); if(n!=null && n.length()>max) throw validation(f+" is too long."); return n; }
    private String boundedRaw(String v, String f, int max) { String n=v==null||v.isBlank()?null:v.trim(); if(n!=null&&n.length()>max)throw validation(f+" is too long."); return n; }
    private String normalize(String v) { return v == null || v.isBlank() ? null : v.trim().toUpperCase(Locale.ROOT); }
    private LocalDateTime date(String v, String f) { if(v==null||v.isBlank()) return null; try{return LocalDateTime.parse(v.trim());}catch(DateTimeParseException e){throw validation(f+" must be an ISO local date-time.");} }
    private int positive(String v,int d,int max,String f){ if(v==null||v.isBlank()) return d; try{int n=Integer.parseInt(v.trim()); if(n<1||n>max) throw new NumberFormatException(); return n;}catch(NumberFormatException e){throw validation(f+" must be between 1 and "+max+".");} }
    private void put(Map<String,Object> m,String k,String v){ if(v!=null&&!v.isBlank())m.put(k,v.trim()); }
    private ApiException validation(String message){ return new ApiException(ErrorCode.VALIDATION_FAILED,message); }
    private record Cursor(LocalDateTime createdAt,long id){}
    public record ExportRequestResult(String requestId,String status){}
    public record ExportDecisionResult(String requestId, String status) {}
    public record ExportDownload(InputStream stream, String contentType, String originalName, long sizeBytes) {}
}
