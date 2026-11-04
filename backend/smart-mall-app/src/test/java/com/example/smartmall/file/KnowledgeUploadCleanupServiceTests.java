package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.example.smartmall.file.application.*;
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;
import com.example.smartmall.file.domain.*;
import com.example.smartmall.shared.error.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;

class KnowledgeUploadCleanupServiceTests {
    final KnowledgeUploadCleanupTransactions transactions=mock(KnowledgeUploadCleanupTransactions.class);
    final PrivateObjectPresence presence=mock(PrivateObjectPresence.class);
    final ObjectStorage storage=mock(ObjectStorage.class);
    final KnowledgeUploadCleanupService service=new KnowledgeUploadCleanupService(transactions,presence,storage);
    final Supplier<Actor> authority=()->new Actor(7,"CUSTOMER_SERVICE");
    final Claim claim=new Claim(1,2,7,"a".repeat(64),"unit-token",null);
    final View result=new View("1","unit.txt","text/plain",8,"DELETED",null,"COMPLETED",1,"DELETE_CONFIRMED",null,false,java.util.List.of("FILE_STATE_PROTECTED"),"a".repeat(64),null,null);
    @BeforeEach void setup(){when(transactions.claim(1,claim.fingerprint(),authority,"trace")).thenReturn(claim);when(transactions.validate(claim,authority)).thenReturn(new Address("synthetic","key"));when(transactions.reserveDelete(claim,authority,"trace")).thenReturn(true);when(transactions.complete(eq(claim),anyString(),eq(authority),eq("trace"))).thenReturn(result);}
    @Test void absentObjectCompletesWithoutDeletionPermit(){when(presence.exists("synthetic","key")).thenReturn(false);assertThat(run()).isSameAs(result);verify(transactions).complete(claim,"ABSENT_CONFIRMED",authority,"trace");verify(transactions,never()).reserveDelete(any(),any(),anyString());verifyNoInteractions(storage);}
    @Test void presentObjectGetsOneDurablePermitAndVerifiedDeletion(){when(presence.exists("synthetic","key")).thenReturn(true,false);assertThat(run()).isSameAs(result);var order=inOrder(transactions,storage);order.verify(transactions).reserveDelete(claim,authority,"trace");order.verify(storage).delete("synthetic","key");order.verify(transactions).complete(claim,"DELETE_CONFIRMED",authority,"trace");}
    @Test void lostDeleteAcknowledgementIsResolvedByAbsenceWithoutSecondDelete(){when(presence.exists("synthetic","key")).thenReturn(true,false);doThrow(new IllegalStateException("private storage failure")).when(storage).delete(anyString(),anyString());assertThat(run()).isSameAs(result);verify(storage,times(1)).delete(anyString(),anyString());verify(transactions).complete(claim,"ABSENT_CONFIRMED",authority,"trace");}
    @Test void failedObservationPreservesPendingIntentAndDoesNotDelete(){when(presence.exists(anyString(),anyString())).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"private observation failure"));expect(ErrorCode.DEPENDENCY_UNAVAILABLE);verifyNoInteractions(storage);verify(transactions).defer(claim,"DEPENDENCY_UNAVAILABLE","trace");}
    @Test void exhaustedBudgetNeverIssuesAnotherDelete(){when(presence.exists(anyString(),anyString())).thenReturn(true);when(transactions.reserveDelete(claim,authority,"trace")).thenReturn(false);expect(ErrorCode.STATE_CONFLICT);verifyNoInteractions(storage);}
    @Test void revokedAuthorityAfterObservationPreventsDelete(){when(presence.exists(anyString(),anyString())).thenReturn(true);when(transactions.reserveDelete(claim,authority,"trace")).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));expect(ErrorCode.ACCESS_DENIED);verifyNoInteractions(storage);}
    @Test void auditFailureAfterPhysicalDeletionDoesNotSendAnotherDelete(){when(presence.exists(anyString(),anyString())).thenReturn(true,false);when(transactions.complete(eq(claim),anyString(),eq(authority),eq("trace"))).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private audit failure"));expect(ErrorCode.DEPENDENCY_UNAVAILABLE);verify(storage,times(1)).delete(anyString(),anyString());verify(transactions,times(1)).complete(eq(claim),anyString(),eq(authority),eq("trace"));}
    @Test void lostCompletionCommitAcknowledgementUsesPersistedReceipt(){when(presence.exists(anyString(),anyString())).thenReturn(true,false);when(transactions.complete(eq(claim),anyString(),eq(authority),eq("trace"))).thenThrow(new org.springframework.transaction.TransactionSystemException("private commit failure"));when(transactions.completedIfRecorded(claim,authority)).thenReturn(result);assertThat(run()).isSameAs(result);verify(transactions,never()).defer(any(),anyString(),anyString());}
    @Test void revokedAuthorityAfterRecordedCompletionWithholdsReceipt(){when(presence.exists(anyString(),anyString())).thenReturn(true,false);when(transactions.complete(eq(claim),anyString(),eq(authority),eq("trace"))).thenThrow(new org.springframework.transaction.TransactionSystemException("private commit failure"));when(transactions.completedIfRecorded(claim,authority)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));expect(ErrorCode.ACCESS_DENIED);verify(transactions).defer(claim,"ACCESS_DENIED","trace");}
    @Test void alreadyCompletedNaturalReplayNeverContactsStorage(){when(transactions.claim(1,claim.fingerprint(),authority,"trace")).thenReturn(new Claim(1,2,7,claim.fingerprint(),null,result));assertThat(run()).isSameAs(result);verifyNoInteractions(presence,storage);}
    @Test void objectStillPresentAfterDeleteIsNotReportedCompleted(){when(presence.exists(anyString(),anyString())).thenReturn(true);expect(ErrorCode.DEPENDENCY_UNAVAILABLE);verify(transactions,never()).complete(any(),anyString(),any(),anyString());verify(storage,times(1)).delete(anyString(),anyString());}
    View run(){return service.cleanup(1,claim.fingerprint(),authority,"trace");}
    void expect(ErrorCode code){assertThatThrownBy(this::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code)).hasMessageNotContaining("private");}
}
