package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions;
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;
import com.example.smartmall.file.domain.*;
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository.*;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.error.*;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;

class KnowledgeUploadCleanupTransactionsTests {
    static final LocalDateTime NOW=LocalDateTime.of(2026,10,29,4,0);
    final KnowledgeUploadCleanupRepository repository=mock(KnowledgeUploadCleanupRepository.class);
    final KnowledgeUploadFileRepository references=mock(KnowledgeUploadFileRepository.class);
    final Clock clock=Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC);
    final KnowledgeUploadCleanupTransactions service=new KnowledgeUploadCleanupTransactions(repository,references,new MinioProperties(true,"http://localhost:1","synthetic","synthetic-secret","synthetic"),clock);
    final AtomicReference<FileRow> file=new AtomicReference<>();final AtomicReference<Task> task=new AtomicReference<>();
    final Supplier<Actor> authority=()->new Actor(7,"CUSTOMER_SERVICE");
    @BeforeEach void setup(){
        file.set(file("FAILED",NOW.minusHours(1),null));
        when(repository.findOwned(eq(1L),eq(7L),eq("synthetic"),anyBoolean())).thenAnswer(i->file.get());
        when(repository.findTask(eq(1L),anyBoolean())).thenAnswer(i->task.get());
        doAnswer(i->{task.set(new Task(i.getArgument(0),1,7,i.getArgument(3),"PENDING",0,null,null,null,null,NOW,NOW,null));return null;}).when(repository).insert(anyLong(),anyLong(),anyLong(),anyString(),any());
        doAnswer(i->{Task old=task.get();task.set(new Task(old.id(),1,7,old.fingerprint(),i.getArgument(1),i.getArgument(2),i.getArgument(3),i.getArgument(4),i.getArgument(5),i.getArgument(6),old.createdAt(),i.getArgument(8),i.getArgument(7)));return null;}).when(repository).save(anyLong(),anyString(),anyInt(),any(),any(),any(),any(),any(),any());
        when(repository.failUploading(1)).thenAnswer(i->{file.set(file("FAILED",file.get().createdAt(),null));return true;});
        when(repository.markDeleted(eq(1L),any())).thenAnswer(i->{file.set(file("DELETED",file.get().createdAt(),NOW));return true;});
    }
    @Test void claimPersistsIntentAndLeaseWithCurrentRoleAudits(){var claim=claim();assertThat(task.get().status()).isEqualTo("RUNNING");assertThat(task.get().leaseUntil()).isEqualTo(NOW.plusSeconds(60));assertThat(claim.owner()).isEqualTo(7);verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("PENDING"),eq(0),isNull(),isNull());verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("RUNNING"),eq(0),isNull(),isNull());}
    @Test void revocationAfterClaimedAuditPreventsSuccess(){
        var denied=new AtomicBoolean();Supplier<Actor> current=()->{if(denied.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");return new Actor(7,"CUSTOMER_SERVICE");};
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED".equals(inv.getArgument(0)))denied.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        expect(() -> service.claim(1,service.detail(1,current).fingerprint(),current,"trace"),ErrorCode.ACCESS_DENIED);
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("RUNNING"),eq(0),isNull(),isNull());
    }
    @Test void finalAuthorizationFailureAfterClaimedAuditIsSanitized(){
        var broken=new AtomicBoolean();Supplier<Actor> current=()->{if(broken.get())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge upload cleanup is currently unavailable.");return new Actor(7,"CUSTOMER_SERVICE");};
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED".equals(inv.getArgument(0)))broken.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        expect(() -> service.claim(1,service.detail(1,current).fingerprint(),current,"trace"),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("RUNNING"),eq(0),isNull(),isNull());
    }
    @Test void quietPeriodPreventsStartingRecentFailedUpload(){file.set(file("FAILED",NOW.minusMinutes(9),null));expect(this::claim);verify(repository,never()).insert(anyLong(),anyLong(),anyLong(),anyString(),any());}
    @Test void activeFileIsAlwaysProtectedEvenWithoutReferences(){file.set(file("ACTIVE",NOW.minusHours(1),null));expect(this::claim);verify(repository,never()).insert(anyLong(),anyLong(),anyLong(),anyString(),any());}
    @Test void anyReferenceBlocksAdmission(){when(references.hasReferences(anyLong(),anyString())).thenReturn(true);expect(this::claim);verify(repository,never()).insert(anyLong(),anyLong(),anyLong(),anyString(),any());}
    @Test void staleUploadingIsFailedBeforeIntentExecution(){file.set(file("UPLOADING",NOW.minusHours(1),null));claim();verify(repository).failUploading(1);assertThat(file.get().status()).isEqualTo("FAILED");}
    @Test void mismatchedFingerprintCannotCreateIntent(){assertThatThrownBy(()->service.claim(1,"f".repeat(64),authority,"trace")).isInstanceOf(ApiException.class);verify(repository,never()).insert(anyLong(),anyLong(),anyLong(),anyString(),any());}
    @Test void concurrentRequestCannotTakeUnexpiredLease(){claim();expect(this::claim);assertThat(task.get().attempts()).isZero();}
    @Test void expiredLeaseGetsNewTokenAndOldOwnerCannotReserveDelete(){var first=claim();Task old=task.get();task.set(new Task(old.id(),1,7,old.fingerprint(),"RUNNING",0,old.token(),NOW,null,null,NOW,NOW,null));var second=claim();assertThat(second.token()).isNotEqualTo(first.token());expect(()->service.reserveDelete(first,authority,"trace"));}
    @Test void deletionPermitsAreCumulativeAndStopAtThree(){var claim=claim();for(int i=0;i<3;i++)assertThat(service.reserveDelete(claim,authority,"trace")).isTrue();assertThat(service.reserveDelete(claim,authority,"trace")).isFalse();assertThat(task.get().attempts()).isEqualTo(3);assertThat(task.get().status()).isEqualTo("REVIEW_REQUIRED");}
    @Test void revocationAfterDeleteAttemptAuditPreventsSuccess(){
        var denied=new AtomicBoolean();Supplier<Actor> current=()->{if(denied.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");return new Actor(7,"CUSTOMER_SERVICE");};
        var claim=service.claim(1,service.detail(1,current).fingerprint(),current,"trace");
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED".equals(inv.getArgument(0)))denied.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        expect(() -> service.reserveDelete(claim,current,"trace"),ErrorCode.ACCESS_DENIED);
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("RUNNING"),eq(1),isNull(),isNull());
    }
    @Test void finalAuthorizationFailureAfterDeleteAttemptAuditIsSanitized(){
        var broken=new AtomicBoolean();Supplier<Actor> current=()->{if(broken.get())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge upload cleanup is currently unavailable.");return new Actor(7,"CUSTOMER_SERVICE");};
        var claim=service.claim(1,service.detail(1,current).fingerprint(),current,"trace");
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED".equals(inv.getArgument(0)))broken.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        expect(() -> service.reserveDelete(claim,current,"trace"),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("RUNNING"),eq(1),isNull(),isNull());
    }
    @Test void referencesAddedAfterClaimPreventNetworkPermit(){var claim=claim();when(references.hasReferences(anyLong(),anyString())).thenReturn(true);expect(()->service.validate(claim,authority));assertThat(task.get().attempts()).isZero();}
    @Test void completionHasOneAtomicMetadataStateAndActualRoleAudit(){var claim=claim();service.reserveDelete(claim,authority,"trace");service.complete(claim,"DELETE_CONFIRMED",authority,"trace");assertThat(file.get().status()).isEqualTo("DELETED");assertThat(task.get().status()).isEqualTo("COMPLETED");verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("COMPLETED"),eq(1),eq("DELETE_CONFIRMED"),isNull());}
    @Test void revocationAfterCompletionAuditPreventsSuccess(){
        var denied=new AtomicBoolean();Supplier<Actor> current=()->{if(denied.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");return new Actor(7,"CUSTOMER_SERVICE");};
        var claim=service.claim(1,service.detail(1,current).fingerprint(),current,"trace");service.reserveDelete(claim,current,"trace");
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED".equals(inv.getArgument(0)))denied.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        expect(() -> service.complete(claim,"DELETE_CONFIRMED",current,"trace"),ErrorCode.ACCESS_DENIED);
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("COMPLETED"),eq(1),eq("DELETE_CONFIRMED"),isNull());
    }
    @Test void finalAuthorizationFailureAfterCompletionAuditIsSanitized(){
        var broken=new AtomicBoolean();Supplier<Actor> current=()->{if(broken.get())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge upload cleanup is currently unavailable.");return new Actor(7,"CUSTOMER_SERVICE");};
        var claim=service.claim(1,service.detail(1,current).fingerprint(),current,"trace");service.reserveDelete(claim,current,"trace");
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED".equals(inv.getArgument(0)))broken.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        expect(() -> service.complete(claim,"DELETE_CONFIRMED",current,"trace"),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("COMPLETED"),eq(1),eq("DELETE_CONFIRMED"),isNull());
    }
    @Test void completedStateWithoutDurableReceiptCannotBeReplayed(){var claim=claim();service.complete(claim,"ABSENT_CONFIRMED",authority,"trace");expect(this::claim);}
    FileRow file(String status,LocalDateTime created,LocalDateTime deleted){return new FileRow(1,7,"synthetic","knowledge/9/2026/10/00000000-0000-0000-0000-000000000001.txt","unit.txt","text/plain",8,new byte[32],status,created,deleted);}
    String fingerprint(){return service.detail(1,authority).fingerprint();}
    Claim claim(){return service.claim(1,fingerprint(),authority,"trace");}
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable work){expect(work,ErrorCode.STATE_CONFLICT);}
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable work,ErrorCode code){assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));}
}
