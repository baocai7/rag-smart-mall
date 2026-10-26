package com.example.smartmall.rag.application;

import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.shared.error.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Converts ordinary search facts into a bounded public/historical fallback; failure is never an empty success. */
@Service
public class GuideSearchFallbackService {
    private final GuideOrdinarySearchService search;
    public GuideSearchFallbackService(GuideOrdinarySearchService search){this.search=search;}
    @Transactional(propagation=Propagation.NEVER)
    public GuidePlanSnapshot.OrdinarySearch execute(ChatStreamRequest request,GuideStateSnapshot state,Runnable checkCurrent){
        checkCurrent.run();
        if(request.productId()!=null || request.constraints()!=null)return result("NOT_EXECUTED","UNSUPPORTED_REQUEST_SCOPE");
        if(request.message()==null || request.message().isBlank() || request.message().strip().length()>200)
            return result("NOT_EXECUTED","UNSUPPORTED_QUERY_LENGTH");
        try{
            var slots=state.guideSlots();
            var found=search.search(new GuideCandidateRequest(request.message().strip(),slots.categoryId(),slots.budgetMin(),slots.budgetMax(),slots.scenario(),
                    slots.specs(),slots.excludeBrands(),slots.onlyInStock()));
            checkCurrent.run();
            var products=found.products().stream().map(c->{var p=c.product();return new GuidePlanSnapshot.Product(new GuidePlanSnapshot.Card(p.id(),p.title(),p.brand(),p.cover(),p.categoryId(),p.categoryName(),p.subtitle(),p.defaultSkuId()),c.matchingPrice());}).toList();
            return new GuidePlanSnapshot.OrdinarySearch("EXECUTED",found.candidateCount()==0?"NO_CANDIDATES_IN_WINDOW":"RESULTS",found.candidateCount(),
                    "REVALIDATED_BM25_TOP_100_WINDOW",found.filtered(),found.windowFull(),products,found.durationMs());
        }catch(CancellationException ex){throw ex;}
        catch(ApiException ex){if(ex.errorCode()==ErrorCode.STATE_CONFLICT)throw ex;return result("UNAVAILABLE","DEPENDENCY_UNAVAILABLE");}
        catch(RuntimeException ex){return result("UNAVAILABLE","DEPENDENCY_UNAVAILABLE");}
    }
    private static GuidePlanSnapshot.OrdinarySearch result(String state,String reason){return new GuidePlanSnapshot.OrdinarySearch(state,reason,0,"REVALIDATED_BM25_TOP_100_WINDOW",false,false,List.of(),0);}
}
