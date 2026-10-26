package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.shared.error.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Ordinary BM25 fallback: no model, no relaxed constraints and no whole-catalog SQL search. */
@Service
public class GuideOrdinarySearchService {
    private final ProductSearchStore store;
    private final ProductSearchIndexProvisioner indexes;
    private final PublicProductCardQueryService cards;
    private final GuideCatalogConfirmationService catalog;
    private final ExecutorService executor;
    private final ProductSearchExecutionProperties properties;
    public GuideOrdinarySearchService(ProductSearchStore store,ProductSearchIndexProvisioner indexes,
            PublicProductCardQueryService cards,GuideCatalogConfirmationService catalog,
            @Qualifier("productSearchExecutor") ExecutorService executor,ProductSearchExecutionProperties properties){
        this.store=store;this.indexes=indexes;this.cards=cards;this.catalog=catalog;this.executor=executor;this.properties=properties;
    }
    @Transactional(propagation=Propagation.NEVER)
    public Result search(GuideCandidateRequest input){
        final GuideCandidateCriteria criteria;
        try{criteria=new GuideCandidateCriteria(input.text(),input.categoryId(),input.budgetMin(),input.budgetMax(),input.scenario(),input.specs(),input.excludeBrands(),input.onlyInStock());}
        catch(RuntimeException ex){throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid guide search conditions.");}
        long started=System.nanoTime();Future<ProductSearchPage> task=null;
        try{
            if(catalog.fingerprint(criteria.categoryId(),criteria.specs(),criteria.excludeBrands()).isEmpty())
                throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide catalog changed; review the current preferences.");
            var contract=indexes.configuredContract();contract.requireProvisionable();
            // Index aggregate price/stock cannot establish same-SKU eligibility. Revalidate all those facts in MySQL.
            var query=new ProductSearchQuery(criteria.text(),criteria.categoryId(),null,null,null,false,1,100,List.of());
            var context=MDC.getCopyOfContextMap();
            task=executor.submit(()->{
                var previous=MDC.getCopyOfContextMap();
                try{if(context==null)MDC.clear();else MDC.setContextMap(context);return store.search(contract,query);}
                finally{if(previous==null)MDC.clear();else MDC.setContextMap(previous);}
            });
            var page=task.get(properties.timeout().toNanos(),TimeUnit.NANOSECONDS);
            if(page==null || page.page()!=1 || page.pageSize()!=100 || !page.totalIsExact() || page.items().size()>100
                    || page.total()<page.items().size() || page.items().stream().anyMatch(Objects::isNull)
                    || page.items().stream().map(ProductSearchHit::productId).distinct().count()!=page.items().size())throw new ProductSearchUnavailableException();
            var hits=page.items();
            var eligible=cards.findGuideEligible(hits.stream().map(h->Long.parseLong(h.productId())).toList(),criteria.categoryId(),criteria.budgetMin(),criteria.budgetMax(),
                    criteria.specs(),criteria.excludeBrands(),criteria.onlyInStock()).stream().collect(Collectors.toMap(c->c.product().id(),Function.identity()));
            var ordered=hits.stream().map(h->eligible.get(h.productId())).filter(Objects::nonNull).toList();
            return new Result(ordered.subList(0,Math.min(10,ordered.size())),ordered.size(),ordered.size()!=hits.size(),
                    hits.size()==100 || page.hasNext(),millis(started));
        }catch(ApiException ex){if(ex.errorCode()==ErrorCode.STATE_CONFLICT)throw ex;throw unavailable();}
        catch(InterruptedException ex){Thread.currentThread().interrupt();throw new CancellationException("Guide ordinary search cancelled.");}
        catch(ExecutionException | TimeoutException | RuntimeException ex){throw unavailable();}
        finally{if(task!=null)task.cancel(true);}
    }
    private static ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Guide ordinary search is temporarily unavailable.");}
    private static int millis(long started){return (int)Math.min(Integer.MAX_VALUE,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started));}
    public record Result(List<GuideProductCard> products,int candidateCount,boolean filtered,boolean windowFull,int durationMs){
        public Result{products=List.copyOf(products);}
    }
}
