package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.catalog.application.*;
import com.example.smartmall.embedding.domain.*;
import com.example.smartmall.search.application.GuideCandidateService;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.*;

class GuideCandidateServiceTests {
    final EmbeddingClient embedding=mock(EmbeddingClient.class);
    final GuideVectorCandidateStore store=mock(GuideVectorCandidateStore.class);
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    final PublicProductCardQueryService cards=mock(PublicProductCardQueryService.class);
    final ExecutorService executor=Executors.newFixedThreadPool(2);
    final ProductSearchIndexContract contract=new ProductSearchIndexContract("guide-unit",1,2);
    @BeforeEach void setup(){when(indexes.configuredContract()).thenReturn(contract);
        when(embedding.embed(anyList())).thenReturn(List.of(new EmbeddingVector(0,List.of(1.0,0.0))));}
    @AfterEach void close(){executor.shutdownNow();}
    GuideCandidateService service(Duration timeout){return new GuideCandidateService(embedding,store,indexes,cards,executor,new ProductSearchExecutionProperties(timeout,2,2));}
    GuideCandidateCriteria criteria(){return new GuideCandidateCriteria("耳机","7",new BigDecimal("80"),new BigDecimal("120"),"通勤",Map.of("color","black"),List.of("Excluded"),true);}
    ProductSearchHit hit(int id){return new ProductSearchHit(""+id,"Synthetic","Allowed","7",new BigDecimal("50"),new BigDecimal("100"),true,"ON_SALE",1,1.0);}
    GuideProductCard card(int id){return new GuideProductCard(new PublicProductCard(""+id,"Synthetic","Allowed","","7","Synthetic","",""+(id+100)),new BigDecimal("100"));}

    @Test void retainsVectorRankWhileRevalidatingEveryHardConstraintAndFilteringStaleCandidates(){
        var criteria=criteria();when(store.search(contract,criteria,List.of(1.0,0.0))).thenReturn(List.of(hit(3),hit(1),hit(2)));
        when(cards.findGuideEligible(List.of(3L,1L,2L),"7",criteria.budgetMin(),criteria.budgetMax(),criteria.specs(),criteria.excludeBrands(),true)).thenReturn(List.of(card(2),card(3)));
        var result=service(Duration.ofSeconds(1)).find(criteria);
        assertThat(result.candidates()).extracting(c->c.product().id()).containsExactly("3","2");
        assertThat(result.candidateCount()).isEqualTo(2);assertThat(result.indexStale()).isTrue();
        assertThat(result.windowFull()).isFalse();assertThat(result.outcome()).isEqualTo("CANDIDATES");
        verify(embedding).embed(List.of("耳机\n通勤"));
    }

    @Test void embeddingFailureCannotBecomeEmptyResultsOrKeywordFallback(){
        when(embedding.embed(anyList())).thenThrow(new EmbeddingUnavailableException());
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).find(criteria())).isInstanceOf(ProductSearchUnavailableException.class)
                .hasMessage("Product search is temporarily unavailable.");
        verifyNoInteractions(store,cards);
    }

    @Test void searchAndCatalogFailuresRemainDependencyFailures(){
        when(store.search(any(),any(),anyList())).thenThrow(new ProductSearchUnavailableException());
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).find(criteria())).isInstanceOf(ProductSearchUnavailableException.class);
        verifyNoInteractions(cards);
        doReturn(List.of(hit(1))).when(store).search(any(),any(),anyList());
        when(cards.findGuideEligible(anyList(),any(),any(),any(),anyMap(),anyList(),anyBoolean()))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("synthetic private address"));
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).find(criteria())).isInstanceOf(ProductSearchUnavailableException.class)
                .hasMessageNotContaining("private");
    }

    @Test void sharedDeadlineCancelsEmbeddingBeforeAnySearchOrCatalogRead(){
        when(embedding.embed(anyList())).thenAnswer(invocation->{Thread.sleep(10000);return List.of(new EmbeddingVector(0,List.of(1.0,0.0)));});
        assertThatThrownBy(()->service(Duration.ofMillis(100)).find(criteria())).isInstanceOf(ProductSearchUnavailableException.class);
        verifyNoInteractions(store,cards);
    }

    @Test void schemaRejectsUnboundedOrAmbiguousHardConstraints(){
        assertThatThrownBy(()->new GuideCandidateCriteria("",null,null,null,null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideCandidateCriteria("q","0",null,null,null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideCandidateCriteria("q",null,new BigDecimal("2"),BigDecimal.ONE,null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideCandidateCriteria("q",null,null,new BigDecimal("1.001"),null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideCandidateCriteria("q",null,null,null,null,Map.of("a.b","x"),null,false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideCandidateCriteria("q",null,null,null,null,null,Collections.nCopies(11,"x"),false)).isInstanceOf(IllegalArgumentException.class);
        var spec=new HashMap<String,String>();spec.put("color","black");var request=new GuideCandidateCriteria("q",null,null,null,null,spec,null,false);spec.clear();
        assertThat(request.specs()).containsEntry("color","black");
    }

    @Test void reportsBoundedWindowAndNarrowingWithoutClaimingAnExactCatalogTotal(){
        var hits=IntStream.rangeClosed(1,100).mapToObj(this::hit).toList();
        when(store.search(any(),any(),anyList())).thenReturn(hits);
        when(cards.findGuideEligible(anyList(),any(),any(),any(),anyMap(),anyList(),anyBoolean()))
                .thenReturn(IntStream.rangeClosed(1,100).mapToObj(this::card).toList());
        var result=service(Duration.ofSeconds(1)).find(criteria());
        assertThat(result.candidateCount()).isEqualTo(100);assertThat(result.windowFull()).isTrue();
        assertThat(result.outcome()).isEqualTo("NEEDS_NARROWING");
        when(store.search(any(),any(),anyList())).thenReturn(List.of());
        when(cards.findGuideEligible(anyList(),any(),any(),any(),anyMap(),anyList(),anyBoolean())).thenReturn(List.of());
        assertThat(service(Duration.ofSeconds(1)).find(criteria()).outcome()).isEqualTo("NO_CANDIDATES_IN_WINDOW");
    }
}
