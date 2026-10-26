package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;

class GuideSlotIncrementalMappingServiceTests {
    final GuideSlotExtractionService extraction=mock(GuideSlotExtractionService.class);
    final GuideCatalogMappingService catalog=mock(GuideCatalogMappingService.class);
    final GuideCatalogConfirmationService confirmation=mock(GuideCatalogConfirmationService.class);
    final GuideSlotIncrementalMappingService service=new GuideSlotIncrementalMappingService(extraction,new GuideSlotSafetyPolicy(),catalog,confirmation,new GuideExplicitSlotEditService(catalog,confirmation));
    final GuideSlots base=new GuideSlots("7",new BigDecimal("80.00"),new BigDecimal("120.00"),"通勤",Map.of("color","黑色"),List.of("品牌A"),true);
    @BeforeEach void current(){when(confirmation.fingerprint(any(),anyMap(),anyList())).thenReturn(Optional.of("proof"));}
    GuideSlotProposal delta(GuideSlotProposal.Budget budget,List<GuideSlotProposal.Spec> specs,List<GuideSlotProposal.Term> brands){return new GuideSlotProposal(null,budget,null,specs,brands);}
    void extracted(String message,GuideSlotProposal delta,Map<String,String> specs,List<String> brands){
        when(extraction.extract(message)).thenReturn(new GuideSlotExtractionService.Result("PROPOSED",null,delta,8L,1,"GUIDE_SLOT_PROPOSAL_V1"));
        when(catalog.resolveIncrement(any(),any(),anyList(),anyList())).thenReturn(new GuideCatalogMappingService.Result("MAPPED",null,"7",specs,brands));
    }
    @Test void aQuotedSpecUpdateUsesConfirmedCategoryAndPreservesEveryUnmentionedCondition(){
        var delta=delta(null,List.of(new GuideSlotProposal.Spec("颜色","蓝色","颜色改为蓝色")),List.of());extracted("颜色改为蓝色",delta,Map.of("color","蓝色"),List.of());
        var r=service.propose("颜色改为蓝色",base);assertThat(r.outcome()).isEqualTo("REVIEW_REQUIRED");assertThat(r.requiresConfirmation()).isTrue();
        assertThat(r.proposedSlots()).isEqualTo(new GuideSlots("7",base.budgetMin(),base.budgetMax(),"通勤",Map.of("color","蓝色"),List.of("品牌A"),true));
        verify(catalog).resolveIncrement("7",null,List.of(new GuideCatalogMappingService.Spec("颜色","蓝色")),List.of());
    }
    @Test void oneBudgetBoundChangesWithoutClearingTheOther(){
        var delta=delta(new GuideSlotProposal.Budget(null,new BigDecimal("200"),"预算上限改为200元"),List.of(),List.of());extracted("预算上限改为200元",delta,Map.of(),List.of());
        var r=service.propose("预算上限改为200元",base).proposedSlots();assertThat(r.budgetMin()).isEqualTo(base.budgetMin());assertThat(r.budgetMax()).isEqualByComparingTo("200");assertThat(r.specs()).isEqualTo(base.specs());
    }
    @Test void exclusionsAreAdditiveAndExistingOrderAndStockRequirementRemain(){
        var delta=delta(null,List.of(),List.of(new GuideSlotProposal.Term("品牌B","排除品牌B")));extracted("排除品牌B",delta,Map.of(),List.of("品牌B"));
        var r=service.propose("排除品牌B",base).proposedSlots();assertThat(r.excludeBrands()).containsExactly("品牌A","品牌B");assertThat(r.onlyInStock()).isTrue();
    }
    @Test void conflictsAndBoundedUnionNeverClearExistingValuesToMakeAProposalFit(){
        var delta=delta(new GuideSlotProposal.Budget(null,new BigDecimal("40"),"预算上限40元"),List.of(),List.of());extracted("预算上限40元",delta,Map.of(),List.of());
        assertThat(service.propose("预算上限40元",base).reason()).isEqualTo("MERGED_SLOTS_INVALID");
        var brands=java.util.stream.IntStream.range(0,10).mapToObj(n->"Brand"+n).toList();var full=new GuideSlots("7",null,null,null,Map.of(),brands,false);
        delta=delta(null,List.of(),List.of(new GuideSlotProposal.Term("品牌B","排除品牌B")));extracted("排除品牌B",delta,Map.of(),List.of("品牌B"));
        assertThat(service.propose("排除品牌B",full).reason()).isEqualTo("MERGED_SLOTS_INVALID");
    }
    @Test void identicalMoneyWithDifferentScaleDoesNotIssueAChange(){
        var delta=delta(new GuideSlotProposal.Budget(null,new BigDecimal("120"),"预算上限120元"),List.of(),List.of());extracted("预算上限120元",delta,Map.of(),List.of());
        var r=service.propose("预算上限120元",base);assertThat(r.reason()).isEqualTo("NO_SLOT_CHANGES");assertThat(r.proposedSlots()).isNull();
    }
    @Test void changedCategoryMustValidateInheritedSpecsInsteadOfSilentlyDiscardingThem(){
        var delta=new GuideSlotProposal(new GuideSlotProposal.Term("平板","分类改为平板"),null,null,List.of(),List.of());extracted("分类改为平板",delta,Map.of(),List.of());
        when(catalog.resolveIncrement(any(),any(),anyList(),anyList())).thenReturn(new GuideCatalogMappingService.Result("MAPPED",null,"9",Map.of(),List.of()));
        when(confirmation.fingerprint("9",base.specs(),base.excludeBrands())).thenReturn(Optional.empty());
        assertThat(service.propose("分类改为平板",base).reason()).isEqualTo("MERGED_CATALOG_REVIEW_REQUIRED");
    }
    @Test void ambiguousRemovalAlternativesAndNegationAreStillBlocked(){
        var delta=delta(null,List.of(new GuideSlotProposal.Spec("颜色","蓝色","颜色改为蓝色")),List.of());
        for(String m:List.of("颜色改为蓝色但不要黑色","不要颜色改为蓝色","取消颜色改为蓝色")){
            extracted(m,delta,Map.of("color","蓝色"),List.of());assertThat(service.propose(m,base).reason()).isEqualTo("SEMANTIC_REVIEW_REQUIRED");
        }verifyNoInteractions(confirmation);verify(catalog,never()).resolveIncrement(any(),any(),any(),any());
    }
    @Test void extractionAndCatalogFailuresCannotReturnAConfirmableOrPartialState(){
        when(extraction.extract("耳机")).thenReturn(new GuideSlotExtractionService.Result("SEARCH_FALLBACK","INVALID_OUTPUT",null,8L,1,"GUIDE_SLOT_PROPOSAL_V1"));
        assertThat(service.propose("耳机",base).reason()).isEqualTo("INVALID_OUTPUT");verifyNoInteractions(catalog,confirmation);
        var delta=delta(new GuideSlotProposal.Budget(null,new BigDecimal("200"),"预算上限200元"),List.of(),List.of());extracted("预算上限200元",delta,Map.of(),List.of());
        when(catalog.resolveIncrement(any(),any(),anyList(),anyList())).thenThrow(new IllegalStateException("synthetic private dependency"));
        assertThat(service.propose("预算上限200元",base).reason()).isEqualTo("CATALOG_UNAVAILABLE");
    }
    @Test void explicitEditingDoesNotInvokeModelOrRequireAPromptVersion(){
        var r=service.propose("取消预算上限，清空场景，不限库存",base);
        assertThat(r.proposalSource()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(r.promptVersionId()).isNull();assertThat(r.requiresConfirmation()).isTrue();
        assertThat(r.proposedSlots().budgetMax()).isNull();assertThat(r.proposedSlots().scenario()).isNull();assertThat(r.proposedSlots().onlyInStock()).isFalse();verifyNoInteractions(extraction);
    }
}
