package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.shared.error.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;

class GuideOrdinarySearchServiceTests {
    final ProductSearchStore store=mock(ProductSearchStore.class);final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    final PublicProductCardQueryService cards=mock(PublicProductCardQueryService.class);final GuideCatalogConfirmationService catalog=mock(GuideCatalogConfirmationService.class);
    final ExecutorService executor=Executors.newFixedThreadPool(2);final ProductSearchIndexContract contract=new ProductSearchIndexContract("guide-bm25",1,2);
    @BeforeEach void setup(){when(indexes.configuredContract()).thenReturn(contract);when(catalog.fingerprint(any(),any(),any())).thenReturn(Optional.of("synthetic"));}
    @AfterEach void close(){executor.shutdownNow();}
    GuideOrdinarySearchService service(Duration timeout){return new GuideOrdinarySearchService(store,indexes,cards,catalog,executor,new ProductSearchExecutionProperties(timeout,2,2));}
    GuideCandidateRequest input(){return new GuideCandidateRequest("headphones","7",new BigDecimal("80"),new BigDecimal("120"),"commute",Map.of("color","black"),List.of("Excluded"),true);}
    ProductSearchHit hit(int id){return new ProductSearchHit(""+id,"Synthetic","Allowed","7",new BigDecimal("50"),new BigDecimal("100"),false,"ON_SALE",1,1);}
    GuideProductCard card(int id){return new GuideProductCard(new PublicProductCard(""+id,"Synthetic","Allowed","","7","Category","",""+(id+100)),new BigDecimal("100"));}
    @Test void bm25DoesNotPrefilterAggregatePriceOrStockAndMysqlGetsEveryHardConstraint(){
        when(store.search(eq(contract),any())).thenReturn(new ProductSearchPage(List.of(hit(3),hit(1),hit(2)),3,true,1,100));
        var in=input();when(cards.findGuideEligible(List.of(3L,1L,2L),"7",in.budgetMin(),in.budgetMax(),in.specs(),in.excludeBrands(),true)).thenReturn(List.of(card(2),card(3)));
        var result=service(Duration.ofSeconds(1)).search(in);assertThat(result.products()).extracting(c->c.product().id()).containsExactly("3","2");assertThat(result.candidateCount()).isEqualTo(2);assertThat(result.filtered()).isTrue();
        var query=ArgumentCaptor.forClass(ProductSearchQuery.class);verify(store).search(eq(contract),query.capture());
        assertThat(query.getValue().embedding()).isEmpty();assertThat(query.getValue().minPrice()).isNull();assertThat(query.getValue().maxPrice()).isNull();assertThat(query.getValue().onlyInStock()).isFalse();assertThat(query.getValue().pageSize()).isEqualTo(100);
    }
    @Test void topHundredWindowProducesAtMostTenCardsWithoutClaimingCatalogTotal(){
        var hits=IntStream.rangeClosed(1,100).mapToObj(this::hit).toList();when(store.search(eq(contract),any())).thenReturn(new ProductSearchPage(hits,999,true,1,100));
        when(cards.findGuideEligible(anyList(),any(),any(),any(),anyMap(),anyList(),anyBoolean())).thenReturn(IntStream.rangeClosed(1,100).mapToObj(this::card).toList());
        var result=service(Duration.ofSeconds(1)).search(input());assertThat(result.candidateCount()).isEqualTo(100);assertThat(result.products()).hasSize(10);assertThat(result.windowFull()).isTrue();
    }
    @Test void validEmptyWindowIsDistinctFromMissingOrFailedIndex(){
        when(store.search(eq(contract),any())).thenReturn(new ProductSearchPage(List.of(),0,true,1,100));
        assertThat(service(Duration.ofSeconds(1)).search(input()).candidateCount()).isZero();
        when(store.search(eq(contract),any())).thenThrow(new ProductSearchUnavailableException());
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).search(input())).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }
    @Test void duplicateOrVectorPagesNeverBecomeOrdinarySearchSuccess(){
        for(var page:List.of(new ProductSearchPage(List.of(hit(1),hit(1)),2,true,1,100),new ProductSearchPage(List.of(hit(1)),1,false,1,100))){
            when(store.search(eq(contract),any())).thenReturn(page);assertThatThrownBy(()->service(Duration.ofSeconds(1)).search(input())).isInstanceOf(ApiException.class);
        }
        verifyNoInteractions(cards);
    }
    @Test void missingCurrentCatalogIsAConflictBeforeAnyIndexCall(){
        when(catalog.fingerprint(any(),any(),any())).thenReturn(Optional.empty());
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).search(input())).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));verifyNoInteractions(store,cards);
    }
    @Test void boundedTimeoutDoesNotFallBackToSqlCatalogSearch(){
        when(store.search(eq(contract),any())).thenAnswer(call->{Thread.sleep(5000);return new ProductSearchPage(List.of(),0,true,1,100);});
        assertThatThrownBy(()->service(Duration.ofMillis(100)).search(input())).isInstanceOf(ApiException.class);verifyNoInteractions(cards);
    }
    @Test void unsupportedQueryIsRejectedWithoutTruncation(){
        var in=input();var bad=new GuideCandidateRequest("x".repeat(201),in.categoryId(),in.budgetMin(),in.budgetMax(),in.scenario(),in.specs(),in.excludeBrands(),true);
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).search(bad)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));verifyNoInteractions(store,cards,catalog);
    }
}
