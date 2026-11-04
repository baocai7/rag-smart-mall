package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.example.smartmall.file.application.KnowledgeUploadFileService;
import com.example.smartmall.knowledge.application.*;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import org.junit.jupiter.api.*;

class KnowledgeUploadRegistrationServiceTests {
    final KnowledgeVersionWriteRepository versions=mock(KnowledgeVersionWriteRepository.class);
    final KnowledgeIndexJobWriteRepository jobs=mock(KnowledgeIndexJobWriteRepository.class);
    final KnowledgeUploadFileService files=mock(KnowledgeUploadFileService.class);
    final KnowledgeManagementAuthorization authorization=mock(KnowledgeManagementAuthorization.class);
    final KnowledgeManagementAuthorization.Manager actor=new KnowledgeManagementAuthorization.Manager(7,"CUSTOMER_SERVICE");
    final KnowledgeUploadRegistrationService service=new KnowledgeUploadRegistrationService(versions,jobs,files,authorization);
    final KnowledgeUploadFileService.FileRef file=new KnowledgeUploadFileService.FileRef(8,7,"synthetic","knowledge/9/unit.txt","unit.txt","text/plain",8,new byte[32]);
    final KnowledgeUploadRegistrationService.Ticket ticket=new KnowledgeUploadRegistrationService.Ticket(9,4,10,11,"KB-UNIT",file,"unit-trace");
    @BeforeEach void setup(){when(authorization.recheck(actor)).thenReturn(actor);when(versions.findSource(9,true)).thenReturn(new KnowledgeVersionWriteRepository.SourceState(9,"ENABLED",4));when(versions.nextVersionNo(9)).thenReturn(3);}
    @Test void stageCapturesSourceVersionAndOwnedFile(){var ticket=service.stage(9,actor,file,"trace");assertThat(ticket.sourceVersion()).isEqualTo(4);assertThat(ticket.file()).isSameAs(file);verify(files).stage(file);}
    @Test void finalRegistrationActivatesAndAuditsUnderSameCallerTransaction(){var result=service.register(ticket,actor);assertThat(result.versionNo()).isEqualTo(3);var order=inOrder(files,versions,jobs,authorization);order.verify(files).activate(file);order.verify(versions).insert(eq(10L),eq(9L),eq(3),eq(8L),any());order.verify(jobs).insert(eq(11L),eq("KB-UNIT"),any(),eq(10L),eq(7L));order.verify(authorization).recheck(actor);order.verify(versions).auditReceived(eq(7L),eq("CUSTOMER_SERVICE"),eq("unit-trace"),eq(9L),eq(10L),eq(3),eq(8L),eq(11L),any(),eq(8L));order.verify(authorization).recheck(actor);}
    @Test void sourceChangeDuringUploadPreventsActivation(){when(versions.findSource(9,true)).thenReturn(new KnowledgeVersionWriteRepository.SourceState(9,"ENABLED",5));expect(() -> service.register(ticket,actor),ErrorCode.STATE_CONFLICT);verifyNoInteractions(files,jobs);}
    @Test void disabledSourceCannotReceiveFile(){when(versions.findSource(9,true)).thenReturn(new KnowledgeVersionWriteRepository.SourceState(9,"DISABLED",4));expect(() -> service.register(ticket,actor),ErrorCode.STATE_CONFLICT);verifyNoInteractions(files,jobs);}
    @Test void duplicateAfterStagingCannotCreateSecondVersion(){when(versions.contentHashExists(eq(9L),any())).thenReturn(true);expect(() -> service.register(ticket,actor),ErrorCode.STATE_CONFLICT);verifyNoInteractions(files,jobs);}
    @Test void postWriteRevocationPreventsSuccessAudit(){when(authorization.recheck(actor)).thenReturn(actor).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));expect(() -> service.register(ticket,actor),ErrorCode.ACCESS_DENIED);verify(jobs).insert(anyLong(),anyString(),any(),anyLong(),anyLong());verify(versions,never()).auditReceived(anyLong(),anyString(),anyString(),anyLong(),anyLong(),anyInt(),anyLong(),anyLong(),any(),anyLong());}
    @Test void revocationDuringReceiptAuditPreventsSuccess(){when(authorization.recheck(actor)).thenReturn(actor).thenReturn(actor).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));expect(() -> service.register(ticket,actor),ErrorCode.ACCESS_DENIED);verify(versions).auditReceived(eq(7L),eq("CUSTOMER_SERVICE"),eq("unit-trace"),eq(9L),eq(10L),eq(3),eq(8L),eq(11L),any(),eq(8L));}
    @Test void finalAuthorizationFailureAfterReceiptAuditIsSanitized(){when(authorization.recheck(actor)).thenReturn(actor).thenReturn(actor).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge management is currently unavailable."));expect(() -> service.register(ticket,actor),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(versions).auditReceived(anyLong(),anyString(),anyString(),anyLong(),anyLong(),anyInt(),anyLong(),anyLong(),any(),anyLong());}
    @Test void recoveredReceiptUsesAssignedVersionNotCurrentMaximum(){when(files.activeOwned(file)).thenReturn(true);when(versions.registered(eq(10L),eq(9L),eq(8L),eq(11L),eq(7L),any(),eq("unit-trace"))).thenReturn(true);when(versions.receivedVersionNo(10)).thenReturn(3);assertThat(service.committed(ticket).versionNo()).isEqualTo(3);verify(versions,never()).nextVersionNo(anyLong());}
    @Test void activeFileWithoutMatchingReceiptIsNotReportedAsCommitted(){when(files.activeOwned(file)).thenReturn(true);assertThat(service.committed(ticket)).isNull();verify(versions,never()).receivedVersionNo(anyLong());}
    @Test void missingPreflightThenCurrentGrantRevocationIsDeniedNotNotFound(){
        var after=new java.util.concurrent.atomic.AtomicBoolean();
        when(versions.findSource(9,false)).thenAnswer(i->{after.set(true);return null;});
        when(authorization.recheck(actor)).thenAnswer(i->{if(after.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");return actor;});
        expect(()->service.preflight(9,actor),ErrorCode.ACCESS_DENIED);verifyNoInteractions(files);
    }
    @Test void missingPreflightWhenStillAuthorizedIsNotFound(){
        when(versions.findSource(9,false)).thenReturn(null);
        expect(()->service.preflight(9,actor),ErrorCode.RESOURCE_NOT_FOUND);verifyNoInteractions(files);
    }
    @Test void missingPreflightKeepsOriginalNotFoundMessage(){
        when(versions.findSource(9,false)).thenReturn(null);
        assertThatThrownBy(()->service.preflight(9,actor)).isInstanceOf(ApiException.class)
                .hasMessage("Knowledge source was not found.");
    }
    @Test void missingStageThenCurrentGrantRevocationIsDeniedNotNotFound(){
        var after=new java.util.concurrent.atomic.AtomicBoolean();
        when(versions.findSource(9,true)).thenAnswer(i->{after.set(true);return null;});
        when(authorization.recheck(actor)).thenAnswer(i->{if(after.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");return actor;});
        expect(()->service.stage(9,actor,file,"trace"),ErrorCode.ACCESS_DENIED);verifyNoInteractions(files);
    }
    @Test void missingRegisterThenCurrentGrantRevocationIsDeniedNotNotFound(){
        var after=new java.util.concurrent.atomic.AtomicBoolean();
        when(versions.findSource(9,true)).thenAnswer(i->{after.set(true);return null;});
        when(authorization.recheck(actor)).thenAnswer(i->{if(after.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");return actor;});
        expect(()->service.register(ticket,actor),ErrorCode.ACCESS_DENIED);verifyNoInteractions(files,jobs);
    }
    @Test void missingPreflightThenAuthorizationLookupFailureIsUnavailable(){
        var after=new java.util.concurrent.atomic.AtomicBoolean();
        when(versions.findSource(9,false)).thenAnswer(i->{after.set(true);return null;});
        when(authorization.recheck(actor)).thenAnswer(i->{if(after.get())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge management is currently unavailable.");return actor;});
        expect(()->service.preflight(9,actor),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    @Test void foundPreflightDoesNotTouchFiles(){
        when(versions.findSource(9,false)).thenReturn(new KnowledgeVersionWriteRepository.SourceState(9,"ENABLED",4));
        service.preflight(9,actor);verifyNoInteractions(files);
    }
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code){assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(code));}
}
