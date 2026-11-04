package com.example.smartmall.admin.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.domain.*;
import com.example.smartmall.shared.model.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.annotation.*;

class RagRetrievalPolicySnapshotTests {
    final KnowledgeRetrievalSettingsRepository repository=mock(KnowledgeRetrievalSettingsRepository.class);
    final AnswerCitationSettingsRepository citations=mock(AnswerCitationSettingsRepository.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final KnowledgeRetrievalSettingsService settings=new KnowledgeRetrievalSettingsService(repository,KnowledgeRetrievalSettings.defaults(),principals,new TraceIdGenerator());
    final AnswerCitationSettingsService citationSettings=new AnswerCitationSettingsService(citations,new AnswerCitationLimit(5),principals,new TraceIdGenerator());
    final RagRetrievalPolicySnapshotService snapshot=new RagRetrievalPolicySnapshotService(settings,citations,citationSettings);
    final Instant at=Instant.parse("2026-10-30T10:00:00Z");
    KnowledgeRetrievalSettingsRepository.Version group(int version){return new KnowledgeRetrievalSettingsRepository.Version(100+version,version,"{\"similarityThreshold\":0.6,\"bm25TopK\":2,\"knnTopK\":3}",false,"ACTIVE",at);}
    List<KnowledgeRetrievalSettingsRepository.LegacyValue> legacy(String score){return List.of(
            new KnowledgeRetrievalSettingsRepository.LegacyValue("rag.similarity_threshold",1,"{\"value\":"+score+"}",false,"ACTIVE",at),
            new KnowledgeRetrievalSettingsRepository.LegacyValue("rag.bm25_top_k",1,"{\"value\":4}",false,"ACTIVE",at),
            new KnowledgeRetrievalSettingsRepository.LegacyValue("rag.knn_top_k",1,"{\"value\":7}",false,"ACTIVE",at));}
    void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable work,ErrorCode code){assertThatThrownBy(work).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(code);}
    @Test void allAbsentUsesDeploymentDefaultsWithoutPrincipalChecks(){assertThat(snapshot.current()).isEqualTo(RagRetrievalPolicy.defaults());verifyNoInteractions(principals);}
    @Test void completeLegacyKeysAreConsumedBeforeAnyGroupPublication(){when(repository.legacy()).thenReturn(legacy("0.65"));var result=snapshot.current();assertThat(result.retrieval().minimumScore()).isEqualTo(.65);assertThat(result.retrieval().bm25TopK()).isEqualTo(4);assertThat(result.retrieval().knnTopK()).isEqualTo(7);}
    @Test void partialOrCorruptLegacyCannotFallBackToDeploymentDefaults(){for(var rows:List.of(legacy("0.7").subList(0,2),legacy("-1"),legacy("0.1234560000000000001"))){when(repository.legacy()).thenReturn(rows);code(snapshot::current,ErrorCode.DEPENDENCY_UNAVAILABLE);}}
    @Test void groupPublicationSupersedesLegacyWithoutReadingItsPossiblyStaleValues(){when(repository.active()).thenReturn(Optional.of(group(2)));assertThat(snapshot.current().retrieval().bm25TopK()).isEqualTo(2);verify(repository,never()).legacy();}
    @Test void groupChangeDuringCombinedReadWithholdsMixedPolicy(){when(repository.active()).thenReturn(Optional.of(group(1)),Optional.of(group(2)));code(snapshot::current,ErrorCode.STATE_CONFLICT);}
    @Test void citationChangeDuringCombinedReadWithholdsMixedPolicy(){when(citations.active()).thenReturn(Optional.empty(),Optional.of(new AnswerCitationSettingsRepository.Version(999,1,"{\"maxCitations\":1}",false,"ACTIVE",at)));code(snapshot::current,ErrorCode.STATE_CONFLICT);}
    @Test void legacyChangeDuringCombinedReadWithholdsMixedPolicy(){when(repository.legacy()).thenReturn(legacy("0.65"),legacy("0.8"));code(snapshot::current,ErrorCode.STATE_CONFLICT);}
    @Test void dependencyFailureWithholdsPolicyWithoutConsultingAUser(){when(repository.active()).thenThrow(new DataAccessResourceFailureException("synthetic"));code(snapshot::current,ErrorCode.DEPENDENCY_UNAVAILABLE);verifyNoInteractions(principals);}
    @Test void oneIndependentReadCommittedTransactionOwnsAllConfigurationReads()throws Exception{var tx=RagRetrievalPolicySnapshotService.class.getMethod("current").getAnnotation(Transactional.class);assertThat(tx.propagation()).isEqualTo(Propagation.REQUIRES_NEW);assertThat(tx.isolation()).isEqualTo(Isolation.READ_COMMITTED);assertThat(tx.timeout()).isEqualTo(5);}
}
