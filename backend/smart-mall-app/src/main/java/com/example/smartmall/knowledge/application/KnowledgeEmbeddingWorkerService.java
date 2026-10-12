package com.example.smartmall.knowledge.application;

import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
import com.example.smartmall.knowledge.domain.KnowledgeChunkWriteRepository;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContext;
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContextRepository;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.shared.indexing.KnowledgeIndexWritePort;
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteRequest;
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteResult;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Runs the leased SPLIT→EMBED→WRITE_ES→VERIFY portion of one knowledge job. */
@Service
public class KnowledgeEmbeddingWorkerService {

    private final KnowledgeVersionDocumentService documentService;
    private final KnowledgeChunkingService chunkingService;
    private final EmbeddingClient embeddingClient;
    private final KnowledgeVersionIndexContextRepository contextRepository;
    private final KnowledgeIndexWritePort indexWriter;
    private final KnowledgeChunkWriteRepository chunkRepository;
    private final KnowledgeIndexJobStageService stageService;

    public KnowledgeEmbeddingWorkerService(KnowledgeVersionDocumentService documentService,
            KnowledgeChunkingService chunkingService, EmbeddingClient embeddingClient,
            KnowledgeVersionIndexContextRepository contextRepository,
            KnowledgeIndexWritePort indexWriter, KnowledgeChunkWriteRepository chunkRepository,
            KnowledgeIndexJobStageService stageService) {
        this.documentService = documentService;
        this.chunkingService = chunkingService;
        this.embeddingClient = embeddingClient;
        this.contextRepository = contextRepository;
        this.indexWriter = indexWriter;
        this.chunkRepository = chunkRepository;
        this.stageService = stageService;
    }

    public WorkerResult process(KnowledgeIndexJobClaim claim, String workerId) {
        if (claim == null || claim.id() <= 0 || claim.versionId() <= 0) {
            throw new IllegalArgumentException("A valid knowledge index job claim is required.");
        }
        if (claim.stage() != KnowledgeIndexStage.SPLIT
                && claim.stage() != KnowledgeIndexStage.EMBED
                && claim.stage() != KnowledgeIndexStage.WRITE_ES
                && claim.stage() != KnowledgeIndexStage.VERIFY) {
            throw new IllegalArgumentException("Knowledge job is not ready for embedding/indexing.");
        }
        String normalizedWorkerId = workerId == null ? "" : workerId.trim();
        if (normalizedWorkerId.isEmpty() || normalizedWorkerId.length() > 128) {
            throw new IllegalArgumentException("workerId must contain 1 to 128 characters.");
        }
        KnowledgeVersionIndexContext context = contextRepository.findByVersionId(claim.versionId())
                .orElseThrow(() -> new IllegalStateException("Knowledge version metadata is unavailable."));
        ParsedKnowledgeDocument parsed = documentService.parseVersion(claim.versionId());
        List<KnowledgeChunk> chunks = chunkingService.chunk(parsed);
        if (chunks.isEmpty()) {
            throw new IllegalStateException("Knowledge document produced no indexable chunks.");
        }
        KnowledgeIndexStage current = claim.stage();
        if (current == KnowledgeIndexStage.SPLIT) {
            stageService.advance(claim.id(), normalizedWorkerId, current, KnowledgeIndexStage.EMBED, 45);
            current = KnowledgeIndexStage.EMBED;
        }
        List<EmbeddingVector> vectors = embeddingClient.embed(chunks.stream()
                .map(KnowledgeChunk::content).toList());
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
        KnowledgeIndexWriteResult write = indexWriter.writeAndVerifyKnowledge(documents);
        if (current == KnowledgeIndexStage.WRITE_ES) {
            stageService.advance(claim.id(), normalizedWorkerId, current, KnowledgeIndexStage.VERIFY, 90);
        }
        List<KnowledgeIndexedChunk> indexedChunks = chunks.stream()
                .map(chunk -> new KnowledgeIndexedChunk(chunk.chunkNo(), chunk.pageNumber(),
                        chunk.pageNumber(), approximateTokenCount(chunk.content()), chunk.contentHash(),
                        context.versionId() + ":" + chunk.chunkNo()))
                .toList();
        chunkRepository.registerIndexed(context.sourceId(), context.versionId(), indexedChunks,
                LocalDateTime.now(ZoneOffset.UTC));
        return new WorkerResult(write.physicalIndex(), context.versionId(), chunks.size(),
                KnowledgeIndexStage.VERIFY);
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
