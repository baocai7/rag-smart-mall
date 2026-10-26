package com.example.smartmall.rag.application;

import com.example.smartmall.catalog.application.GuideCatalogConfirmationService;
import com.example.smartmall.catalog.application.GuideProductCard;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.search.application.GuideCandidateRequest;
import com.example.smartmall.search.application.GuideCandidateService;
import com.example.smartmall.shared.error.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Confirmed slots and the revalidated candidate window determine the next bounded action. */
@Service
public class GuideTurnPlanningService {
    private final GuideCandidateService candidates;
    private final GuideCatalogConfirmationService catalog;
    private final GuideStateProperties properties;
    public GuideTurnPlanningService(GuideCandidateService candidates,GuideCatalogConfirmationService catalog,GuideStateProperties properties) {
        this.candidates=candidates;this.catalog=catalog;this.properties=properties;
    }
    @Transactional(propagation=Propagation.NEVER)
    public Plan plan(String message,GuideStateSnapshot state) {
        if (state==null || !state.initialized() || state.guideRound()<1) throw new IllegalArgumentException("An admitted guide state is required.");
        var slots=state.guideSlots();var missing=new ArrayList<GuideQuestionTopic>();
        if(slots.categoryId()==null) missing.add(GuideQuestionTopic.CATEGORY);
        if(slots.budgetMin()==null && slots.budgetMax()==null) missing.add(GuideQuestionTopic.BUDGET);
        if(slots.scenario()==null) missing.add(GuideQuestionTopic.SCENARIO);
        if(slots.categoryId()==null) return askOrStop(state,missing,0,false,false,false,"MISSING_CATEGORY");
        try {
            if(catalog.fingerprint(slots.categoryId(),slots.specs(),slots.excludeBrands()).isEmpty())
                throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide catalog changed; review the current preferences.");
        } catch(ApiException ex){throw ex;} catch(RuntimeException ex){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Guide catalog is temporarily unavailable.");}
        if(message==null || message.isBlank() || message.strip().length()>200)
            return stop(0,false,false,false,"UNSUPPORTED_QUERY_LENGTH");
        var result=candidates.find(new GuideCandidateRequest(message.strip(),slots.categoryId(),slots.budgetMin(),slots.budgetMax(),
                slots.scenario(),slots.specs(),slots.excludeBrands(),slots.onlyInStock()));
        if(result.candidateCount()==0) return askOrStop(state,List.of(GuideQuestionTopic.CONSTRAINTS),0,true,result.indexStale(),result.windowFull(),"NO_CANDIDATES_IN_WINDOW");
        if(!missing.isEmpty()) return askOrStop(state,missing,result.candidateCount(),true,result.indexStale(),result.windowFull(),"MISSING_PREFERENCES");
        if(result.candidateCount()>20 || result.windowFull()) return askOrStop(state,List.of(GuideQuestionTopic.BUDGET,GuideQuestionTopic.SPECS),
                result.candidateCount(),true,result.indexStale(),result.windowFull(),"NEEDS_NARROWING");
        return new Plan("CANDIDATES","SUFFICIENT_WINDOW",result.candidateCount(),true,result.indexStale(),result.windowFull(),List.of(),
                List.copyOf(result.candidates().subList(0,Math.min(3,result.candidates().size()))));
    }
    private Plan askOrStop(GuideStateSnapshot state,List<GuideQuestionTopic> topics,int count,boolean queried,boolean stale,boolean full,String reason) {
        if(state.guideRound()>=properties.maxRounds()) return stop(count,queried,stale,full,"ROUND_LIMIT");
        return new Plan("CLARIFY",reason,count,queried,stale,full,List.copyOf(topics),List.of());
    }
    private Plan stop(int count,boolean queried,boolean stale,boolean full,String reason) {
        return new Plan("SEARCH_FALLBACK",reason,count,queried,stale,full,List.of(),List.of());
    }
    public record Plan(String outcome,String reason,int candidateCount,boolean queryPerformed,boolean indexStale,boolean windowFull,
            List<GuideQuestionTopic> allowedTopics,List<GuideProductCard> products) { }
}
