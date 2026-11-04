package com.example.smartmall.ai.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.ai.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PromptManagementService {
    private final PromptManagementRepository repository;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final TraceIdGenerator traces;
    private final CurrentPrincipalProvider principals;

    public PromptManagementService(PromptManagementRepository repository, ObjectMapper mapper,
            Clock clock, TraceIdGenerator traces, CurrentPrincipalProvider principals) {
        this.repository = repository; this.mapper = mapper; this.clock = clock; this.traces = traces;
        this.principals = principals;
    }
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public List<ModelProfile> models(String capability, String status) {
        String profileCapability = normalize(capability, "capability", "CHAT", "EMBEDDING");
        String profileStatus = normalize(status, "status", "ACTIVE", "DISABLED");
        try {
            long actor = authorize();
            List<ModelProfile> result = repository.findModelProfiles(profileCapability, profileStatus);
            recheck(actor);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public List<PromptTemplateSummary> templates(String status) {
        String templateStatus = normalize(status, "status", "ENABLED", "DISABLED");
        try {
            long actor = authorize();
            List<PromptTemplateSummary> result = repository.findTemplates(templateStatus);
            recheck(actor);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public List<PromptVersion> versions(String code, String status) {
        String template = text(code, "templateCode", 64).toUpperCase(Locale.ROOT);
        String versionStatus = normalize(status, "status", "DRAFT", "ACTIVE", "RETIRED");
        try {
            long actor = authorize();
            List<PromptVersion> result = repository.findVersions(template, versionStatus);
            recheck(actor);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public PromptVersion createDraft(String code, String content, JsonNode variables, CurrentPrincipal actor) {
        requireActor(actor);
        String template = text(code, "templateCode", 64).toUpperCase(Locale.ROOT);
        String body = text(content, "content", 100_000);
        if (variables == null || !variables.isObject()) throw invalid("variablesSchema must be a JSON object.");
        String schema;
        try { schema = mapper.writeValueAsString(variables); }
        catch (Exception ex) { throw invalid("variablesSchema is invalid JSON."); }
        try {
            long authorized = authorize();
            if (authorized != actor.userId()) {
                throw denied();
            }
            var templates = repository.findTemplates(null).stream()
                    .filter(item -> item.templateCode().equals(template)).toList();
            if (templates.isEmpty()) {
                recheck(authorized);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Prompt template was not found.");
            }
            int next = repository.findVersions(template, null).stream().mapToInt(PromptVersion::versionNo)
                    .max().orElse(0) + 1;
            String hash = HexFormat.of().formatHex(sha256(body.getBytes(StandardCharsets.UTF_8)));
            PromptVersion result = repository.createDraft(templates.getFirst().id(), IdWorker.getId(), next, body, hash,
                    schema, actor.userId(), now(), trace(), role(actor));
            recheck(authorized);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public PromptVersion activate(String versionId, CurrentPrincipal actor) {
        requireActor(actor);
        long id = id(versionId, "versionId");
        try {
            long authorized = authorize();
            if (authorized != actor.userId()) {
                throw denied();
            }
            PromptVersion result;
            try {
                result = repository.activate(id, actor.userId(), now(), trace(), role(actor));
            } catch (ApiException missing) {
                if (missing.errorCode() != ErrorCode.RESOURCE_NOT_FOUND) {
                    throw missing;
                }
                recheck(authorized);
                throw missing;
            }
            recheck(authorized);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }
    private byte[] sha256(byte[] value) { try { return MessageDigest.getInstance("SHA-256").digest(value); }
        catch (Exception ex) { throw new IllegalStateException("SHA-256 unavailable", ex); } }
    private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC); }
    private String trace() { return TraceContext.currentTraceId().orElseGet(traces::next); }
    private String role(CurrentPrincipal actor) { return actor.roles().stream().sorted().findFirst().orElse("UNKNOWN"); }
    private void requireActor(CurrentPrincipal actor) { if (actor == null || actor.userId() <= 0) throw invalid("A valid actor is required."); }
    private String text(String value, String field, int max) { String result = value == null ? "" : value.strip(); if (result.isEmpty() || result.length() > max) throw invalid(field + " must contain 1 to " + max + " characters."); return result; }
    private String normalize(String value, String field, String... allowed) { if (value == null || value.isBlank()) return null; String v = value.strip().toUpperCase(Locale.ROOT); for (String a : allowed) if (a.equals(v)) return v; throw invalid(field + " has an unsupported value."); }
    private long id(String value, String field) { try { long id = Long.parseUnsignedLong(value == null ? "" : value.strip()); if (id <= 0) throw new NumberFormatException(); return id; } catch (NumberFormatException ex) { throw invalid(field + " must be a positive integer."); } }
    private ApiException invalid(String message) { return new ApiException(ErrorCode.VALIDATION_FAILED, message); }
    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        if (!repository.mayManage(actor)) {
            throw denied();
        }
        return actor;
    }
    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }
    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current platform configuration permission is required.");
    }
    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Prompt management is currently unavailable.");
    }
}
