package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.shared.error.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;

class GuideTurnPlanningServiceTests {
    final GuideCandidateService candidates=mock(GuideCandidateService.class);
    final GuideCatalogConfirmationService catalog=mock(GuideCatalogConfirmationService.class);
    final GuideTurnPlanningService service=new GuideTurnPlanningService(candidates,catalog,new GuideStateProperties(null,null));
    final GuideSlots slots=new GuideSlots("7",BigDecimal.TEN,new BigDecimal("120"),"commute",Map.of("color","black"),List.of("Excluded"),true);
    GuideStateSnapshot state(GuideSlots slots,int round){return new GuideStateSnapshot(UUID.randomUUID().toString(),round,slots,true);}
    @BeforeEach void visible(){when(catalog.fingerprint(any(),anyMap(),anyList())).thenReturn(Optional.of("synthetic"));}
    GuideProductCard card(int n){return new GuideProductCard(new PublicProductCard(""+n,"Synthetic","Allowed","","7","Synthetic","",""+(n+100)),BigDecimal.TEN);}
    void count(int count){when(candidates.find(any(GuideCandidateRequest.class))).thenReturn(new GuideCandidateService.Result(
            java.util.stream.IntStream.rangeClosed(1,count).mapToObj(this::card).toList(),count,false,count==100,"CANDIDATES"));}
    @Test void missingCategoryAsksWithoutCallingCatalogOrCandidateDependencies(){
        var plan=service.plan("推荐",state(GuideSlots.empty(),1));assertThat(plan.outcome()).isEqualTo("CLARIFY");
        assertThat(plan.allowedTopics()).contains(GuideQuestionTopic.CATEGORY,GuideQuestionTopic.BUDGET);
        assertThat(plan.queryPerformed()).isFalse();verifyNoInteractions(candidates);verify(catalog,never()).fingerprint(any(),any(),any());
    }
    @Test void allHardConstraintsAreForwardedAndTopThreePreserveVectorOrder(){
        count(4);var plan=service.plan("推荐耳机",state(slots,2));assertThat(plan.outcome()).isEqualTo("CANDIDATES");
        assertThat(plan.products()).extracting(c->c.product().id()).containsExactly("1","2","3");assertThat(plan.candidateCount()).isEqualTo(4);
        var input=ArgumentCaptor.forClass(GuideCandidateRequest.class);verify(candidates).find(input.capture());
        assertThat(input.getValue()).isEqualTo(new GuideCandidateRequest("推荐耳机","7",BigDecimal.TEN,new BigDecimal("120"),"commute",Map.of("color","black"),List.of("Excluded"),true));
    }
    @Test void currentWindowAndMissingPreferencesDetermineQuestions(){
        count(2);var missing=new GuideSlots("7",null,null,null,Map.of(),List.of(),false);
        var plan=service.plan("推荐",state(missing,2));assertThat(plan.allowedTopics()).containsExactly(GuideQuestionTopic.BUDGET,GuideQuestionTopic.SCENARIO);
        count(21);assertThat(service.plan("推荐",state(slots,2)).reason()).isEqualTo("NEEDS_NARROWING");
        count(0);var empty=service.plan("推荐",state(slots,2));assertThat(empty.allowedTopics()).containsExactly(GuideQuestionTopic.CONSTRAINTS);
        assertThat(empty.reason()).isEqualTo("NO_CANDIDATES_IN_WINDOW");
    }
    @Test void finalRoundNeverAsksAgainButCanStillReturnSufficientCandidates(){
        count(21);var finalRound=service.plan("推荐",state(slots,5));assertThat(finalRound.outcome()).isEqualTo("SEARCH_FALLBACK");assertThat(finalRound.allowedTopics()).isEmpty();
        count(2);assertThat(service.plan("推荐",state(slots,5)).outcome()).isEqualTo("CANDIDATES");
    }
    @Test void invalidCurrentCatalogAndDependenciesAreNotEmptySuccess(){
        when(catalog.fingerprint(any(),anyMap(),anyList())).thenReturn(Optional.empty());
        assertThatThrownBy(()->service.plan("推荐",state(slots,1))).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        verifyNoInteractions(candidates);when(catalog.fingerprint(any(),anyMap(),anyList())).thenThrow(new IllegalStateException("private endpoint"));
        assertThatThrownBy(()->service.plan("推荐",state(slots,1))).hasMessage("Guide catalog is temporarily unavailable.");
    }
    @Test void longQueryDoesNotSilentlyTruncateOrRelaxConstraints(){
        var plan=service.plan("x".repeat(201),state(slots,1));assertThat(plan.reason()).isEqualTo("UNSUPPORTED_QUERY_LENGTH");
        assertThat(plan.queryPerformed()).isFalse();verifyNoInteractions(candidates);
    }
}
