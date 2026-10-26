package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.example.smartmall.knowledge.application.KnowledgeParseWorkerService;
import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.knowledge.domain.KnowledgeParseResultRepository;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeParseWorkerServiceTests {

    private final KnowledgeVersionDocumentService documents = mock(KnowledgeVersionDocumentService.class);
    private final KnowledgeParseResultRepository repository = mock(KnowledgeParseResultRepository.class);
    private final KnowledgeParseWorkerService service = new KnowledgeParseWorkerService(documents, repository);

    @Test
    void successfulParseAdvancesOnlyToSplit() {
        when(repository.markParsing(eq(11L), eq(22L), eq("worker-a"), any())).thenReturn(true);
        when(documents.parseVersion(22L)).thenReturn(new ParsedKnowledgeDocument("Guide",
                List.of(new ParsedKnowledgeDocument.ParsedPage(1, "Guide text")), 10));
        when(repository.recordSuccess(eq(11L), eq(22L), eq("worker-a"),
                eq("tika-pdfbox-v1"), eq(1), eq(10), any())).thenReturn(true);

        assertThat(service.process(claim(KnowledgeIndexStage.PENDING), "worker-a").versionStatus())
                .isEqualTo("INDEXING");
        verify(repository, never()).recordFailure(any(Long.class), any(Long.class), any(), any(), any(), any());
    }

    @Test
    void textlessPdfEndsInReview() {
        when(repository.markParsing(eq(11L), eq(22L), eq("worker-a"), any())).thenReturn(true);
        when(documents.parseVersion(22L)).thenReturn(new ParsedKnowledgeDocument("",
                List.of(new ParsedKnowledgeDocument.ParsedPage(1, "")), 0, true));
        when(repository.recordNeedsReview(eq(11L), eq(22L), eq("worker-a"),
                eq("DOCUMENT_NEEDS_REVIEW"), any(), eq("tika-pdfbox-v1"),
                eq(1), eq(0), any())).thenReturn(true);

        assertThat(service.process(claim(KnowledgeIndexStage.PARSE), "worker-a").versionStatus())
                .isEqualTo("NEEDS_REVIEW");
        verify(repository, never()).recordSuccess(any(Long.class), any(Long.class), any(), any(),
                any(Integer.class), any(Integer.class), any());
    }

    @Test
    void parseFailureRecordsStableError() {
        when(repository.markParsing(eq(11L), eq(22L), eq("worker-a"), any())).thenReturn(true);
        when(documents.parseVersion(22L)).thenThrow(new KnowledgeDocumentParseException(
                "DOCUMENT_TYPE_MISMATCH", "Knowledge document content does not match its file type."));
        when(repository.recordFailure(eq(11L), eq(22L), eq("worker-a"),
                eq("DOCUMENT_TYPE_MISMATCH"), any(), any())).thenReturn(true);

        assertThat(service.process(claim(KnowledgeIndexStage.PARSE), "worker-a").versionStatus())
                .isEqualTo("FAILED");
    }

    @Test
    void storageOutageIsPropagatedForBoundedDependencyRetry() {
        when(repository.markParsing(eq(11L), eq(22L), eq("worker-a"), any())).thenReturn(true);
        var failure = new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "private-provider-diagnostic");
        when(documents.parseVersion(22L)).thenThrow(failure);

        assertThatThrownBy(() -> service.process(claim(KnowledgeIndexStage.PARSE), "worker-a"))
                .isSameAs(failure);
        verify(repository).markParsing(eq(11L), eq(22L), eq("worker-a"), any());
        verifyNoMoreInteractions(repository);
    }

    @Test
    void lostLeaseCannotWriteParseResult() {
        when(repository.markParsing(eq(11L), eq(22L), eq("worker-a"), any())).thenReturn(true);
        when(documents.parseVersion(22L)).thenReturn(new ParsedKnowledgeDocument("Guide",
                List.of(new ParsedKnowledgeDocument.ParsedPage(null, "text")), 4));

        assertThatThrownBy(() -> service.process(claim(KnowledgeIndexStage.PARSE), "worker-a"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
        verify(repository, never()).recordFailure(any(Long.class), any(Long.class), any(), any(), any(), any());
    }

    @Test
    void claimWithoutLeaseCannotReadObject() {
        assertThatThrownBy(() -> service.process(claim(KnowledgeIndexStage.PENDING), "worker-a"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
        verify(documents, never()).parseVersion(22L);
    }

    private KnowledgeIndexJobClaim claim(KnowledgeIndexStage stage) {
        return new KnowledgeIndexJobClaim(11L, "KB-11", 22L, stage, 0,
                LocalDateTime.now().plusSeconds(60));
    }
}
