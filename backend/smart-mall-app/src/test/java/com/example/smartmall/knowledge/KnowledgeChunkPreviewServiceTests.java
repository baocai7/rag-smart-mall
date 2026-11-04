package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.knowledge.application.KnowledgeChunkPreviewService;
import com.example.smartmall.knowledge.application.KnowledgeChunkingService;
import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.mockito.ArgumentMatchers.*;
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;

class KnowledgeChunkPreviewServiceTests {

    private final KnowledgeVersionDocumentService documents = mock(KnowledgeVersionDocumentService.class);
    private final KnowledgeChunkingService chunking = mock(KnowledgeChunkingService.class);
    private final KnowledgeManagementAuthorization authorization=mock(KnowledgeManagementAuthorization.class);
    private final KnowledgeManagementAuthorization.Manager actor=new KnowledgeManagementAuthorization.Manager(7,"PRODUCT_OPERATOR");
    private final KnowledgeChunkPreviewService service =
            new KnowledgeChunkPreviewService(documents, chunking, authorization);

    @BeforeEach void authority(){when(authorization.requireManager()).thenReturn(actor);when(authorization.recheck(actor)).thenReturn(actor);}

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
    @ParameterizedTest @ValueSource(strings={"0","-1","9223372036854775808","18446744073709551615"})
    void rejectsUnsupportedIdsBeforeParsing(String id) {
        assertThatThrownBy(() -> service.preview(id,null,null)).isInstanceOf(ApiException.class);
        verify(documents,never()).parseVersion(anyLong());
    }
    @Test void revokedCurrentAuthorityStopsBeforePrivateDocumentRead() {
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        assertThatThrownBy(() -> service.preview("22",null,null)).isInstanceOf(ApiException.class);
        verify(documents,never()).parseVersion(anyLong());
    }
    @Test void revocationAfterDocumentReadSuppressesPreviewContent() {
        var document=new ParsedKnowledgeDocument("Guide",List.of(new ParsedKnowledgeDocument.ParsedPage(1,"private preview")),15,true);
        when(documents.parseVersion(22)).thenReturn(document);
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        assertThatThrownBy(() -> service.preview("22",null,null)).isInstanceOf(ApiException.class).hasMessageNotContaining("private preview");
    }
    @Test void invalidPageIsRejectedBeforeAuthorization() { invalid("22", "0", null); }
    @Test void invalidSizeIsRejectedBeforeAuthorization() { invalid("22", null, "51"); }
    @Test void missingVersionIdIsRejectedBeforeAuthorization() { invalid(null, null, null); }
    @Test void blankVersionIdIsRejectedBeforeAuthorization() { invalid(" ", null, null); }
    @Test void invalidVersionIdIsRejectedBeforeAuthorization() { invalid("bad", null, null); }
    @Test void previewThenCurrentGrantRevocationWithholdsContent() {
        var document=new ParsedKnowledgeDocument("Guide",List.of(new ParsedKnowledgeDocument.ParsedPage(1,"private preview")),15);
        when(documents.parseVersion(22L)).thenAnswer(i->{
            when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            return document;
        });
        when(chunking.chunk(document)).thenReturn(List.of(new KnowledgeChunk(1,1,"private preview","a".repeat(64))));
        assertThatThrownBy(() -> service.preview("22",null,null)).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED))
                .hasMessageNotContaining("private preview");
    }
    @Test void missingDocumentThenCurrentGrantRevocationIsDeniedNotParseFailure() {
        when(documents.parseVersion(22L)).thenAnswer(i->{
            when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            throw new KnowledgeDocumentParseException("KNOWLEDGE_FILE_UNAVAILABLE","The knowledge version has no active file.");
        });
        assertThatThrownBy(() -> service.preview("22",null,null)).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    private void invalid(String versionId, String page, String size) {
        assertThatThrownBy(() -> service.preview(versionId, page, size)).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verifyNoInteractions(documents, chunking, authorization);
    }
}
