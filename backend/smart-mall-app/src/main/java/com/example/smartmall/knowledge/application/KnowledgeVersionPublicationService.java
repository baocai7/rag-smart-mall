package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.indexing.KnowledgeChunkProvenance;
import com.example.smartmall.shared.indexing.KnowledgeVersionIndexVerificationPort;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeVersionPublicationService {
    private final KnowledgeVersionLifecycleRepository repository;
    private final KnowledgeVersionIndexVerificationPort verification;
    private final Clock clock;
    private final TraceIdGenerator traceIds;

    public KnowledgeVersionPublicationService(KnowledgeVersionLifecycleRepository repository,
            KnowledgeVersionIndexVerificationPort verification, Clock clock, TraceIdGenerator traceIds) {
        this.repository = repository;
        this.verification = verification;
        this.clock = clock;
        this.traceIds = traceIds;
    }

    @Transactional(propagation = Propagation.NEVER)
    public KnowledgeVersionActionResult publish(long versionId, int expectedSourceVersion,
            CurrentPrincipal actor, boolean rollback) {
        validate(versionId, expectedSourceVersion, actor);
        var candidate = repository.findPublication(versionId).orElseThrow(() ->
                new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found."));
        if (candidate.sourceVersion() != expectedSourceVersion || !"ENABLED".equals(candidate.sourceStatus())
                || !(rollback ? "DISABLED" : "INDEXING").equals(candidate.status())
                || candidate.indexVersion() < 1 || candidate.chunkCount() < 1
                || candidate.chunkCount() > 10_000 || candidate.chunks().size() != candidate.chunkCount()) {
            throw conflict();
        }
        for (int i = 0; i < candidate.chunks().size(); i++) {
            if (candidate.chunks().get(i).chunkNo() != i + 1) throw conflict();
        }
        boolean verified;
        try {
            verified = verification.verify(Long.toUnsignedString(candidate.sourceId()), Long.toUnsignedString(versionId),
                    candidate.indexVersion(), candidate.chunks().stream().map(chunk -> new KnowledgeChunkProvenance(
                            chunk.chunkNo(), chunk.esDocumentId(), chunk.contentHash(), chunk.pageFrom(), chunk.pageTo())).toList());
        } catch (RuntimeException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Knowledge index verification is temporarily unavailable.");
        }
        if (!verified) throw conflict();
        return repository.activate(candidate, expectedSourceVersion, actor.userId(), role(actor),
                traceId(), rollback, now());
    }

    @Transactional(propagation = Propagation.NEVER)
    public KnowledgeVersionActionResult disable(long versionId, int expectedSourceVersion, CurrentPrincipal actor) {
        validate(versionId, expectedSourceVersion, actor);
        return repository.disable(versionId, expectedSourceVersion, actor.userId(), role(actor), traceId(), now());
    }

    private void validate(long versionId, int expectedSourceVersion, CurrentPrincipal actor) {
        if (versionId <= 0 || expectedSourceVersion < 0 || actor == null || actor.userId() <= 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Version, source version and actor must be valid.");
        }
    }

    private String role(CurrentPrincipal actor) { return actor.roles().stream().sorted().findFirst().orElse("UNKNOWN"); }
    private String traceId() { return TraceContext.currentTraceId().orElseGet(traceIds::next); }
    private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC); }
    private ApiException conflict() {
        return new ApiException(ErrorCode.STATE_CONFLICT, "Knowledge version is not verified or its source changed.");
    }
}
