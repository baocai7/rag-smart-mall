package com.example.smartmall.rag.application;

import com.example.smartmall.catalog.application.*;
import com.example.smartmall.rag.domain.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Server merges quoted current-message additions/updates, then revalidates the entire prospective state. */
@Service
public class GuideSlotIncrementalMappingService {
    private final GuideSlotExtractionService extraction;
    private final GuideSlotSafetyPolicy safety;
    private final GuideCatalogMappingService catalog;
    private final GuideCatalogConfirmationService confirmation;
    private final GuideExplicitSlotEditService edits;
    public GuideSlotIncrementalMappingService(GuideSlotExtractionService extraction,GuideSlotSafetyPolicy safety,
            GuideCatalogMappingService catalog,GuideCatalogConfirmationService confirmation,GuideExplicitSlotEditService edits){
        this.extraction=extraction;this.safety=safety;this.catalog=catalog;this.confirmation=confirmation;this.edits=edits;
    }
    @Transactional(propagation=Propagation.NEVER)
    public GuideSlotMappingService.Result propose(String message,GuideSlots confirmed){
        Objects.requireNonNull(confirmed,"Confirmed slots are required.");
        var edited=edits.propose(message,confirmed);if(edited!=null)return edited;
        var extracted=extraction.extract(message);
        if(!"PROPOSED".equals(extracted.outcome()))return fallback(extracted.reason(),extracted);
        var delta=extracted.proposal();
        if(safety.requiresIncrementalClarification(message.strip(),delta))return fallback("SEMANTIC_REVIEW_REQUIRED",extracted);
        try{
            var mapped=catalog.resolveIncrement(confirmed.categoryId(),delta.category()==null?null:delta.category().value(),
                    delta.specs().stream().map(s->new GuideCatalogMappingService.Spec(s.name(),s.value())).toList(),
                    delta.excludeBrands().stream().map(GuideSlotProposal.Term::value).toList());
            if(!"MAPPED".equals(mapped.outcome()))return fallback(mapped.reason(),extracted);
            var specs=new LinkedHashMap<>(confirmed.specs());specs.putAll(mapped.specs());
            var brands=new LinkedHashSet<>(confirmed.excludeBrands());brands.addAll(mapped.excludeBrands());
            var budget=delta.budget();
            GuideSlots merged;
            try{
                merged=new GuideSlots(mapped.categoryId(),budget==null || budget.min()==null?confirmed.budgetMin():budget.min(),
                        budget==null || budget.max()==null?confirmed.budgetMax():budget.max(),
                        delta.scenario()==null?confirmed.scenario():delta.scenario().value(),specs,List.copyOf(brands),confirmed.onlyInStock());
            }catch(IllegalArgumentException ex){return fallback("MERGED_SLOTS_INVALID",extracted);}
            // Category changes never silently erase old specifications; the entire inherited set must still be valid.
            if(confirmation.fingerprint(merged.categoryId(),merged.specs(),merged.excludeBrands()).isEmpty())return fallback("MERGED_CATALOG_REVIEW_REQUIRED",extracted);
            if(same(confirmed,merged))return fallback("NO_SLOT_CHANGES",extracted);
            return new GuideSlotMappingService.Result("REVIEW_REQUIRED",null,merged,true,extracted.promptVersionId(),extracted.promptVersion());
        }catch(RuntimeException ex){return fallback("CATALOG_UNAVAILABLE",extracted);}
    }
    private boolean same(GuideSlots a,GuideSlots b){return Objects.equals(a.categoryId(),b.categoryId()) && money(a.budgetMin(),b.budgetMin()) && money(a.budgetMax(),b.budgetMax())
            && Objects.equals(a.scenario(),b.scenario()) && a.specs().equals(b.specs()) && a.excludeBrands().equals(b.excludeBrands()) && a.onlyInStock()==b.onlyInStock();}
    private boolean money(BigDecimal a,BigDecimal b){return a==null?b==null:b!=null && a.compareTo(b)==0;}
    private GuideSlotMappingService.Result fallback(String reason,GuideSlotExtractionService.Result extracted){return new GuideSlotMappingService.Result("SEARCH_FALLBACK",reason,null,false,extracted.promptVersionId(),extracted.promptVersion());}
}
