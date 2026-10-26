package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.GuideProductCard;
import com.example.smartmall.catalog.application.PublicProductCardQueryService;
import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.search.domain.GuideCandidateCriteria;
import com.example.smartmall.search.domain.GuideVectorCandidateStore;
import com.example.smartmall.search.domain.ProductSearchHit;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import com.example.smartmall.search.infrastructure.ProductSearchExecutionProperties;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Day53 application boundary; no model extraction, conversation mutation or generated recommendation. */
@Service
public class GuideCandidateService {
    private final EmbeddingClient embedding;
    private final GuideVectorCandidateStore store;
    private final ProductSearchIndexProvisioner indexes;
    private final PublicProductCardQueryService cards;
    private final ExecutorService executor;
    private final ProductSearchExecutionProperties properties;

    public GuideCandidateService(EmbeddingClient embedding, GuideVectorCandidateStore store,
            ProductSearchIndexProvisioner indexes, PublicProductCardQueryService cards,
            @Qualifier("productSearchExecutor") ExecutorService executor, ProductSearchExecutionProperties properties) {
        this.embedding=embedding; this.store=store; this.indexes=indexes; this.cards=cards;
        this.executor=executor; this.properties=properties;
    }

    @Transactional(propagation = Propagation.NEVER)
    public Result find(GuideCandidateRequest input) {
        final GuideCandidateCriteria criteria;
        try { criteria=new GuideCandidateCriteria(input.text(),input.categoryId(),input.budgetMin(),input.budgetMax(),
                input.scenario(),input.specs(),input.excludeBrands(),input.onlyInStock()); }
        catch (IllegalArgumentException ex) { throw new com.example.smartmall.shared.error.ApiException(
                com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED,"Invalid guide candidate conditions."); }
        try { return find(criteria); }
        catch (RuntimeException ex) { throw new com.example.smartmall.shared.error.ApiException(
                com.example.smartmall.shared.error.ErrorCode.DEPENDENCY_UNAVAILABLE,"Guide candidates are temporarily unavailable."); }
    }

    @Transactional(propagation = Propagation.NEVER)
    public Result find(GuideCandidateCriteria criteria) {
        Future<List<ProductSearchHit>> task = null;
        try {
            var contract = indexes.configuredContract();
            contract.requireProvisionable();
            var context = MDC.getCopyOfContextMap();
            task = executor.submit(() -> {
                var previous = MDC.getCopyOfContextMap();
                try {
                    if (context == null) MDC.clear(); else MDC.setContextMap(context);
                    var batch = embedding.embed(List.of(criteria.embeddingText()));
                    if (batch == null || batch.size()!=1 || batch.getFirst()==null || batch.getFirst().index()!=0
                            || batch.getFirst().values().size()!=contract.embeddingDimensions()) {
                        throw new ProductSearchUnavailableException();
                    }
                    return store.search(contract, criteria, batch.getFirst().values());
                } finally {
                    if (previous == null) MDC.clear(); else MDC.setContextMap(previous);
                }
            });
            var hits = task.get(properties.timeout().toNanos(), TimeUnit.NANOSECONDS);
            if (hits == null || hits.size()>100 || hits.stream().anyMatch(h -> h==null)
                    || new HashSet<>(hits.stream().map(ProductSearchHit::productId).toList()).size()!=hits.size()) {
                throw new ProductSearchUnavailableException();
            }
            var eligible = cards.findGuideEligible(hits.stream().map(h -> Long.parseLong(h.productId())).toList(),
                    criteria.categoryId(), criteria.budgetMin(), criteria.budgetMax(), criteria.specs(),
                    criteria.excludeBrands(), criteria.onlyInStock()).stream()
                    .collect(Collectors.toMap(card -> card.product().id(), Function.identity()));
            List<GuideProductCard> candidates = new ArrayList<>();
            for (var hit : hits) {
                var card = eligible.get(hit.productId());
                if (card != null) candidates.add(card);
            }
            return new Result(List.copyOf(candidates), candidates.size(), candidates.size()!=hits.size(),
                    hits.size()==100, candidates.isEmpty() ? "NO_CANDIDATES_IN_WINDOW"
                            : candidates.size()>20 ? "NEEDS_NARROWING" : "CANDIDATES");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ProductSearchUnavailableException();
        } catch (ExecutionException | TimeoutException | RuntimeException ex) {
            // Missing/failed dependencies are never a successful empty candidate set or a SQL search fallback.
            throw new ProductSearchUnavailableException();
        } finally {
            if (task != null) task.cancel(true);
        }
    }

    /** candidateCount is the revalidated top-100 window size, never an exact whole-catalog count. */
    public record Result(List<GuideProductCard> candidates, int candidateCount, boolean indexStale,
            boolean windowFull, String outcome) { }
}
