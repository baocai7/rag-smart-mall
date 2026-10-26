package com.example.smartmall.rag.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.rag.domain.CitationSnapshot;
import com.example.smartmall.rag.domain.RagObservabilityRepository;
import com.example.smartmall.rag.domain.RagRetrievalCandidate;
import com.example.smartmall.rag.domain.RagTraceRecord;
import com.example.smartmall.rag.domain.RagTracePersistenceResult;
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
import com.example.smartmall.rag.domain.TraceSnapshot;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Validates and atomically persists redacted RAG observability facts. */
@Service
public class RagTracePersistenceService {

    private static final Set<String> ROUTES = Set.of("KNOWLEDGE", "SEARCH", "REALTIME_PRODUCT", "ORDER",
            "DELIVERY", "MIXED", "HUMAN");
    private static final Set<String> STATUSES = Set.of("RECEIVED", "RETRIEVING", "TOOL_CALLING", "GENERATING",
            "COMPLETED", "DEGRADED", "FAILED", "CANCELLED");
    private static final Set<String> RETRIEVERS = Set.of("BM25", "KNN", "RRF");
    private static final Pattern ULID = Pattern.compile("[0-7][0-9A-HJKMNP-TV-Z]{25}");
    private static final Pattern HEX_256 = Pattern.compile("[0-9a-fA-F]{64}");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}]");
    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i)(prompt|api[_-]?key|secret|password|authorization|cookie|token|email|phone|mobile|address|身份证|手机号)");
    private static final int MAX_METADATA_LENGTH = 4_000;
    private static final int MAX_QUOTE_LENGTH = 500;
    private static final int MAX_COUNT = 65_535;

    private final RagObservabilityRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RagTracePersistenceService(RagObservabilityRepository repository, ObjectMapper objectMapper,
            Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    @Transactional
    public RagTracePersistenceResult persist(TraceSnapshot trace, List<RagRetrievalCandidate> candidates,
            List<CitationSnapshot> citations) {
        if (trace == null) {
            throw invalid("trace is required");
        }
        List<RagRetrievalCandidate> normalizedCandidates = candidates == null ? List.of() : List.copyOf(candidates);
        List<RetrievalHitSnapshot> normalizedHits = normalizedCandidates.stream()
                .map(RagRetrievalCandidate::hit).toList();
        List<CitationSnapshot> normalizedCitations = citations == null ? List.of() : List.copyOf(citations);
        LocalDateTime createdAt = trace.createdAt() == null
                ? LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC) : trace.createdAt();
        TraceSnapshot normalizedTrace = withCreatedAt(trace, createdAt);
        validateTrace(normalizedTrace);
        validateHits(normalizedHits);
        validateCandidates(normalizedCandidates);
        validateCitations(normalizedTrace, normalizedCandidates, normalizedCitations);

        long tracePk = IdWorker.getId();
        repository.insertTrace(tracePk, toPersistedRecord(normalizedTrace, sha256(trace.queryText().strip())));
        repository.insertRetrievalHits(tracePk, normalizedHits);
        if (!normalizedCitations.isEmpty()) {
            repository.insertCitations(trace.assistantMessageId(), normalizedCitations);
        }
        return new RagTracePersistenceResult(trace.traceId(), tracePk, normalizedHits.size(), normalizedCitations.size());
    }

    private void validateTrace(TraceSnapshot trace) {
        requireUlid(trace.traceId(), "traceId");
        if (trace.queryText() == null || trace.queryText().isBlank() || trace.queryText().strip().length() > 100_000) {
            throw invalid("queryText must contain 1 to 100000 characters");
        }
        requireSet(trace.route(), ROUTES, "route");
        requireSet(trace.status(), STATUSES, "status");
        requirePositiveIds(trace.sessionId(), trace.userId(), trace.userMessageId(), trace.assistantMessageId(),
                trace.chatModelProfileId(), trace.embeddingModelProfileId(), trace.promptVersionId());
        requireCount(trace.retrievalTopK(), "retrievalTopK");
        requireCount(trace.evidenceCount(), "evidenceCount");
        requireCount(trace.toolCount(), "toolCount");
        requireDuration(trace.retrievalMs(), "retrievalMs");
        requireDuration(trace.toolMs(), "toolMs");
        requireDuration(trace.firstTokenMs(), "firstTokenMs");
        requireDuration(trace.generationMs(), "generationMs");
        requireDuration(trace.totalMs(), "totalMs");
        requireDuration(trace.inputTokens(), "inputTokens");
        requireDuration(trace.outputTokens(), "outputTokens");
        requireShortText(trace.indexVersion(), 64, "indexVersion");
        requireShortText(trace.errorCode(), 64, "errorCode");
        if (trace.completedAt() != null && trace.createdAt() != null
                && trace.completedAt().isBefore(trace.createdAt())) {
            throw invalid("completedAt must not be before createdAt");
        }
        if (!trace.traceId().equals(trace.traceId().toUpperCase(Locale.ROOT))) {
            throw invalid("traceId must use uppercase ULID characters");
        }
    }

    private void validateHits(List<RetrievalHitSnapshot> hits) {
        Set<String> uniqueRanks = new HashSet<>();
        for (RetrievalHitSnapshot hit : hits) {
            if (hit == null) {
                throw invalid("retrieval hit must not be null");
            }
            requireSet(hit.retrieverType(), RETRIEVERS, "retrieverType");
            if (hit.rankNo() < 1 || hit.rankNo() > MAX_COUNT
                    || !uniqueRanks.add(hit.retrieverType() + ":" + hit.rankNo())) {
                throw invalid("retrieval hit rank must be unique and start at 1");
            }
            requirePositiveIds(hit.chunkId(), hit.sourceId(), hit.knowledgeVersionId(), hit.productId());
            if (hit.chunkId() != null && hit.knowledgeVersionId() == null) {
                throw invalid("a chunk candidate must include its knowledge version");
            }
            if (!Double.isFinite(hit.score()) || hit.score() < 0 || hit.score() > 9_999.99999999d) {
                throw invalid("retrieval hit score is outside the supported range");
            }
            if (hit.pageNo() != null && hit.pageNo() < 1) {
                throw invalid("pageNo must be positive");
            }
            if (hit.contentHash() != null && !HEX_256.matcher(hit.contentHash()).matches()) {
                throw invalid("contentHash must be a SHA-256 hex value");
            }
            validateMetadata(hit.metadataJson());
        }
    }

    private void validateCandidates(List<RagRetrievalCandidate> candidates) {
        for (RagRetrievalCandidate candidate : candidates) {
            if (candidate == null || candidate.hit() == null) {
                throw invalid("retrieval candidate must include a hit");
            }
            if (candidate.content() == null || candidate.content().isBlank() || candidate.content().length() > 32_000
                    || CONTROL.matcher(candidate.content()).find()) {
                throw invalid("retrieval candidate content is invalid");
            }
            if (candidate.sourceTitle() != null) {
                requireShortText(candidate.sourceTitle(), 255, "candidate sourceTitle");
            }
            if (candidate.sourceVersion() != null && candidate.sourceVersion() < 1) {
                throw invalid("candidate sourceVersion must be positive");
            }
            if (candidate.hit().chunkId() != null && candidate.hit().contentHash() == null) {
                throw invalid("a chunk candidate must include its content hash");
            }
            if (candidate.hit().contentHash() != null
                    && !candidate.hit().contentHash().equalsIgnoreCase(sha256Hex(candidate.content()))) {
                throw invalid("retrieval candidate content hash does not match");
            }
        }
    }

    private void validateCitations(TraceSnapshot trace, List<RagRetrievalCandidate> candidates,
            List<CitationSnapshot> citations) {
        if (!citations.isEmpty() && trace.assistantMessageId() == null) {
            throw invalid("citations require assistantMessageId");
        }
        Set<Integer> ordinals = new HashSet<>();
        for (CitationSnapshot citation : citations) {
            if (citation == null || citation.ordinal() < 1 || !ordinals.add(citation.ordinal())) {
                throw invalid("citation ordinals must be unique and start at 1");
            }
            requirePositiveIds(citation.sourceId(), citation.knowledgeVersionId(), citation.chunkId(), citation.productId());
            if (citation.sourceTitleSnapshot() == null) {
                throw invalid("sourceTitleSnapshot is required");
            }
            requireShortText(citation.sourceTitleSnapshot(), 255, "sourceTitleSnapshot");
            if (citation.pageNo() != null && citation.pageNo() < 1) {
                throw invalid("citation pageNo must be positive");
            }
            if (citation.sourceVersionSnapshot() != null && citation.sourceVersionSnapshot() < 1) {
                throw invalid("sourceVersionSnapshot must be positive");
            }
            if (citation.quoteSnapshot() == null || citation.quoteSnapshot().isBlank()
                    || citation.quoteSnapshot().strip().length() > MAX_QUOTE_LENGTH
                    || CONTROL.matcher(citation.quoteSnapshot()).find()) {
                throw invalid("quoteSnapshot must contain 1 to 500 safe characters");
            }
            if (citation.sourceId() == null && citation.knowledgeVersionId() == null
                    && citation.chunkId() == null && citation.productId() == null) {
                throw invalid("citation must contain a locating field");
            }
            if (!matchesCandidate(trace, citation, candidates)) {
                throw invalid("citation is not present in the current retrieval candidates");
            }
        }
        for (int ordinal = 1; ordinal <= citations.size(); ordinal++) {
            if (!ordinals.contains(ordinal)) {
                throw invalid("citation ordinals must be contiguous");
            }
        }
    }

    private boolean matchesCandidate(TraceSnapshot trace, CitationSnapshot citation, List<RagRetrievalCandidate> candidates) {
        return candidates.stream().anyMatch(candidate -> selectedForAnswer(trace,candidate.hit())
                && candidate.content().contains(citation.quoteSnapshot().strip())
                && java.util.Objects.equals(citation.sourceTitleSnapshot(), candidate.sourceTitle())
                && java.util.Objects.equals(citation.sourceVersionSnapshot(), candidate.sourceVersion())
                && candidateMatches(citation, candidate.hit()));
    }

    private boolean selectedForAnswer(TraceSnapshot trace,RetrievalHitSnapshot hit) {
        // Extractive guide answers never inject a model prompt. Keep that fact separate from citation eligibility.
        return hit.selectedForPrompt() || ("SEARCH".equals(trace.route()) && hit.productId()!=null && hit.sourceId()!=null
                && hit.knowledgeVersionId()!=null && hit.chunkId()!=null && "{\"usage\":\"EXTRACTIVE_GUIDE\"}".equals(hit.metadataJson()));
    }

    private boolean candidateMatches(CitationSnapshot citation, RetrievalHitSnapshot hit) {
        return (citation.chunkId() == null || citation.chunkId().equals(hit.chunkId()))
                && (citation.sourceId() == null || citation.sourceId().equals(hit.sourceId()))
                && (citation.knowledgeVersionId() == null
                        || citation.knowledgeVersionId().equals(hit.knowledgeVersionId()))
                && (citation.productId() == null || citation.productId().equals(hit.productId()))
                && (citation.pageNo() == null || citation.pageNo().equals(hit.pageNo()));
    }

    private void validateMetadata(String metadataJson) {
        if (metadataJson == null || metadataJson.isBlank()) {
            return;
        }
        if (metadataJson.strip().length() > MAX_METADATA_LENGTH || CONTROL.matcher(metadataJson).find()
                || SENSITIVE.matcher(metadataJson).find()) {
            throw invalid("metadataJson contains raw or sensitive fields");
        }
        try {
            JsonNode node = objectMapper.readTree(metadataJson);
            if (node == null || !node.isObject()) {
                throw invalid("metadataJson must be a JSON object");
            }
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw invalid("metadataJson must be valid JSON");
        }
    }

    private TraceSnapshot withCreatedAt(TraceSnapshot trace, LocalDateTime createdAt) {
        return new TraceSnapshot(trace.traceId(), trace.queryText(), trace.sessionId(), trace.userId(),
                trace.userMessageId(), trace.assistantMessageId(), trace.route(), trace.status(),
                trace.chatModelProfileId(), trace.embeddingModelProfileId(), trace.promptVersionId(),
                trace.indexVersion(), trace.retrievalTopK(), trace.evidenceCount(), trace.toolCount(),
                trace.retrievalMs(), trace.toolMs(), trace.firstTokenMs(), trace.generationMs(), trace.totalMs(),
                trace.inputTokens(), trace.outputTokens(), trace.errorCode(), createdAt, trace.completedAt());
    }

    private RagTraceRecord toPersistedRecord(TraceSnapshot trace, byte[] queryHash) {
        return new RagTraceRecord(trace.traceId(), queryHash, trace.sessionId(), trace.userId(),
                trace.userMessageId(), trace.assistantMessageId(), trace.route(), trace.status(),
                trace.chatModelProfileId(), trace.embeddingModelProfileId(), trace.promptVersionId(),
                trace.indexVersion(), trace.retrievalTopK(), trace.evidenceCount(), trace.toolCount(),
                trace.retrievalMs(), trace.toolMs(), trace.firstTokenMs(), trace.generationMs(), trace.totalMs(),
                trace.inputTokens(), trace.outputTokens(), trace.errorCode(), trace.createdAt(), trace.completedAt());
    }

    private byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required", exception);
        }
    }

    private String sha256Hex(String value) {
        return java.util.HexFormat.of().formatHex(sha256(value));
    }

    private void requireUlid(String value, String field) {
        if (value == null || !ULID.matcher(value).matches()) {
            throw invalid(field + " must be a valid ULID");
        }
    }

    private void requireSet(String value, Set<String> allowed, String field) {
        if (value == null || !allowed.contains(value)) {
            throw invalid(field + " is not an allowed value");
        }
    }

    private void requirePositiveIds(Long... values) {
        for (Long value : values) {
            if (value != null && value <= 0) {
                throw invalid("IDs must be positive");
            }
        }
    }

    private void requireCount(int value, String field) {
        if (value < 0 || value > MAX_COUNT) {
            throw invalid(field + " is outside the supported range");
        }
    }

    private void requireDuration(int value, String field) {
        if (value < 0) {
            throw invalid(field + " must not be negative");
        }
    }

    private void requireShortText(String value, int max, String field) {
        if (value != null && (value.isBlank() || value.length() > max || CONTROL.matcher(value).find())) {
            throw invalid(field + " is invalid");
        }
    }

    private IllegalArgumentException invalid(String message) {
        return new IllegalArgumentException("RAG observability input is invalid: " + message);
    }
}
