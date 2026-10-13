package com.example.smartmall.search.application;

import com.example.smartmall.auth.application.SearchQueryFingerprintService;
import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.PublicProductSearchTelemetry;
import com.example.smartmall.search.domain.PublicProductSearchTelemetry.Outcome;
import com.example.smartmall.search.domain.PublicProductSearchTelemetryRepository;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Only fingerprinted input and a bounded displayed-page snapshot cross the persistence boundary. */
@Service
public class PublicProductSearchTelemetryRecorder {
    private static final Logger log = LoggerFactory.getLogger(PublicProductSearchTelemetryRecorder.class);
    private final PublicProductSearchTelemetryRepository repository;
    private final SearchQueryFingerprintService fingerprints;
    private final TraceIdGenerator traceIds;

    public PublicProductSearchTelemetryRecorder(PublicProductSearchTelemetryRepository repository,
            SearchQueryFingerprintService fingerprints, TraceIdGenerator traceIds) {
        this.repository = repository;
        this.fingerprints = fingerprints;
        this.traceIds = traceIds;
    }

    public void record(ProductSearchQuery query, boolean requestedHybrid, String readAlias,
            PublicProductSearchResult result, List<PublicProductSearchTelemetry.SnapshotItem> candidates,
            long elapsedMillis) {
        try {
            Set<String> displayed = result == null ? Set.of() : result.items().stream()
                    .map(item -> item.card().id()).collect(Collectors.toSet());
            List<PublicProductSearchTelemetry.SnapshotItem> snapshot = candidates.stream()
                    .filter(item -> displayed.contains(item.productId())).limit(20).toList();
            Outcome outcome = result == null ? Outcome.SEARCH_UNAVAILABLE
                    : result.indexStale() ? Outcome.INDEX_STALE : result.degraded() ? Outcome.DEGRADED
                    : result.items().isEmpty() ? Outcome.NO_RESULTS : Outcome.SUCCESS;
            var filters = new PublicProductSearchTelemetry.Filters(query.categoryId(),
                    fingerprints.brand(query.brandName()), query.minPrice(), query.maxPrice(),
                    query.onlyInStock(), query.sort(), query.page(), query.pageSize(), requestedHybrid);
            String traceId = TraceContext.currentTraceId()
                    .filter(value -> value.matches("[0-9A-HJKMNP-TV-Z]{26}")).orElseGet(traceIds::next);
            repository.append(new PublicProductSearchTelemetry(fingerprints.query(query.text()), filters, snapshot,
                    outcome, result == null ? 0 : result.total(), result == null ? 0 : result.items().size(),
                    result != null && result.totalIsExact(), result != null && result.indexStale(),
                    result == null ? null : result.mode(), result == null ? null : result.degradationReason(), readAlias,
                    (int) Math.min(Integer.MAX_VALUE, Math.max(0, elapsedMillis)), traceId));
        } catch (RuntimeException exception) {
            // No exception/cause: driver messages can contain bound values or credentials.
            log.warn("event=product_search_telemetry outcome=WRITE_FAILED");
        }
    }
}
