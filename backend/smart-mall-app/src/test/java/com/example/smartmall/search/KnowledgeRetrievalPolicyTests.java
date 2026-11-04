package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.search.application.KnowledgeHybridEvidenceService;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.shared.model.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;

class KnowledgeRetrievalPolicyTests {
    final KnowledgeHybridEvidenceService evidence=new KnowledgeHybridEvidenceService(new KnowledgeEvidenceService());
    KnowledgeSearchHit hit(double score,KnowledgeSearchRetriever route){String text="Synthetic verified evidence";return new KnowledgeSearchHit("1","2","2:1",null,1,1,KnowledgeIndexDocument.sha256(text),text,route==KnowledgeSearchRetriever.KNN?(1+score)/2:score,route);}
    @Test void capturedThresholdCanRaiseOrLowerTheRealEvidenceGate(){var result=new KnowledgeHybridSearchResult(List.of(),List.of(hit(.6,KnowledgeSearchRetriever.KNN)),0,1,0,1,1,null);assertThat(evidence.evaluate(result,5,.5).selected()).hasSize(1);assertThat(evidence.evaluate(result,5,.7).type()).isEqualTo(KnowledgeEvidenceService.DecisionType.CLARIFY);}
    @Test void zeroThresholdExplicitlyAllowsVerifiedKeywordOnlyEvidence(){var result=new KnowledgeHybridSearchResult(List.of(hit(3.2,KnowledgeSearchRetriever.BM25)),List.of(),1,0,1,0,1,KnowledgeHybridSearchResult.Degradation.EMBEDDING_UNAVAILABLE);assertThat(evidence.evaluate(result,5,0).selected()).hasSize(1);assertThat(evidence.evaluate(result,5,.000001).selected()).isEmpty();}
    @Test void policyValuesAreCanonicalFiniteAndBoundedWithoutSilentlyRounding(){assertThat(new KnowledgeRetrievalSettings(new BigDecimal("0.7200000"),1,10).similarityThreshold()).isEqualTo(new BigDecimal("0.72"));for(String s:List.of("-0.1","1.1","0.12345600000000001","1e-1000"))assertThatThrownBy(()->new KnowledgeRetrievalSettings(new BigDecimal(s),1,10)).isInstanceOf(IllegalArgumentException.class);}
    @Test void defaultPortFiltersUsingTheFullSnapshotAndRetainsTelemetry(){var low=new RagKnowledgeRetrievalPort.Candidate("1","2","3",1,1,"a".repeat(64),"Synthetic",.6,true);RagKnowledgeRetrievalPort port=(text,id)->new RagKnowledgeRetrievalPort.RetrievalResult(9,33,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.ALLOW,List.of(low),null));var policy=new RagRetrievalPolicy(new AnswerCitationLimit(1),new KnowledgeRetrievalSettings(new BigDecimal("0.7"),2,3));var result=port.retrieve("synthetic",null,policy);assertThat(result.decision().type()).isEqualTo(RagKnowledgeRetrievalPort.DecisionType.CLARIFY);assertThat(result.decision().selected()).isEmpty();assertThat(result.candidateCount()).isEqualTo(9);assertThat(result.durationMs()).isEqualTo(33);}
    @Test void rawElasticScoreMustBeConvertedBeforeComparingTheCosineThreshold(){var result=new KnowledgeHybridSearchResult(List.of(),List.of(hit(.6,KnowledgeSearchRetriever.KNN)),0,1,0,1,1,null);assertThat(result.semanticHits().getFirst().score()).isEqualTo(.8);assertThat(evidence.evaluate(result,5,.72).selected()).isEmpty();assertThat(evidence.evaluate(result,5,.5).selected().getFirst().score()).isCloseTo(.6,org.assertj.core.data.Offset.offset(1e-12));}
    @Test void negativelyAlignedVectorsHaveNoPositiveEvidenceStrength(){var result=new KnowledgeHybridSearchResult(List.of(),List.of(hit(-.6,KnowledgeSearchRetriever.KNN)),0,1,0,1,1,null);assertThat(evidence.evaluate(result,5,.000001).selected()).isEmpty();assertThat(evidence.evaluate(result,5,0).selected().getFirst().score()).isZero();}
}
