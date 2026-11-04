package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

import com.example.smartmall.file.application.KnowledgeUploadFileService;
import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataAccessResourceFailureException;

class KnowledgeUploadAuditFinalAuthorityTests {
    enum Fault { REVOKE, IDENTITY, DEPENDENCY }

    @ParameterizedTest @EnumSource(Fault.class)
    void receiptAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        var fixture=new Fixture();
        fixture.afterAudit=switch(fault) {
            case REVOKE -> () -> fixture.allowed.set(false);
            case IDENTITY -> () -> fixture.actor.set(8);
            case DEPENDENCY -> () -> fixture.broken.set(true);
        };
        ErrorCode code=fault==Fault.DEPENDENCY?ErrorCode.DEPENDENCY_UNAVAILABLE:ErrorCode.ACCESS_DENIED;
        assertThatThrownBy(() -> fixture.service.register(fixture.ticket,fixture.admitted()))
                .isInstanceOf(ApiException.class).satisfies(error->{
                    assertThat(((ApiException)error).errorCode()).isEqualTo(code);
                    assertThat(error.getMessage()).doesNotContain("private SQL detail");
                });
        assertThat(fixture.audits.get()).isEqualTo(1);
        verify(fixture.files).activate(fixture.file);
        verify(fixture.jobs).insert(eq(11L),eq("KB-UNIT"),any(),eq(10L),eq(7L));
    }

    static class Fixture {
        final AtomicBoolean allowed=new AtomicBoolean(true),broken=new AtomicBoolean();
        final AtomicLong actor=new AtomicLong(7);
        final AtomicInteger audits=new AtomicInteger();
        Runnable afterAudit=()->{};
        final KnowledgeUploadFileService files=mock(KnowledgeUploadFileService.class);
        final KnowledgeVersionWriteRepository versions=mock(KnowledgeVersionWriteRepository.class);
        final KnowledgeIndexJobWriteRepository jobs=mock(KnowledgeIndexJobWriteRepository.class);
        final KnowledgeUploadFileService.FileRef file=new KnowledgeUploadFileService.FileRef(8,7,"synthetic","knowledge/9/unit.txt","unit.txt","text/plain",8,new byte[32]);
        final KnowledgeUploadRegistrationService.Ticket ticket=new KnowledgeUploadRegistrationService.Ticket(9,4,10,11,"KB-UNIT",file,"unit-trace");
        final KnowledgeUploadRegistrationService service;
        Fixture() {
            CurrentPrincipalProvider principals=()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()));
            var authorization=new KnowledgeManagementAuthorization(id->mayManage()?"PRODUCT_OPERATOR":null,principals);
            when(versions.findSource(9,true)).thenReturn(new KnowledgeVersionWriteRepository.SourceState(9,"ENABLED",4));
            when(versions.nextVersionNo(9)).thenReturn(3);
            doAnswer(inv->{audits.incrementAndGet();afterAudit.run();return null;}).when(versions).auditReceived(anyLong(),anyString(),anyString(),anyLong(),anyLong(),anyInt(),anyLong(),anyLong(),any(),anyLong());
            service=new KnowledgeUploadRegistrationService(versions,jobs,files,authorization);
        }
        KnowledgeManagementAuthorization.Manager admitted(){return new KnowledgeManagementAuthorization.Manager(7,"PRODUCT_OPERATOR");}
        boolean mayManage(){if(broken.get())throw new DataAccessResourceFailureException("private SQL detail");return allowed.get();}
    }
}
