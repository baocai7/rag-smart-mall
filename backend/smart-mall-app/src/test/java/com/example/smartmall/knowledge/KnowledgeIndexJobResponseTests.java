package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import com.example.smartmall.knowledge.api.KnowledgeIndexJobResponse;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
import org.junit.jupiter.api.Test;

class KnowledgeIndexJobResponseTests {
    @Test void knownFailureUsesFixedPublicMessage() {
        var value = response("DOCUMENT_PARSE_FAILED");
        assertThat(value.errorCode()).isEqualTo("DOCUMENT_PARSE_FAILED");
        assertThat(value.errorMessage()).isEqualTo("Knowledge document could not be parsed.");
    }
    @Test void unknownStoredCodeAndMessageAreNotExposed() {
        var value = response("INTERNAL_PROVIDER_DETAIL");
        assertThat(value.errorCode()).isEqualTo("KNOWLEDGE_INDEX_FAILED");
        assertThat(value.errorMessage()).isEqualTo("Knowledge indexing could not be completed.");
    }
    @Test void orphanMessageWithoutCodeIsSuppressed() {
        var value = response(null);
        assertThat(value.errorCode()).isNull();
        assertThat(value.errorMessage()).isNull();
    }
    private KnowledgeIndexJobResponse response(String code) {
        return KnowledgeIndexJobResponse.from(new KnowledgeIndexJobSummary(1,"KB-TEST",2,"PARSE","FAILED",
                10,1,3,code,"private SQL and upstream credential detail",null,null,null,null));
    }
}
