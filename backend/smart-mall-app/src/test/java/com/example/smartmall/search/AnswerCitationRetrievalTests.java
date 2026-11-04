package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.*;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class AnswerCitationRetrievalTests {
    final KnowledgeSearchIndexProvisioner provisioner=mock(KnowledgeSearchIndexProvisioner.class);
    final KnowledgeHybridSearchService search=mock(KnowledgeHybridSearchService.class);
    final RagKnowledgeSourceMetadataPort metadata=mock(RagKnowledgeSourceMetadataPort.class);
    final AnswerCitationLimitProvider limits=mock(AnswerCitationLimitProvider.class);
    final KnowledgeHybridEvidenceService evidence=new KnowledgeHybridEvidenceService(new KnowledgeEvidenceService());
    final RagKnowledgeRetrievalAdapter adapter=new RagKnowledgeRetrievalAdapter(provisioner,search,evidence,metadata,limits);
    void prepare(){
        var keyword=IntStream.rangeClosed(1,10).mapToObj(n->new KnowledgeSearchHit("10","20","20:"+n,null,1,1,KnowledgeIndexDocument.sha256("Synthetic evidence "+n),"Synthetic evidence "+n,.99-n*.005,KnowledgeSearchRetriever.BM25)).toList();
        var semantic=keyword.stream().map(h->new KnowledgeSearchHit(h.sourceId(),h.versionId(),h.chunkId(),h.productId(),h.pageFrom(),h.pageTo(),h.contentHash(),h.content(),(1+h.score())/2,KnowledgeSearchRetriever.KNN)).toList();
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge",1,3,"ik_smart"));
        when(search.search(any(),any(),any())).thenReturn(new KnowledgeHybridSearchResult(keyword,semantic,10,10,1,1,2,null));
        when(metadata.findActiveByVersionIds(any())).thenReturn(Map.of("20",new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Synthetic source",1)));
        var chunks=new HashMap<String,RagKnowledgeSourceMetadataPort.ChunkMetadata>();for(int n=1;n<=10;n++)chunks.put("20:"+n,new RagKnowledgeSourceMetadataPort.ChunkMetadata(100+n,"20:"+n,"10","20",KnowledgeIndexDocument.sha256("Synthetic evidence "+n),1,1));
        when(metadata.findActiveChunksByDocumentIds(any())).thenReturn(chunks);
    }
    @Test void liveLimitTenExpandsTheRealEvidenceWindowAndNextRequestUsesOne(){
        prepare();when(limits.current()).thenReturn(new AnswerCitationLimit(10),new AnswerCitationLimit(1));
        var first=adapter.retrieve("synthetic",null);assertThat(first.decision().selected()).hasSize(10);assertThat(first.candidateCount()).isEqualTo(10);
        assertThat(adapter.retrieve("synthetic",null).decision().selected()).hasSize(1);verify(limits,times(2)).current();
        assertThat(first.decision().selected()).hasSize(10);
    }
    @Test void explicitAnswerSnapshotNeverRereadsCurrentSettings(){
        prepare();var result=adapter.retrieve("synthetic",null,new AnswerCitationLimit(9));assertThat(result.decision().selected()).hasSize(9);verifyNoInteractions(limits);
    }
    @Test void unavailableSettingsStopBeforeRetrievalOrMetadataReads(){
        when(limits.current()).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic"));
        assertThatThrownBy(()->adapter.retrieve("synthetic",null)).isInstanceOf(ApiException.class);verifyNoInteractions(provisioner,search,metadata);
    }
    @Test void aLargerLimitDoesNotAdmitUnverifiedOrBelowThresholdEvidence(){
        var low=new KnowledgeSearchHit("10","20","20:1",null,1,1,KnowledgeIndexDocument.sha256("Synthetic"),"Synthetic",.71,KnowledgeSearchRetriever.KNN);
        var result=evidence.evaluate(new KnowledgeHybridSearchResult(List.of(),List.of(low),0,1,0,1,1,null),10);
        assertThat(result.type()).isEqualTo(KnowledgeEvidenceService.DecisionType.CLARIFY);assertThat(result.selected()).isEmpty();
    }
    @Test void explicitPortDefaultAppliesTheLimitWithoutChangingRetrievalTelemetry(){
        var candidate=new RagKnowledgeRetrievalPort.Candidate("1","2","3",1,1,"a".repeat(64),"Synthetic",.9,true);
        RagKnowledgeRetrievalPort port=(text,product)->new RagKnowledgeRetrievalPort.RetrievalResult(15,37,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.ALLOW,Collections.nCopies(5,candidate),null));
        var result=port.retrieve("synthetic",null,new AnswerCitationLimit(2));assertThat(result.candidateCount()).isEqualTo(15);assertThat(result.durationMs()).isEqualTo(37);assertThat(result.decision().selected()).hasSize(2);
    }
    @Test void normalAnswerCapturesTheCompletePolicyOnceAndPassesItToRealEvidenceSelection(){
        prepare();var policies=mock(RagRetrievalPolicyProvider.class);
        var policy=new RagRetrievalPolicy(new AnswerCitationLimit(3),new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.98"),2,7));
        when(policies.current()).thenReturn(policy,RagRetrievalPolicy.defaults());
        var configured=new RagKnowledgeRetrievalAdapter(provisioner,search,evidence,metadata,policies);
        assertThat(configured.retrieve("synthetic",null).decision().selected()).hasSize(2);
        verify(policies).current();verify(search).search(any(),any(),eq(policy.retrieval()));
    }
    @Test void fullExplicitSnapshotDoesNotReadEitherCurrentConfigurationProvider(){
        prepare();var policies=mock(RagRetrievalPolicyProvider.class);
        var configured=new RagKnowledgeRetrievalAdapter(provisioner,search,evidence,metadata,policies);
        assertThat(configured.retrieve("synthetic",null,new RagRetrievalPolicy(new AnswerCitationLimit(2),KnowledgeRetrievalSettings.defaults())).decision().selected()).hasSize(2);
        verifyNoInteractions(policies,limits);
    }
}
