package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.KnowledgeChunk;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.springframework.stereotype.Service;

/** Builds a bounded admin preview without persisting chunks or calling ES. */
@Service
public class KnowledgeChunkPreviewService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 50;

    private final KnowledgeVersionDocumentService documentService;
    private final KnowledgeChunkingService chunkingService;

    public KnowledgeChunkPreviewService(KnowledgeVersionDocumentService documentService,
            KnowledgeChunkingService chunkingService) {
        this.documentService = documentService;
        this.chunkingService = chunkingService;
    }

    public KnowledgeChunkPreview preview(String versionId, String page, String size) {
        long id = parseId(versionId);
        int pageNumber = parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE);
        int pageSize = parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE);
        ParsedKnowledgeDocument document = documentService.parseVersion(id);
        if (document.requiresReview()) {
            return new KnowledgeChunkPreview(document.title(), true, 0, List.of(),
                    pageNumber, pageSize);
        }
        List<KnowledgeChunk> chunks = chunkingService.chunk(document);
        int from = Math.min((pageNumber - 1) * pageSize, chunks.size());
        int to = Math.min(from + pageSize, chunks.size());
        List<KnowledgeChunkPreviewItem> items = chunks.subList(from, to).stream()
                .map(KnowledgeChunkPreviewItem::from)
                .toList();
        return new KnowledgeChunkPreview(document.title(), false, chunks.size(), items,
                pageNumber, pageSize);
    }

    private long parseId(String value) {
        if (value == null || value.isBlank()) {
            throw validation("versionId is required.");
        }
        try {
            return Long.parseUnsignedLong(value.trim());
        } catch (NumberFormatException exception) {
            throw validation("versionId must be an unsigned integer within the supported ID range.");
        }
    }

    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            int number = Integer.parseInt(value.trim());
            if (number < 1 || number > maximum) {
                throw new NumberFormatException();
            }
            return number;
        } catch (NumberFormatException exception) {
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    public record KnowledgeChunkPreview(
            String title,
            boolean requiresReview,
            int total,
            List<KnowledgeChunkPreviewItem> items,
            int page,
            int size) {

        public KnowledgeChunkPreview {
            items = List.copyOf(items);
        }
    }

    public record KnowledgeChunkPreviewItem(
            int chunkNo,
            Integer pageNumber,
            String content,
            String contentHash) {

        static KnowledgeChunkPreviewItem from(KnowledgeChunk chunk) {
            return new KnowledgeChunkPreviewItem(chunk.chunkNo(), chunk.pageNumber(),
                    chunk.content(), chunk.contentHash());
        }
    }
}
