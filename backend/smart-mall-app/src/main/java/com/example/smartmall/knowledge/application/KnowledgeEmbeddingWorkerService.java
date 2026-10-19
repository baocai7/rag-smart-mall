package com.example.smartmall.knowledge.application;

import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContext;
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContextRepository;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.shared.indexing.KnowledgeIndexWritePort;
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteRequest;
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteResult;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import org.springframework.stereotype.Service;

/** Runs the leased SPLIT→EMBED→WRITE_ES→VERIFY portion of one knowledge job. */
@Service
public class KnowledgeEmbeddingWorkerService {

    private final KnowledgeVersionDocumentService documentService;
    private final KnowledgeChunkingService chunkingService;
    private final EmbeddingClient embeddingClient;
    private final KnowledgeVersionIndexContextRepository contextRepository;
    private final KnowledgeIndexWritePort indexWriter;
    private final KnowledgeIndexJobCompletionService completion;
    private final KnowledgeIndexJobStageService stageService;

    public KnowledgeEmbeddingWorkerService(KnowledgeVersionDocumentService documentService,
            KnowledgeChunkingService chunkingService, EmbeddingClient embeddingClient,
            KnowledgeVersionIndexContextRepository contextRepository,
            KnowledgeIndexWritePort indexWriter, KnowledgeIndexJobCompletionService completion,
            KnowledgeIndexJobStageService stageService) {
        this.documentService = documentService;
        this.chunkingService = chunkingService;
        this.embeddingClient = embeddingClient;
        this.contextRepository = contextRepository;
        this.indexWriter = indexWriter;
        this.completion = completion;
        this.stageService = stageService;
    }

    public WorkerResult process(KnowledgeIndexJobClaim claim, String workerId) {
        return process(claim, workerId, () -> {
            if (Thread.currentThread().isInterrupted()) {
                throw new IllegalStateException("Knowledge indexing was interrupted.");
            }
        });
    }

    public WorkerResult process(KnowledgeIndexJobClaim claim, String workerId, Runnable checkLease) {
        if (claim == null || claim.id() <= 0 || claim.versionId() <= 0) {
            throw new IllegalArgumentException("A valid knowledge index job claim is required.");
        }
        if (claim.stage() != KnowledgeIndexStage.SPLIT
                && claim.stage() != KnowledgeIndexStage.EMBED
                && claim.stage() != KnowledgeIndexStage.WRITE_ES
                && claim.stage() != KnowledgeIndexStage.VERIFY
                && claim.stage() != KnowledgeIndexStage.SWITCH_ALIAS) {
            throw new IllegalArgumentException("Knowledge job is not ready for embedding/indexing.");
        }
        String normalizedWorkerId = workerId == null ? "" : workerId.trim();
        if (normalizedWorkerId.isEmpty() || normalizedWorkerId.length() > 128) {
            throw new IllegalArgumentException("workerId must contain 1 to 128 characters.");
        }
        java.util.Objects.requireNonNull(checkLease, "checkLease").run();
        KnowledgeVersionIndexContext context = contextRepository.findByVersionId(claim.versionId())
                .orElseThrow(() -> new IllegalStateException("Knowledge version metadata is unavailable."));
        ParsedKnowledgeDocument parsed = documentService.parseVersion(claim.versionId());
        List<KnowledgeChunk> chunks = chunkingService.chunk(parsed);
        if (chunks.isEmpty() || chunks.size() > 10_000) {
            throw new IllegalStateException("Knowledge document requires 1 to 10000 indexable chunks.");
        }
        KnowledgeIndexStage current = claim.stage();
        if (current == KnowledgeIndexStage.SPLIT) {
            stageService.advance(claim.id(), normalizedWorkerId, current, KnowledgeIndexStage.EMBED, 45);
            current = KnowledgeIndexStage.EMBED;
        }
        List<EmbeddingVector> vectors = embedBatches(chunks, checkLease);
        Map<Integer, EmbeddingVector> byIndex = vectors.stream()
                .collect(java.util.stream.Collectors.toMap(EmbeddingVector::index, value -> value,
                        (left, right) -> { throw new IllegalStateException("Embedding index is duplicated."); }));
        if (byIndex.size() != chunks.size()
                || chunks.stream().anyMatch(chunk -> !byIndex.containsKey(chunk.chunkNo() - 1))) {
            throw new IllegalStateException("Embedding result count or index does not match chunks.");
        }
        List<KnowledgeIndexWriteRequest> documents = chunks.stream()
                .map(chunk -> toDocument(context, chunk, byIndex.get(chunk.chunkNo() - 1)))
                .toList();
        if (current == KnowledgeIndexStage.EMBED) {
            stageService.advance(claim.id(), normalizedWorkerId, current, KnowledgeIndexStage.WRITE_ES, 65);
            current = KnowledgeIndexStage.WRITE_ES;
        }
        checkLease.run();
        KnowledgeIndexWriteResult write = indexWriter.writeAndVerifyKnowledge(documents);
        if (write == null || !Long.toUnsignedString(context.versionId()).equals(write.versionId())
                || write.chunkCount() != chunks.size()) {
            throw new IllegalStateException("Verified index result does not match the knowledge version.");
        }
        checkLease.run();
        if (current == KnowledgeIndexStage.WRITE_ES) {
            stageService.advance(claim.id(), normalizedWorkerId, current, KnowledgeIndexStage.VERIFY, 90);
        }
        List<KnowledgeIndexedChunk> indexedChunks = chunks.stream()
                .map(chunk -> new KnowledgeIndexedChunk(chunk.chunkNo(), chunk.pageNumber(),
                        chunk.pageNumber(), approximateTokenCount(chunk.content()), chunk.contentHash(),
                        context.versionId() + ":" + chunk.chunkNo()))
                .toList();
        completion.registerVerified(claim, normalizedWorkerId, context.sourceId(), indexedChunks);
        return new WorkerResult(write.physicalIndex(), context.versionId(), chunks.size(),
                current == KnowledgeIndexStage.SWITCH_ALIAS ? current : KnowledgeIndexStage.VERIFY);
    }

    private List<EmbeddingVector> embedBatches(List<KnowledgeChunk> chunks, Runnable checkLease) {
        int batchSize = embeddingClient.maxBatchSize();
        if (batchSize < 1 || batchSize > 256) {
            throw new IllegalStateException("Embedding batch size must be between 1 and 256.");
        }
        List<EmbeddingVector> vectors = new ArrayList<>(chunks.size());
        for (int offset = 0; offset < chunks.size(); offset += batchSize) {
            checkLease.run();
            List<KnowledgeChunk> batch = chunks.subList(offset, Math.min(offset + batchSize, chunks.size()));
            List<EmbeddingVector> result = embeddingClient.embed(batch.stream()
                    .map(KnowledgeChunk::content).toList());
            if (result == null || result.size() != batch.size()) {
                throw new IllegalStateException("Embedding batch result count does not match chunks.");
            }
            boolean[] seen = new boolean[batch.size()];
            for (EmbeddingVector vector : result) {
                if (vector == null || vector.index() < 0 || vector.index() >= batch.size()
                        || seen[vector.index()]) {
                    throw new IllegalStateException("Embedding batch result indices are invalid.");
                }
                seen[vector.index()] = true;
                vectors.add(new EmbeddingVector(offset + vector.index(), vector.values()));
            }
        }
        return List.copyOf(vectors);
    }

    private KnowledgeIndexWriteRequest toDocument(KnowledgeVersionIndexContext context,
            KnowledgeChunk chunk, EmbeddingVector vector) {
        return new KnowledgeIndexWriteRequest(Long.toUnsignedString(context.sourceId()),
                Long.toUnsignedString(context.versionId()),
                context.productId() == null ? null : Long.toUnsignedString(context.productId()),
                chunk.chunkNo(), chunk.pageNumber(), chunk.pageNumber(), chunk.contentHash(),
                chunk.content(), vector.values());
    }

    private int approximateTokenCount(String content) {
        return Math.max(1, (content.length() + 3) / 4);
    }

    public record WorkerResult(String physicalIndex, long versionId, int chunkCount,
            KnowledgeIndexStage stage) {
    }
}
