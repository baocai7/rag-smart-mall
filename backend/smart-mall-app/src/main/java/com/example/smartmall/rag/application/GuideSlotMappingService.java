package com.example.smartmall.rag.application;

import com.example.smartmall.catalog.application.GuideCatalogMappingService;
import com.example.smartmall.rag.domain.GuideSlots;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Model proposal -> conservative review gate -> current catalog preview; no state/message/search writes. */
@Service
public class GuideSlotMappingService {
    private final GuideSlotExtractionService extraction;
    private final GuideSlotSafetyPolicy safety;
    private final GuideCatalogMappingService catalog;
    public GuideSlotMappingService(GuideSlotExtractionService extraction, GuideSlotSafetyPolicy safety, GuideCatalogMappingService catalog) {
        this.extraction = extraction; this.safety = safety; this.catalog = catalog;
    }

    @Transactional(propagation = Propagation.NEVER)
    public Result propose(String message) {
        var extracted = extraction.extract(message);
        if (!"PROPOSED".equals(extracted.outcome())) return fallback(extracted.reason(), extracted);
        var proposal = extracted.proposal();
        if (safety.requiresClarification(message.strip(), proposal)) return fallback("SEMANTIC_REVIEW_REQUIRED", extracted);
        GuideCatalogMappingService.Result mapped;
        try {
            mapped = catalog.resolve(proposal.category() == null ? null : proposal.category().value(),
                    proposal.specs().stream().map(s -> new GuideCatalogMappingService.Spec(s.name(), s.value())).toList(),
                    proposal.excludeBrands().stream().map(b -> b.value()).toList());
        } catch (RuntimeException ex) { return fallback("CATALOG_UNAVAILABLE", extracted); }
        if (!"MAPPED".equals(mapped.outcome())) return fallback(mapped.reason(), extracted);
        var budget = proposal.budget();
        var slots = new GuideSlots(mapped.categoryId(), budget == null ? null : budget.min(), budget == null ? null : budget.max(),
                proposal.scenario() == null ? null : proposal.scenario().value(), mapped.specs(), mapped.excludeBrands(), false);
        // Even successful exact mapping cannot establish semantic completeness or resolve all negation.
        return new Result("REVIEW_REQUIRED", null, slots, true, extracted.promptVersionId(), extracted.promptVersion());
    }

    private Result fallback(String reason, GuideSlotExtractionService.Result extracted) {
        return new Result("SEARCH_FALLBACK", reason, null, false, extracted.promptVersionId(), extracted.promptVersion());
    }
    public record Result(String outcome, String reason, GuideSlots proposedSlots, boolean requiresConfirmation,
            Long promptVersionId, Integer promptVersion,String proposalSource) {
        public Result(String outcome,String reason,GuideSlots proposedSlots,boolean requiresConfirmation,Long promptVersionId,Integer promptVersion){
            this(outcome,reason,proposedSlots,requiresConfirmation,promptVersionId,promptVersion,"MODEL_SLOT_EXTRACTION");
        }
        public Result{
            if(!java.util.Set.of("MODEL_SLOT_EXTRACTION","EXPLICIT_SLOT_EDIT").contains(proposalSource)
                    || "EXPLICIT_SLOT_EDIT".equals(proposalSource) && (promptVersionId!=null || promptVersion!=null)
                    || "REVIEW_REQUIRED".equals(outcome) && "MODEL_SLOT_EXTRACTION".equals(proposalSource) && (promptVersionId==null || promptVersionId<=0 || promptVersion==null || promptVersion<=0))throw new IllegalArgumentException("Invalid proposal provenance.");
        }
    }
}
