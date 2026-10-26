package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
import com.example.smartmall.catalog.application.GuideCatalogMappingService;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.shared.error.RateLimitException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GuideSlotMappingServiceTests {
    final GuideSlotExtractionService extraction = mock(GuideSlotExtractionService.class);
    final GuideCatalogMappingService catalog = mock(GuideCatalogMappingService.class);
    final GuideSlotMappingService service = new GuideSlotMappingService(extraction, new GuideSlotSafetyPolicy(), catalog);
    GuideSlotExtractionService.Result proposed() { return new GuideSlotExtractionService.Result("PROPOSED", null,
            new GuideSlotProposalParser(new ObjectMapper()).parse(VALID, MESSAGE), 8L, 2, "GUIDE_SLOT_PROPOSAL_V1"); }
    @Test void successfulMappingIsAlwaysConfirmationOnlyWithPromptIdentity() {
        when(extraction.extract(MESSAGE)).thenReturn(proposed());
        when(catalog.resolve("耳机", List.of(new GuideCatalogMappingService.Spec("颜色", "黑色")), List.of("品牌A")))
                .thenReturn(new GuideCatalogMappingService.Result("MAPPED", null, "7", Map.of("color", "黑色"), List.of("品牌A")));
        var result = service.propose(MESSAGE);
        assertThat(result.outcome()).isEqualTo("REVIEW_REQUIRED"); assertThat(result.requiresConfirmation()).isTrue();
        assertThat(result.proposedSlots().categoryId()).isEqualTo("7"); assertThat(result.proposedSlots().budgetMax()).isEqualByComparingTo("120");
        assertThat(result.promptVersionId()).isEqualTo(8L); assertThat(result.promptVersion()).isEqualTo(2);
    }
    @Test void extractionFallbackAndNegationBlockCatalogCalls() {
        when(extraction.extract(MESSAGE)).thenReturn(new GuideSlotExtractionService.Result("SEARCH_FALLBACK", "INVALID_OUTPUT", null, 8L, 2, "GUIDE_SLOT_PROPOSAL_V1"));
        assertThat(service.propose(MESSAGE).reason()).isEqualTo("INVALID_OUTPUT");
        when(extraction.extract("不要耳机")).thenReturn(proposed());
        assertThat(service.propose("不要耳机").reason()).isEqualTo("SEMANTIC_REVIEW_REQUIRED"); verifyNoInteractions(catalog);
    }
    @Test void catalogRejectionAndOutageNeverBecomePartialSlots() {
        when(extraction.extract(MESSAGE)).thenReturn(proposed());
        when(catalog.resolve(any(), anyList(), anyList())).thenReturn(new GuideCatalogMappingService.Result("REJECTED", "UNKNOWN_SPEC", null, Map.of(), List.of()));
        var rejected = service.propose(MESSAGE); assertThat(rejected.reason()).isEqualTo("UNKNOWN_SPEC"); assertThat(rejected.proposedSlots()).isNull();
        when(catalog.resolve(any(), anyList(), anyList())).thenThrow(new IllegalStateException("synthetic private failure"));
        assertThat(service.propose(MESSAGE).reason()).isEqualTo("CATALOG_UNAVAILABLE");
    }
    @Test void dailyLimitRemainsAnErrorRatherThanSearchFallback() {
        var failure = mock(RateLimitException.class); when(extraction.extract(MESSAGE)).thenThrow(failure);
        assertThatThrownBy(() -> service.propose(MESSAGE)).isSameAs(failure); verifyNoInteractions(catalog);
    }
}
