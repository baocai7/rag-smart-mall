package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.SearchQueryFingerprintService;
import com.example.smartmall.catalog.application.PublicProductCard;
import com.example.smartmall.search.application.PublicProductSearchResult;
import com.example.smartmall.search.application.PublicProductSearchTelemetryRecorder;
import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.PublicProductSearchTelemetry;
import com.example.smartmall.search.domain.PublicProductSearchTelemetry.Outcome;
import com.example.smartmall.search.domain.PublicProductSearchTelemetry.ScoreType;
import com.example.smartmall.search.domain.PublicProductSearchTelemetry.SnapshotItem;
import com.example.smartmall.search.domain.PublicProductSearchTelemetryRepository;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PublicProductSearchTelemetryRecorderTests {
    private final PublicProductSearchTelemetryRepository repository = mock(PublicProductSearchTelemetryRepository.class);
    private final SearchQueryFingerprintService fingerprints = mock(SearchQueryFingerprintService.class);
    private final PublicProductSearchTelemetryRecorder recorder = new PublicProductSearchTelemetryRecorder(
            repository, fingerprints, new TraceIdGenerator());
    private final ProductSearchQuery query = new ProductSearchQuery("邮箱 me@example.com 地址某小区",
            null, null, null, null, false, 2, 20, List.of());

    @Test
    void storesOnlyFingerprintsAndTop20DisplayedHitsWithOriginalGlobalRanks() {
        when(fingerprints.query(query.text())).thenReturn("hmac:v1:" + "a".repeat(64));
        var items = new ArrayList<PublicProductSearchResult.Item>();
        var candidates = new ArrayList<SnapshotItem>();
        for (int i = 1; i <= 21; i++) {
            String id = Integer.toString(i);
            candidates.add(new SnapshotItem(id, 20 + i, 1, ScoreType.BM25, "BM25", 1));
            items.add(new PublicProductSearchResult.Item(new PublicProductCard(id, "标题", "", "", "7", "分类", "", null),
                    BigDecimal.ONE, true));
        }
        candidates.add(new SnapshotItem("999", 42, 1, ScoreType.BM25, "BM25", 1));
        var result = new PublicProductSearchResult(items, 100, false, 2, 20, true, "BM25", false, null, true);
        recorder.record(query, false, "test_product_read", result, candidates, Long.MAX_VALUE);
        var record = captured();
        assertThat(record.queryFingerprint()).isEqualTo("hmac:v1:" + "a".repeat(64));
        assertThat(record.toString()).doesNotContain("me@example.com", "某小区");
        assertThat(record.snapshot()).hasSize(20);
        assertThat(record.snapshot().getFirst().rank()).isEqualTo(21);
        assertThat(record.snapshot()).noneMatch(item -> item.productId().equals("999"));
        assertThat(record.outcome()).isEqualTo(Outcome.INDEX_STALE);
        assertThat(record.latencyMs()).isEqualTo(Integer.MAX_VALUE);
        assertThat(record.traceId()).matches("[0-9A-HJKMNP-TV-Z]{26}");
    }

    @Test
    void legalEmptyResultsAndDependencyFailureHaveDifferentOutcomes() {
        when(fingerprints.query(query.text())).thenReturn("hmac:v1:" + "a".repeat(64));
        var empty = new PublicProductSearchResult(List.of(), 0, true, 2, 20, false, "BM25", false, null, false);
        recorder.record(query, false, "test_product_read", empty, List.of(), 10);
        assertThat(captured().outcome()).isEqualTo(Outcome.NO_RESULTS);
        org.mockito.Mockito.clearInvocations(repository);
        recorder.record(query, false, "test_product_read", null, List.of(), 10);
        var failed = captured();
        assertThat(failed.outcome()).isEqualTo(Outcome.SEARCH_UNAVAILABLE);
        assertThat(failed.totalIsExact()).isFalse();
        assertThat(failed.snapshot()).isEmpty();
    }

    @Test
    void persistenceFailureDoesNotEscapeTheSearchRecorder() {
        when(fingerprints.query(query.text())).thenReturn("hmac:v1:" + "a".repeat(64));
        doThrow(new IllegalStateException("database write failure")).when(repository).append(any());
        assertThatCode(() -> recorder.record(query, false, null, null, List.of(), 10)).doesNotThrowAnyException();
    }

    private PublicProductSearchTelemetry captured() {
        var captor = ArgumentCaptor.forClass(PublicProductSearchTelemetry.class);
        verify(repository).append(captor.capture());
        return captor.getValue();
    }
}
