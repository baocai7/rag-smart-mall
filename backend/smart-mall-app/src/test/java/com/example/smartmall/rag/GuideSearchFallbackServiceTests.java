package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.shared.error.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class GuideSearchFallbackServiceTests {
    final GuideOrdinarySearchService search=mock(GuideOrdinarySearchService.class);final GuideSearchFallbackService service=new GuideSearchFallbackService(search);
    final GuideSlots slots=new GuideSlots("7",BigDecimal.TEN,new BigDecimal("120"),"commute",Map.of("color","black"),List.of("Excluded"),true);
    final GuideStateSnapshot state=new GuideStateSnapshot(UUID.randomUUID().toString(),5,slots,true);
    ChatStreamRequest request(String text,String product,String constraints){return new ChatStreamRequest("synthetic",text,product,constraints,null);}
    @Test void allConfirmedConditionsAndExactQueryReachSearchWhileCardsRemainSeparateFromRecommendations(){
        var card=new GuideProductCard(new PublicProductCard("9","Synthetic","Allowed","","7","Category","","91"),new BigDecimal("100"));
        when(search.search(any())).thenReturn(new GuideOrdinarySearchService.Result(List.of(card),1,true,false,4));
        var result=service.execute(request(" headphones ",null,null),state,()->{});assertThat(result.state()).isEqualTo("EXECUTED");assertThat(result.reason()).isEqualTo("RESULTS");
        assertThat(result.products().getFirst().recommendation()).isNull();assertThat(result.products().getFirst().matchingPrice()).isEqualTo(new BigDecimal("100.00"));
        var input=ArgumentCaptor.forClass(GuideCandidateRequest.class);verify(search).search(input.capture());
        assertThat(input.getValue()).isEqualTo(new GuideCandidateRequest("headphones","7",BigDecimal.TEN,new BigDecimal("120"),"commute",Map.of("color","black"),List.of("Excluded"),true));
    }
    @Test void successfulZeroResultsDifferFromDependencyFailure(){
        when(search.search(any())).thenReturn(new GuideOrdinarySearchService.Result(List.of(),0,false,false,1));
        assertThat(service.execute(request("headphones",null,null),state,()->{}).reason()).isEqualTo("NO_CANDIDATES_IN_WINDOW");
        when(search.search(any())).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic private endpoint"));
        var failed=service.execute(request("headphones",null,null),state,()->{});assertThat(failed.state()).isEqualTo("UNAVAILABLE");assertThat(failed.reason()).isEqualTo("DEPENDENCY_UNAVAILABLE");
    }
    @Test void unsupportedScopeAndLengthDoNotSilentlyDropOrTruncateInputs(){
        for(var req:List.of(request("headphones","9",null),request("headphones",null,"client unconfirmed constraints"),request("x".repeat(201),null,null))){
            assertThat(service.execute(req,state,()->{}).state()).isEqualTo("NOT_EXECUTED");
        }verifyNoInteractions(search);
    }
    @Test void currentCatalogConflictIsNotLabeledAsSuccessfulOrTransientSearch(){
        when(search.search(any())).thenThrow(new ApiException(ErrorCode.STATE_CONFLICT,"changed"));
        assertThatThrownBy(()->service.execute(request("headphones",null,null),state,()->{})).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
    }
    @Test void resetOrCancellationStopsBeforeSearchOrBeforeReturningResults(){
        assertThatThrownBy(()->service.execute(request("headphones",null,null),state,()->{throw new CancellationException();})).isInstanceOf(CancellationException.class);verifyNoInteractions(search);
        when(search.search(any())).thenReturn(new GuideOrdinarySearchService.Result(List.of(),0,false,false,1));var checks=new java.util.concurrent.atomic.AtomicInteger();
        assertThatThrownBy(()->service.execute(request("headphones",null,null),state,()->{if(checks.incrementAndGet()==2)throw new CancellationException();})).isInstanceOf(CancellationException.class);
    }
}
