package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.knowledge.api.*;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.test.KnowledgeFailureFixtures;
import com.example.smartmall.test.KnowledgeFailureFixtures.Failure;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class KnowledgeFailureResponseTests {
    static Stream<Failure> known(){return KnowledgeFailureFixtures.known().stream();}
    static Stream<Failure> unknown(){return KnowledgeFailureFixtures.unknown().stream();}
    @ParameterizedTest(name="documented-failure[{index}]") @MethodSource("known")
    void documentedVersionAndJobFailuresUseSameFixedVocabulary(Failure expected){assertFailure(expected);}
    @ParameterizedTest(name="unknown-failure[{index}]") @MethodSource("unknown")
    void unknownHistoricalCodeCannotEscapeThroughEitherResponse(Failure expected){assertFailure(expected);}
    @Test void orphanDiagnosticWithoutCodeIsSuppressedOnBothResponses(){assertFailure(new Failure(null,null,null));}
    @Test void oversizedStoredCodeIsNeverTruncatedIntoRecognizedPrefix(){assertFailure(new Failure("DOCUMENT_PARSE_FAILED"+"x".repeat(4000),"KNOWLEDGE_INDEX_FAILED","Knowledge indexing could not be completed."));}
    @Test void metadataAndPaginationRemainIntactWhenDiagnosticsAreRedacted()throws Exception {
        var now=LocalDateTime.of(2026,10,29,6,0);var summary=version("KNOWLEDGE_FILE_MISMATCH",now);
        var page=KnowledgeVersionPageResponse.from(new KnowledgeVersionPage(java.util.List.of(summary),19,2,5));var value=page.items().getFirst();
        assertThat(page.total()).isEqualTo(19);assertThat(page.page()).isEqualTo(2);assertThat(page.size()).isEqualTo(5);
        assertThat(value.id()).isEqualTo("11");assertThat(value.sourceId()).isEqualTo("12");assertThat(value.versionNo()).isEqualTo(3);
        assertThat(value.contentHash()).isEqualTo("ab".repeat(32));assertThat(value.status()).isEqualTo("FAILED");assertThat(value.parserVersion()).isEqualTo("tika-v1");
        assertThat(value.pageCount()).isEqualTo(4);assertThat(value.charCount()).isEqualTo(100);assertThat(value.chunkCount()).isEqualTo(5);
        assertThat(value.publishedAt()).isEqualTo(now);assertThat(value.createdAt()).isEqualTo(now);assertThat(value.updatedAt()).isEqualTo(now);
        String json=new ObjectMapper().findAndRegisterModules().writeValueAsString(page);
        assertThat(json).contains("\"errorCode\":\"KNOWLEDGE_FILE_MISMATCH\"").doesNotContain(KnowledgeFailureFixtures.DIAGNOSTIC,"synthetic-private","synthetic-secret");
        assertThat(summary.errorMessage()).isEqualTo(KnowledgeFailureFixtures.DIAGNOSTIC);
    }
    void assertFailure(Failure expected){
        var version=KnowledgeVersionResponse.from(version(expected.storedCode(),null));
        var job=KnowledgeIndexJobResponse.from(new KnowledgeIndexJobSummary(21,"KB-FAILURE",11,"PARSE","FAILED",25,1,3,expected.storedCode(),KnowledgeFailureFixtures.DIAGNOSTIC,null,null,null,null));
        assertThat(version.errorCode()).isEqualTo(expected.publicCode());assertThat(version.errorMessage()).isEqualTo(expected.publicMessage());
        assertThat(job.errorCode()).isEqualTo(expected.publicCode());assertThat(job.errorMessage()).isEqualTo(expected.publicMessage());
    }
    KnowledgeVersionSummary version(String code,LocalDateTime now){return new KnowledgeVersionSummary(11,12,3,"ab".repeat(32),"FAILED","tika-v1",4,100,5,code,KnowledgeFailureFixtures.DIAGNOSTIC,now,now,now);}
}
