package com.example.smartmall.rag.application;

import com.example.smartmall.catalog.application.*;
import com.example.smartmall.rag.domain.*;
import java.util.*;
import org.springframework.stereotype.Service;

/** Pure command application plus current-catalog reads; returns a prospective state, never applies it. */
@Service
public class GuideExplicitSlotEditService {
    private final GuideSlotEditParser parser=new GuideSlotEditParser();
    private final GuideCatalogMappingService catalog;
    private final GuideCatalogConfirmationService confirmation;
    public GuideExplicitSlotEditService(GuideCatalogMappingService catalog,GuideCatalogConfirmationService confirmation){this.catalog=catalog;this.confirmation=confirmation;}
    /** Null means no explicit-edit intent; caller may use the existing model-backed additive extraction. */
    public GuideSlotMappingService.Result propose(String message,GuideSlots base){
        var parsed=parser.parse(message);if(!parsed.attempted())return null;
        if(parsed.reason()!=null)return fallback(parsed.reason());
        String category=base.categoryId(),scenario=base.scenario();var min=base.budgetMin();var max=base.budgetMax();boolean stock=base.onlyInStock();
        var specs=new LinkedHashMap<>(base.specs());var brands=new ArrayList<>(base.excludeBrands());var touched=new HashSet<String>();
        try{
            if(parsed.operations().size()>1 && parsed.operations().stream().anyMatch(o->o.type()==GuideSlotEditParser.Type.CLEAR_ALL))return fallback("CONFLICTING_EXPLICIT_EDITS");
            for(var operation:parsed.operations())switch(operation.type()){
                case CLEAR_ALL -> {category=null;scenario=null;min=null;max=null;stock=false;specs.clear();brands.clear();}
                case CLEAR_CATEGORY -> {touch(touched,"category");category=null;}
                case CLEAR_SCENARIO -> {touch(touched,"scenario");scenario=null;}
                case CLEAR_BUDGET -> {touch(touched,"min");touch(touched,"max");min=null;max=null;}
                case CLEAR_BUDGET_MIN -> {touch(touched,"min");min=null;}
                case CLEAR_BUDGET_MAX -> {touch(touched,"max");max=null;}
                case CLEAR_SPECS -> {touchGroup(touched,"spec:");specs.clear();}
                case CLEAR_BRANDS -> {touchGroup(touched,"brand:");brands.clear();}
                case STOCK_ON -> {touch(touched,"stock");stock=true;}
                case STOCK_OFF -> {touch(touched,"stock");stock=false;}
                case REMOVE_BRAND -> {touchMember(touched,"brand:",operation.target());brands.remove(operation.target());}
                case REMOVE_SPEC_CODE -> {
                    if(!operation.target().matches("[A-Za-z0-9_-]{1,64}"))return fallback("UNKNOWN_SPEC");
                    touchMember(touched,"spec:",operation.target());specs.remove(operation.target());
                }
                case REMOVE_SPEC -> {
                    var reference=catalog.resolveSpecificationReference(base.categoryId(),operation.target());
                    if(reference.reason()!=null)return fallback(reference.reason());String code=reference.code();
                    touchMember(touched,"spec:",code);specs.remove(code);
                }
            }
            var merged=new GuideSlots(category,min,max,scenario,specs,brands,stock);
            if(merged.equals(base))return fallback("NO_SLOT_CHANGES");
            if(confirmation.fingerprint(category,specs,brands).isEmpty())return fallback("MERGED_CATALOG_REVIEW_REQUIRED");
            return new GuideSlotMappingService.Result("REVIEW_REQUIRED",null,merged,true,null,null,"EXPLICIT_SLOT_EDIT");
        }catch(ConflictingEdit ex){return fallback("CONFLICTING_EXPLICIT_EDITS");}
        catch(RuntimeException ex){return fallback("CATALOG_UNAVAILABLE");}
    }
    private void touch(Set<String> touched,String field){if(!touched.add(field))throw new ConflictingEdit();}
    private void touchMember(Set<String> touched,String group,String value){if(touched.contains(group+"*"))throw new ConflictingEdit();touch(touched,group+value);}
    private void touchGroup(Set<String> touched,String group){if(touched.stream().anyMatch(s->s.startsWith(group)))throw new ConflictingEdit();touch(touched,group+"*");}
    private GuideSlotMappingService.Result fallback(String reason){return new GuideSlotMappingService.Result("SEARCH_FALLBACK",reason,null,false,null,null,"EXPLICIT_SLOT_EDIT");}
    private static class ConflictingEdit extends RuntimeException { }
}
