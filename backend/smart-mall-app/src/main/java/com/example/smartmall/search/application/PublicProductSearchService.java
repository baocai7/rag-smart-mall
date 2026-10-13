package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.PublicProductCard;
import com.example.smartmall.catalog.application.PublicProductCardQueryService;
import com.example.smartmall.search.domain.HybridProductSearchQuery;
import com.example.smartmall.search.domain.ProductSearchHit;
import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.ProductSearchSort;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.search.domain.PublicSearchRateLimiter;
import com.example.smartmall.search.domain.PublicProductSearchTelemetry;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.search.infrastructure.PublicProductSearchProperties;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicProductSearchService {
    private static final Logger log = LoggerFactory.getLogger(PublicProductSearchService.class);
    private final HybridProductSearchService retrieval;
    private final ProductSearchIndexProvisioner contracts;
    private final PublicProductCardQueryService cards;
    private final PublicProductSearchProperties properties;
    private final PublicSearchRateLimiter rateLimiter;
    private final PublicProductSearchTelemetryRecorder telemetry;

    public PublicProductSearchService(HybridProductSearchService retrieval, ProductSearchIndexProvisioner contracts,
            PublicProductCardQueryService cards, PublicProductSearchProperties properties,
            PublicSearchRateLimiter rateLimiter, PublicProductSearchTelemetryRecorder telemetry) {
        this.retrieval = retrieval;
        this.contracts = contracts;
        this.cards = cards;
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.telemetry = telemetry;
    }

    @Transactional(propagation = Propagation.NEVER)
    public PublicProductSearchResult search(PublicProductSearchCriteria criteria, String clientAddress) {
        Validated validated = validate(criteria);
        rateLimiter.checkAllowed(clientAddress);
        long start = System.nanoTime();
        String readAlias = null;
        try {
            var contract = contracts.configuredContract(); // No provisioning/publishing on a public read.
            readAlias = contract.readAlias();
            List<ProductSearchHit> hits;
            List<PublicProductSearchTelemetry.SnapshotItem> snapshot = new ArrayList<>();
            long total;
            boolean exact;
            boolean hasNext;
            String mode;
            String reason = null;
            if (validated.hybrid()) {
                var query = validated.query();
                var hybridQuery = new HybridProductSearchQuery(query.text(), query.categoryId(), null,
                        query.minPrice(), query.maxPrice(), query.onlyInStock(), query.page(), query.pageSize(),
                        query.sort(), query.brandName());
                var result = properties.hybridEnabled() ? retrieval.search(contract, hybridQuery)
                        : retrieval.searchKeywordOnly(contract, hybridQuery);
                hits = result.items().stream().map(hit -> hit.product()).toList();
                total = result.candidateTotal();
                exact = result.totalIsExact();
                hasNext = result.hasNext();
                mode = result.mode().name();
                reason = result.degradation() == null ? null : result.degradation().name();
                for (int i = 0; i < result.items().size(); i++) {
                    var hit = result.items().get(i);
                    snapshot.add(new PublicProductSearchTelemetry.SnapshotItem(hit.product().productId(),
                            (query.page() - 1) * query.pageSize() + i + 1, hit.rrfScore(),
                            PublicProductSearchTelemetry.ScoreType.RRF, mode, hit.product().version()));
                }
            } else {
                var result = retrieval.searchKeywords(contract, validated.query());
                hits = result.items();
                total = result.total();
                exact = result.totalIsExact();
                hasNext = result.hasNext();
                mode = "BM25";
                for (int i = 0; i < hits.size(); i++) {
                    var hit = hits.get(i);
                    snapshot.add(new PublicProductSearchTelemetry.SnapshotItem(hit.productId(),
                            validated.query().offset() + i + 1, hit.score(),
                            PublicProductSearchTelemetry.ScoreType.BM25, mode, hit.version()));
                }
            }
            Map<String, PublicProductCard> indexedCards = cards.findByIds(hits.stream()
                    .map(hit -> Long.parseLong(hit.productId())).toList()).stream()
                    .collect(Collectors.toMap(PublicProductCard::id, Function.identity()));
            List<PublicProductSearchResult.Item> items = new ArrayList<>();
            for (ProductSearchHit hit : hits) {
                var card = indexedCards.get(hit.productId());
                if (card != null) {
                    items.add(new PublicProductSearchResult.Item(card, hit.priceMin(), hit.stockAvailable()));
                }
            }
            boolean stale = items.size() != hits.size();
            var result = new PublicProductSearchResult(items, total, exact && !stale, validated.query().page(),
                    validated.query().pageSize(), hasNext, mode, reason != null, reason, stale);
            telemetry.record(validated.query(), validated.hybrid(), readAlias, result, snapshot, elapsed(start));
            log.info("event=product_search mode={} outcome={} total={} returned={} elapsedMs={}", mode,
                    stale ? "INDEX_STALE" : reason == null ? "SUCCESS" : reason,
                    total, items.size(), (System.nanoTime() - start) / 1_000_000);
            return result;
        } catch (RuntimeException exception) {
            telemetry.record(validated.query(), validated.hybrid(), readAlias, null, List.of(), elapsed(start));
            // Do not log raw query, PII, credentials, upstream exception/cause, vector or storage details.
            log.warn("event=product_search outcome=SEARCH_UNAVAILABLE elapsedMs={}",
                    (System.nanoTime() - start) / 1_000_000);
            throw new ProductSearchUnavailableException();
        }
    }

    private long elapsed(long start) { return (System.nanoTime() - start) / 1_000_000; }

    private Validated validate(PublicProductSearchCriteria criteria) {
        try {
            requireOnSale(criteria.onSaleOnly());
            String mode = criteria.mode() == null || criteria.mode().isBlank()
                    ? properties.hybridEnabled() ? "hybrid" : "bm25"
                    : criteria.mode().trim().toLowerCase(Locale.ROOT);
            if (!mode.equals("bm25") && !mode.equals("hybrid")) {
                throw new IllegalArgumentException("mode must be bm25 or hybrid.");
            }
            var query = new ProductSearchQuery(criteria.q(), criteria.categoryId(), null,
                    price(criteria.minPrice()), price(criteria.maxPrice()), booleanValue(criteria.onlyInStock()),
                    integer(criteria.page(), 1), integer(criteria.size(), 20), List.of(),
                    ProductSearchSort.parse(criteria.sort()), criteria.brand());
            if (mode.equals("hybrid") && (long) query.page() * query.pageSize() > 100) {
                throw new IllegalArgumentException("Hybrid search is limited to its first 100 candidates.");
            }
            return new Validated(query, mode.equals("hybrid"));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, exception.getMessage());
        }
    }

    private BigDecimal price(String value) {
        if (value == null || value.isBlank()) { return null; }
        if (!value.trim().matches("[0-9]{1,10}(\\.[0-9]{1,2})?")) {
            throw new IllegalArgumentException("Prices must be non-negative decimals with at most two fraction digits.");
        }
        return new BigDecimal(value.trim());
    }

    private int integer(String value, int defaultValue) {
        if (value == null || value.isBlank()) { return defaultValue; }
        if (!value.trim().matches("[1-9][0-9]{0,4}")) {
            throw new IllegalArgumentException("page and size must be positive integers within their supported ranges.");
        }
        return Integer.parseInt(value.trim());
    }

    private boolean booleanValue(String value) {
        if (value == null || value.isBlank() || "false".equalsIgnoreCase(value.trim()) || "0".equals(value.trim())) {
            return false;
        }
        if ("true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim())) { return true; }
        throw new IllegalArgumentException("onlyInStock must be true or false.");
    }

    private void requireOnSale(String value) {
        if (value == null || value.isBlank() || "true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim())) {
            return;
        }
        throw new IllegalArgumentException("onSaleOnly can only be true for public search.");
    }

    private record Validated(ProductSearchQuery query, boolean hybrid) { }
}
