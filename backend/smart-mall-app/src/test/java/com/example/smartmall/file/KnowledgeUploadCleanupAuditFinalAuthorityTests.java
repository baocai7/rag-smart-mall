package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions;
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;
import com.example.smartmall.file.domain.*;
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository.*;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataAccessResourceFailureException;

class KnowledgeUploadCleanupAuditFinalAuthorityTests {
    enum Fault { REVOKE, IDENTITY, DEPENDENCY }

    @ParameterizedTest @EnumSource(Fault.class)
    void requestedAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        var fixture=faulted("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED",fault);
        expect(fixture,code(fault),fixture::claim);
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository).insert(anyLong(),eq(1L),eq(7L),anyString(),any());
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("PENDING"),eq(0),isNull(),isNull());
        verify(fixture.repository,never()).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED"),anyLong(),anyLong(),anyLong(),any(),any(),any(),anyInt(),any(),any());
        verify(fixture.repository,never()).save(anyLong(),anyString(),anyInt(),any(),any(),any(),any(),any(),any());
    }

    @ParameterizedTest @EnumSource(Fault.class)
    void claimedAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        var fixture=faulted("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED",fault);
        expect(fixture,code(fault),fixture::claim);
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository).insert(anyLong(),eq(1L),eq(7L),anyString(),any());
        verify(fixture.repository).save(anyLong(),eq("RUNNING"),eq(0),anyString(),any(),isNull(),isNull(),isNull(),any());
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("PENDING"),eq(0),isNull(),isNull());
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("RUNNING"),eq(0),isNull(),isNull());
    }

    @ParameterizedTest @EnumSource(Fault.class)
    void deleteAttemptAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        var fixture=faulted("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED",fault);
        Claim claim=fixture.claim();
        expect(fixture,code(fault),()->fixture.service.reserveDelete(claim,fixture.authority,"trace"));
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository).save(anyLong(),eq("RUNNING"),eq(1),anyString(),any(),isNull(),isNull(),isNull(),any());
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("RUNNING"),eq(1),isNull(),isNull());
        verify(fixture.repository,never()).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_REVIEW_REQUIRED"),anyLong(),anyLong(),anyLong(),any(),any(),any(),anyInt(),any(),any());
    }

    @ParameterizedTest @EnumSource(Fault.class)
    void reviewRequiredAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        var fixture=new Fixture("KNOWLEDGE_UPLOAD_CLEANUP_REVIEW_REQUIRED");
        Claim claim=fixture.claim();
        for(int n=0;n<3;n++)assertThat(fixture.service.reserveDelete(claim,fixture.authority,"trace")).isTrue();
        fixture.afterAudit=switch(fault) {
            case REVOKE -> () -> fixture.allowed.set(false);
            case IDENTITY -> () -> fixture.actor.set(8);
            case DEPENDENCY -> () -> fixture.broken.set(true);
        };
        expect(fixture,code(fault),()->fixture.service.reserveDelete(claim,fixture.authority,"trace"));
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository).save(anyLong(),eq("REVIEW_REQUIRED"),eq(3),isNull(),isNull(),isNull(),eq("DELETE_BUDGET_EXHAUSTED"),isNull(),any());
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_REVIEW_REQUIRED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("REVIEW_REQUIRED"),eq(3),isNull(),eq("DELETE_BUDGET_EXHAUSTED"));
    }

    @ParameterizedTest @EnumSource(Fault.class)
    void listReadThenCurrentAuthorityWithholdsPage(Fault fault) {
        var fixture=faulted("LIST",fault);
        expect(fixture,code(fault),()->fixture.service.list(null,10,fixture.authority));
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository).listOwned(eq(7L),eq("synthetic"),isNull(),eq(11));
    }

    @ParameterizedTest @EnumSource(Fault.class)
    void detailReadThenCurrentAuthorityWithholdsView(Fault fault) {
        var fixture=faulted("DETAIL",fault);
        expect(fixture,code(fault),()->fixture.service.detail(1,fixture.authority));
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository).findOwned(eq(1L),eq(7L),eq("synthetic"),eq(false));
    }

    @ParameterizedTest @EnumSource(Fault.class)
    void missingDetailRecheckPrecedesNotFound(Fault fault) {
        var fixture=faulted("MISSING_DETAIL",fault);
        expect(fixture,code(fault),()->fixture.service.detail(1,fixture.authority));
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository).findOwned(eq(1L),eq(7L),eq("synthetic"),eq(false));
        verify(fixture.repository,never()).findTask(anyLong(),anyBoolean());
    }

    @ParameterizedTest @EnumSource(Fault.class)
    void validateReadThenCurrentAuthorityWithholdsAddress(Fault fault) {
        var fixture=faulted("VALIDATE",fault);
        Claim claim=fixture.claim();
        expect(fixture,code(fault),()->fixture.service.validate(claim,fixture.authority));
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository,atLeastOnce()).findTask(eq(1L),eq(true));
    }

    @ParameterizedTest @EnumSource(Fault.class)
    void completedClaimReadThenCurrentAuthorityWithholdsView(Fault fault) {
        var fixture=new Fixture("CLAIM_COMPLETED");
        Claim claim=fixture.claim();
        fixture.service.reserveDelete(claim,fixture.authority,"trace");
        fixture.service.complete(claim,"DELETE_CONFIRMED",fixture.authority,"trace");
        fixture.audits.set(0);
        fixture.afterAudit=switch(fault) {
            case REVOKE -> () -> fixture.allowed.set(false);
            case IDENTITY -> () -> fixture.actor.set(8);
            case DEPENDENCY -> () -> fixture.broken.set(true);
        };
        expect(fixture,code(fault),()->fixture.service.claim(1,claim.fingerprint(),fixture.authority,"trace"));
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository,atLeastOnce()).findTask(eq(1L),eq(true));
    }

    @ParameterizedTest @EnumSource(Fault.class)
    void recordedCompletionReadThenCurrentAuthorityWithholdsView(Fault fault) {
        var fixture=new Fixture("COMPLETED_RECEIPT");
        Claim claim=fixture.claim();
        fixture.service.reserveDelete(claim,fixture.authority,"trace");
        fixture.service.complete(claim,"DELETE_CONFIRMED",fixture.authority,"trace");
        fixture.audits.set(0);
        fixture.afterAudit=switch(fault) {
            case REVOKE -> () -> fixture.allowed.set(false);
            case IDENTITY -> () -> fixture.actor.set(8);
            case DEPENDENCY -> () -> fixture.broken.set(true);
        };
        expect(fixture,code(fault),()->fixture.service.completedIfRecorded(claim,fixture.authority));
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository,atLeastOnce()).findTask(eq(1L),eq(false));
    }

    @ParameterizedTest @EnumSource(Fault.class)
    void completionAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        var fixture=faulted("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED",fault);
        Claim claim=fixture.claim();
        fixture.service.reserveDelete(claim,fixture.authority,"trace");
        expect(fixture,code(fault),()->fixture.service.complete(claim,"DELETE_CONFIRMED",fixture.authority,"trace"));
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.repository).markDeleted(eq(1L),any());
        verify(fixture.repository).save(anyLong(),eq("COMPLETED"),eq(1),isNull(),isNull(),eq("DELETE_CONFIRMED"),isNull(),any(),any());
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("COMPLETED"),eq(1),eq("DELETE_CONFIRMED"),isNull());
    }

    ErrorCode code(Fault fault){return fault==Fault.DEPENDENCY?ErrorCode.DEPENDENCY_UNAVAILABLE:ErrorCode.ACCESS_DENIED;}
    Fixture faulted(String watch,Fault fault){
        var fixture=new Fixture(watch);
        fixture.afterAudit=switch(fault) {
            case REVOKE -> () -> fixture.allowed.set(false);
            case IDENTITY -> () -> fixture.actor.set(8);
            case DEPENDENCY -> () -> fixture.broken.set(true);
        };
        return fixture;
    }
    void expect(Fixture fixture,ErrorCode code,org.assertj.core.api.ThrowableAssert.ThrowingCallable work){
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(error->{
            assertThat(((ApiException)error).errorCode()).isEqualTo(code);
            assertThat(error.getMessage()).doesNotContain("private SQL detail");
        });
    }

    static class Fixture {
        static final LocalDateTime NOW=LocalDateTime.of(2026,10,29,4,0);
        final AtomicBoolean allowed=new AtomicBoolean(true),broken=new AtomicBoolean();
        final AtomicLong actor=new AtomicLong(7);
        final AtomicInteger audits=new AtomicInteger();
        Runnable afterAudit=()->{};
        final KnowledgeUploadCleanupRepository repository=mock(KnowledgeUploadCleanupRepository.class);
        final KnowledgeUploadFileRepository references=mock(KnowledgeUploadFileRepository.class);
        final AtomicReference<FileRow> file=new AtomicReference<>();
        final AtomicReference<Task> task=new AtomicReference<>();
        final KnowledgeUploadCleanupTransactions service;
        final java.util.function.Supplier<Actor> authority;
        Fixture(){this("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED");}
        Fixture(String watch) {
            CurrentPrincipalProvider principals=()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()));
            var authorization=new KnowledgeManagementAuthorization(id->mayManage()?"PRODUCT_OPERATOR":null,principals);
            authority=()->{var manager=authorization.requireManager();return new Actor(manager.userId(),manager.role());};
            file.set(new FileRow(1,7,"synthetic","knowledge/9/2026/10/00000000-0000-0000-0000-000000000001.txt","unit.txt","text/plain",8,new byte[32],"FAILED",NOW.minusHours(1),null));
            when(repository.findOwned(eq(1L),eq(7L),eq("synthetic"),anyBoolean())).thenAnswer(i->{
                if("DETAIL".equals(watch)||"MISSING_DETAIL".equals(watch)){audits.incrementAndGet();afterAudit.run();return "MISSING_DETAIL".equals(watch)?null:file.get();}
                return file.get();
            });
            when(repository.listOwned(eq(7L),eq("synthetic"),nullable(Long.class),anyInt())).thenAnswer(i->{
                if("LIST".equals(watch)){audits.incrementAndGet();afterAudit.run();}
                return List.of(file.get());
            });
            when(repository.findTask(eq(1L),anyBoolean())).thenAnswer(i->{
                Task current=task.get();
                if("VALIDATE".equals(watch)&&current!=null&&"RUNNING".equals(current.status())){audits.incrementAndGet();afterAudit.run();}
                if("COMPLETED_RECEIPT".equals(watch)&&current!=null&&"COMPLETED".equals(current.status())){audits.incrementAndGet();afterAudit.run();}
                if("CLAIM_COMPLETED".equals(watch)&&current!=null&&"COMPLETED".equals(current.status())&&Boolean.TRUE.equals(i.getArgument(1))){audits.incrementAndGet();afterAudit.run();}
                return current;
            });
            when(repository.hasCompletionReceipt(anyLong(),anyLong())).thenReturn(true);
            doAnswer(i->{task.set(new Task(i.getArgument(0),1,7,i.getArgument(3),"PENDING",0,null,null,null,null,NOW,NOW,null));return null;}).when(repository).insert(anyLong(),anyLong(),anyLong(),anyString(),any());
            doAnswer(i->{Task old=task.get();task.set(new Task(old.id(),1,7,old.fingerprint(),i.getArgument(1),i.getArgument(2),i.getArgument(3),i.getArgument(4),i.getArgument(5),i.getArgument(6),old.createdAt(),i.getArgument(8),i.getArgument(7)));return null;}).when(repository).save(anyLong(),anyString(),anyInt(),any(),any(),any(),any(),any(),any());
            when(repository.markDeleted(eq(1L),any())).thenAnswer(i->{file.set(new FileRow(1,7,"synthetic","knowledge/9/2026/10/00000000-0000-0000-0000-000000000001.txt","unit.txt","text/plain",8,new byte[32],"DELETED",file.get().createdAt(),NOW));return true;});
            doAnswer(inv->{
                if(watch.equals(inv.getArgument(0))){audits.incrementAndGet();afterAudit.run();}
                return null;
            }).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
            service=new KnowledgeUploadCleanupTransactions(repository,references,new MinioProperties(true,"http://localhost:1","synthetic","synthetic-secret","synthetic"),Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
        }
        Claim claim(){return service.claim(1,service.detail(1,authority).fingerprint(),authority,"trace");}
        boolean mayManage(){if(broken.get())throw new DataAccessResourceFailureException("private SQL detail");return allowed.get();}
    }
}
