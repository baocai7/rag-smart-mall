package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.knowledge.application.KnowledgeSourceQueryService;
import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
import com.example.smartmall.knowledge.domain.KnowledgeSourceQuery;
import com.example.smartmall.knowledge.domain.KnowledgeSourceRepository;
import com.example.smartmall.shared.error.ApiException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class KnowledgeSourceQueryServiceTests {

    @Test
    void appliesDefaultsAndNormalizesStatus() {
        AtomicReference<KnowledgeSourceQuery> captured = new AtomicReference<>();
        KnowledgeSourceQueryService service = new KnowledgeSourceQueryService(query -> {
            captured.set(query);
            return new KnowledgeSourcePage(java.util.List.of(), 0, query.page(), query.size());
        }, id -> null);

        service.list("88010001", " enabled ", null, null);

        assertThat(captured.get()).isEqualTo(new KnowledgeSourceQuery(88010001L, "ENABLED", 1, 20));
    }

    @Test
    void rejectsInvalidFilterAndPagingValues() {
        KnowledgeSourceQueryService service = new KnowledgeSourceQueryService(emptyRepository(), id -> null);

        assertThatThrownBy(() -> service.list("not-a-number", null, null, null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("productId");
        assertThatThrownBy(() -> service.list(null, "ACTIVE", null, null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("status");
        assertThatThrownBy(() -> service.list(null, null, "0", null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("page");
        assertThatThrownBy(() -> service.list(null, null, null, "101"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("size");
    }

    private KnowledgeSourceRepository emptyRepository() {
        return query -> new KnowledgeSourcePage(java.util.List.of(), 0, query.page(), query.size());
    }
}
