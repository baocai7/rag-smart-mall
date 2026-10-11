package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.knowledge.application.KnowledgeChunkPreviewService;
import com.example.smartmall.knowledge.application.KnowledgeChunkingService;
import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeChunkPreviewServiceTests {

    private final KnowledgeVersionDocumentService documents = mock(KnowledgeVersionDocumentService.class);
    private final KnowledgeChunkingService chunking = mock(KnowledgeChunkingService.class);
    private final KnowledgeChunkPreviewService service =
            new KnowledgeChunkPreviewService(documents, chunking);

    @Test
    void returnsBoundedPagedChunkPreview() {
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument("Guide",
                List.of(new ParsedKnowledgeDocument.ParsedPage(1, "text")), 4);
        List<KnowledgeChunk> chunks = List.of(
                new KnowledgeChunk(1, 1, "one", "a".repeat(64)),
                new KnowledgeChunk(2, 1, "two", "b".repeat(64)),
                new KnowledgeChunk(3, 1, "three", "c".repeat(64)));
        when(documents.parseVersion(22L)).thenReturn(document);
        when(chunking.chunk(document)).thenReturn(chunks);

        var result = service.preview("22", "2", "2");

        assertThat(result.title()).isEqualTo("Guide");
        assertThat(result.requiresReview()).isFalse();
        assertThat(result.total()).isEqualTo(3);
        assertThat(result.items()).extracting(item -> item.chunkNo()).containsExactly(3);
        assertThat(result.page()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(2);
    }

    @Test
    void reviewRequiredDocumentReturnsNoContentAndDoesNotChunk() {
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument("Scan",
                List.of(new ParsedKnowledgeDocument.ParsedPage(1, "")), 0, true);
        when(documents.parseVersion(22L)).thenReturn(document);

        var result = service.preview("22", null, null);

        assertThat(result.requiresReview()).isTrue();
        assertThat(result.total()).isZero();
        assertThat(result.items()).isEmpty();
        verify(chunking, never()).chunk(document);
    }

    @Test
    void rejectsInvalidVersionAndPageSize() {
        assertThatThrownBy(() -> service.preview("bad", null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThatThrownBy(() -> service.preview("22", "0", null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.preview("22", null, "51"))
                .isInstanceOf(ApiException.class);
    }
}
