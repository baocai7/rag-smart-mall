package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

class GuideRecommendationEvidenceServiceTests {
    final RagKnowledgeRetrievalPort port=mock(RagKnowledgeRetrievalPort.class);
    final GuideRecommendationEvidenceService service=new GuideRecommendationEvidenceService(port);
    GuideProductCard card(String id){return new GuideProductCard(new PublicProductCard(id,"Synthetic title","Brand","","7","Category","",id+"1"),new BigDecimal("100.00"));}
    RagKnowledgeRetrievalPort.Candidate evidence(String product){return evidence(product,"Synthetic product-specific excerpt",.9,true);}
    RagKnowledgeRetrievalPort.Candidate evidence(String product,String quote,double score,boolean active){
        String content="Synthetic product-specific excerpt";
        return new RagKnowledgeRetrievalPort.Candidate("10","20","30",1,1,hash(content),quote,score,active,product,content,"Synthetic source",2);
    }
    RagKnowledgeRetrievalPort.RetrievalResult allowed(RagKnowledgeRetrievalPort.Candidate... cs){return new RagKnowledgeRetrievalPort.RetrievalResult(cs.length,1,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.ALLOW,List.of(cs),"ok"));}
    static String hash(String content){try{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(content.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}catch(Exception e){throw new AssertionError(e);}}
    @Test void exactProductEvidenceCreatesImmutableMatchingQuoteHitAndCitation(){
        when(port.retrieve("Synthetic title","9")).thenReturn(allowed(evidence("9")));
        var r=service.explain(List.of(card("9")),()->{});assertThat(r.citations()).hasSize(1);assertThat(r.candidates()).hasSize(1);
        assertThat(r.products().getFirst().recommendation()).isEqualTo(new GuidePlanSnapshot.Recommendation("AVAILABLE","EXACT_PRODUCT_QUOTE","Synthetic product-specific excerpt",1));
        assertThat(r.citations().getFirst().productId()).isEqualTo(9);assertThat(r.candidates().getFirst().hit().chunkId()).isEqualTo(30);
        assertThat(r.candidates().getFirst().hit().selectedForPrompt()).isFalse();
        assertThatThrownBy(()->r.products().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    @Test void generalAndOtherProductEvidenceCannotBecomeProductReasons(){
        when(port.retrieve("Synthetic title","9")).thenReturn(allowed(evidence(null),evidence("8")));
        var r=service.explain(List.of(card("9")),()->{});assertThat(r.citations()).isEmpty();
        assertThat(r.products().getFirst().recommendation().reason()).isEqualTo("NO_PRODUCT_EVIDENCE");
    }
    @Test void invalidLowScoreInactiveOrNonExcerptEvidenceIsNeverCited(){
        for(var c:List.of(evidence("9","Invented",.9,true),evidence("9","Synthetic",.71,true),evidence("9","Synthetic",.9,false),
                new RagKnowledgeRetrievalPort.Candidate("10","20","30",1,1,"0".repeat(64),"Synthetic",.9,true,"9","Synthetic","Synthetic source",1))){
            when(port.retrieve("Synthetic title","9")).thenReturn(allowed(c));var r=service.explain(List.of(card("9")),()->{});
            assertThat(r.citations()).isEmpty();assertThat(r.products().getFirst().recommendation().reason()).isEqualTo("INVALID_EVIDENCE");
        }
    }
    @Test void unavailableKnowledgeKeepsOriginalProductOrderAndContiguousEvidenceOrdinals(){
        when(port.retrieve("Synthetic title","8")).thenThrow(new IllegalStateException("synthetic private dependency detail"));
        when(port.retrieve("Synthetic title","9")).thenReturn(allowed(evidence("9")));
        var r=service.explain(List.of(card("8"),card("9")),()->{});
        assertThat(r.products()).extracting(p->p.product().id()).containsExactly("8","9");
        assertThat(r.products().getFirst().recommendation().reason()).isEqualTo("RETRIEVAL_UNAVAILABLE");assertThat(r.citations().getFirst().ordinal()).isEqualTo(1);
    }
    @Test void refusedEvidenceIsNotUsedEvenWithSelectedCandidates(){
        when(port.retrieve("Synthetic title","9")).thenReturn(new RagKnowledgeRetrievalPort.RetrievalResult(1,1,
                new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.REFUSED,List.of(evidence("9")),"refused")));
        assertThat(service.explain(List.of(card("9")),()->{}).citations()).isEmpty();
    }
    @Test void cancellationBeforeOrAfterRetrievalStopsWithoutFurtherCalls(){
        assertThatThrownBy(()->service.explain(List.of(card("9")),()->{throw new CancellationException();})).isInstanceOf(CancellationException.class);verifyNoInteractions(port);
        when(port.retrieve("Synthetic title","9")).thenThrow(new CancellationException());
        assertThatThrownBy(()->service.explain(List.of(card("9"),card("8")),()->{})).isInstanceOf(CancellationException.class);
        verify(port,never()).retrieve("Synthetic title","8");
    }
    @Test void moreThanThreeProductsAreRejectedBeforeRetrieval(){
        assertThatThrownBy(()->service.explain(Collections.nCopies(4,card("9")),()->{})).isInstanceOf(IllegalArgumentException.class);verifyNoInteractions(port);
    }
}
