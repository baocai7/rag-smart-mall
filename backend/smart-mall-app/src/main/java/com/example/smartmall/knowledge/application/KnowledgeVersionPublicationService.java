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
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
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
            CurrentPrincipal actor, boolean rollback, KnowledgeVersionActionConsent consent) {
        try {
            validate(versionId, expectedSourceVersion, actor);
            requireConsent(consent,versionId,expectedSourceVersion,rollback?KnowledgeVersionActionConsent.Operation.ROLLBACK:KnowledgeVersionActionConsent.Operation.PUBLISH);
            authorize(actor);
            var found = repository.findPublication(versionId);
            if (found.isEmpty()) {
                recheck(actor);
                throw notFound();
            }
            recheck(actor);
            var candidate = found.get();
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
            return repository.activate(candidate, expectedSourceVersion, actor.userId(),
                    traceId(), rollback, now(), consent);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.NEVER)
    public KnowledgeVersionActionResult disable(long versionId, int expectedSourceVersion, CurrentPrincipal actor, KnowledgeVersionActionConsent consent) {
        try {
            validate(versionId, expectedSourceVersion, actor);
            requireConsent(consent,versionId,expectedSourceVersion,KnowledgeVersionActionConsent.Operation.DISABLE);
            authorize(actor);
            var found = repository.findPublication(versionId);
            if (found.isEmpty()) {
                recheck(actor);
                throw notFound();
            }
            recheck(actor);
            return repository.disable(versionId, expectedSourceVersion, actor.userId(), traceId(), now(), consent);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private void requireConsent(KnowledgeVersionActionConsent consent,long versionId,int expectedSourceVersion,KnowledgeVersionActionConsent.Operation operation){
        if(consent==null)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Explicit knowledge action confirmation is required.");
        consent.requireMatches(versionId,expectedSourceVersion,operation);
    }
    private void validate(long versionId, int expectedSourceVersion, CurrentPrincipal actor) {
        if (actor == null || actor.userId() <= 0) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.");
        }
        if (versionId <= 0 || expectedSourceVersion < 0 || expectedSourceVersion == Integer.MAX_VALUE) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Version, source version and actor must be valid.");
        }
    }

    private void recheck(CurrentPrincipal actor) {
        authorize(actor);
    }

    private void authorize(CurrentPrincipal actor) {
        if (repository.currentPublisherRole(actor.userId()) == null) {
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Current knowledge publication permission is required.");
        }
    }

    private ApiException notFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
    }
    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Knowledge publication is currently unavailable.");
    }
    private String traceId() { return TraceContext.currentTraceId().orElseGet(traceIds::next); }
    private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC); }
    private ApiException conflict() {
        return new ApiException(ErrorCode.STATE_CONFLICT, "Knowledge version is not verified or its source changed.");
    }
}
