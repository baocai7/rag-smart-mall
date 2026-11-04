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
import org.junit.jupiter.api.BeforeEach;
import com.example.smartmall.shared.model.*;

class GuideRecommendationEvidenceServiceTests {
    final RagKnowledgeRetrievalPort port=mock(RagKnowledgeRetrievalPort.class);
    final GuideRecommendationEvidenceService service=new GuideRecommendationEvidenceService(port);
    @BeforeEach void explicitSnapshotDelegatesToSyntheticPort(){
        doCallRealMethod().when(port).retrieve(anyString(),anyString(),any(AnswerCitationLimit.class));
        doAnswer(inv->port.retrieve(inv.getArgument(0),inv.getArgument(1),((RagRetrievalPolicy)inv.getArgument(2)).citations()))
                .when(port).retrieve(anyString(),anyString(),any(RagRetrievalPolicy.class));
    }
    RagRetrievalPolicy policy(int n){return new RagRetrievalPolicy(new AnswerCitationLimit(n),KnowledgeRetrievalSettings.defaults());}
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
    @Test void onePublishedSnapshotCapsTheWholeAnswerAndRetainsAllCards(){
        var limits=mock(RagRetrievalPolicyProvider.class);
        when(limits.current()).thenReturn(policy(1),policy(3));
        doReturn(allowed(evidence("9"))).when(port).retrieve("Synthetic title","9",policy(1));
        var configured=new GuideRecommendationEvidenceService(port,limits);
        var result=configured.explain(List.of(card("9"),card("8"),card("7")),()->{});
        assertThat(result.citations()).hasSize(1);assertThat(result.products()).hasSize(3);
        assertThat(result.products().subList(1,3)).allSatisfy(p->assertThat(p.recommendation()).isEqualTo(new GuidePlanSnapshot.Recommendation("UNAVAILABLE","CITATION_LIMIT_REACHED",null,null)));
        verify(limits).current();verify(port,never()).retrieve(eq("Synthetic title"),eq("8"),any(RagRetrievalPolicy.class));verify(port,never()).retrieve(eq("Synthetic title"),eq("7"),any(RagRetrievalPolicy.class));
    }
    @Test void unavailableProductDoesNotSpendAnOtherwiseAvailableCitation(){
        var limits=(RagRetrievalPolicyProvider)()->policy(1);
        doReturn(new RagKnowledgeRetrievalPort.RetrievalResult(0,1,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.REFUSED,List.of(),"none"))).when(port).retrieve("Synthetic title","8",policy(1));
        doReturn(allowed(evidence("9"))).when(port).retrieve("Synthetic title","9",policy(1));
        var result=new GuideRecommendationEvidenceService(port,limits).explain(List.of(card("8"),card("9"),card("7")),()->{});
        assertThat(result.citations()).hasSize(1);assertThat(result.citations().getFirst().ordinal()).isEqualTo(1);assertThat(result.citations().getFirst().productId()).isEqualTo(9);
        assertThat(result.products().getFirst().recommendation().reason()).isEqualTo("NO_PRODUCT_EVIDENCE");assertThat(result.products().get(2).recommendation().reason()).isEqualTo("CITATION_LIMIT_REACHED");
    }
    @Test void failedConfigurationDoesNotBecomeASetOfUnavailableExcerpts(){
        var limits=mock(RagRetrievalPolicyProvider.class);
        when(limits.current()).thenThrow(new com.example.smartmall.shared.error.ApiException(com.example.smartmall.shared.error.ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic"));
        assertThatThrownBy(()->new GuideRecommendationEvidenceService(port,limits).explain(List.of(card("9")),()->{})).isInstanceOf(com.example.smartmall.shared.error.ApiException.class);verifyNoInteractions(port);
    }
    @Test void maximumTenStillUsesOneScopedExcerptPerProductAtMostThree(){
        var limits=mock(RagRetrievalPolicyProvider.class);when(limits.current()).thenReturn(policy(10));
        for(String id:List.of("7","8","9"))doReturn(allowed(evidence(id))).when(port).retrieve("Synthetic title",id,policy(10));
        var result=new GuideRecommendationEvidenceService(port,limits).explain(List.of(card("7"),card("8"),card("9")),()->{});assertThat(result.citations()).hasSize(3);verify(limits).current();
    }
    @Test void lowerCapturedThresholdActuallyAllowsVerifiedProductExcerptsAndStaysFixedAcrossProducts(){
        var provider=mock(RagRetrievalPolicyProvider.class);
        var low=new RagRetrievalPolicy(new AnswerCitationLimit(3),new KnowledgeRetrievalSettings(new BigDecimal("0.5"),2,7));
        when(provider.current()).thenReturn(low,RagRetrievalPolicy.defaults());
        for(String id:List.of("8","9"))doReturn(allowed(evidence(id,"Synthetic",.6,true))).when(port).retrieve("Synthetic title",id,low);
        var result=new GuideRecommendationEvidenceService(port,provider).explain(List.of(card("8"),card("9")),()->{});
        assertThat(result.citations()).hasSize(2);verify(provider).current();
    }
    @Test void higherCapturedThresholdStillRejectsASelectedCandidateFromAnUntrustedAdapter(){
        var high=new RagRetrievalPolicy(new AnswerCitationLimit(5),new KnowledgeRetrievalSettings(new BigDecimal("0.95"),10,10));
        doReturn(allowed(evidence("9"))).when(port).retrieve("Synthetic title","9",high);
        var result=new GuideRecommendationEvidenceService(port,()->high).explain(List.of(card("9")),()->{});
        assertThat(result.citations()).isEmpty();assertThat(result.products().getFirst().recommendation().reason()).isEqualTo("INVALID_EVIDENCE");
    }
}
