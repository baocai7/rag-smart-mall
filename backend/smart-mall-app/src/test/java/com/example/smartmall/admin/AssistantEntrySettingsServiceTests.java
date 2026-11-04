package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.application.AssistantEntrySettingsService;
import com.example.smartmall.admin.domain.AssistantEntrySettingsRepository;
import com.example.smartmall.shared.model.AssistantEntryFlags;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.dao.*;
import org.springframework.transaction.annotation.*;

class AssistantEntrySettingsServiceTests {
    final AssistantEntrySettingsRepository repository=mock(AssistantEntrySettingsRepository.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final AssistantEntrySettingsService service=new AssistantEntrySettingsService(repository,principals,new TraceIdGenerator());
    AssistantEntrySettingsRepository.Version version(int n,String json,boolean sensitive,String status){return new AssistantEntrySettingsRepository.Version(600+n,n,json,sensitive,status,Instant.parse("2026-10-26T12:00:00Z"));}
    String json(boolean chat,boolean guide,boolean guest){return "{\"aiChat\":"+chat+",\"aiGuide\":"+guide+",\"guestAiChat\":"+guest+"}";}
    void actor(){when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));when(repository.mayManage(7)).thenReturn(true);}
    void active(boolean chat,boolean guide,boolean guest){when(repository.active()).thenReturn(Optional.of(version(1,json(chat,guide,guest),false,"ACTIVE")));}
    void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable a,ErrorCode c){assertThatThrownBy(a).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(c);}
    @Test void defaultPreservesExistingChatGuideAndGuestEntry(){when(repository.active()).thenReturn(Optional.empty());when(principals.current()).thenReturn(Optional.empty());service.check(false);service.check(true);assertThat(service.capabilities()).isEqualTo(new AssistantEntryFlags(true,true,true));verify(repository,never()).insert(anyInt(),anyString(),anyLong());}
    @Test void chatAndGuideAreIndependent(){actor();active(false,true,true);code(()->service.check(false),ErrorCode.DEPENDENCY_UNAVAILABLE);service.check(true);active(true,false,true);service.check(false);code(()->service.check(true),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test void guestGateCoversBothKindsWithoutBlockingAuthenticatedUser(){active(true,true,false);when(principals.current()).thenReturn(Optional.empty());code(()->service.check(false),ErrorCode.DEPENDENCY_UNAVAILABLE);code(()->service.check(true),ErrorCode.DEPENDENCY_UNAVAILABLE);actor();service.check(false);service.check(true);}
    @Test void allFalsePublicCapabilitiesAreValidNotUnknown(){active(false,false,false);assertThat(service.capabilities()).isEqualTo(new AssistantEntryFlags(false,false,false));}
    @Test void managementUsesFreshDatabasePermission(){actor();when(repository.mayManage(7)).thenReturn(false);code(()->service.read(),ErrorCode.ACCESS_DENIED);code(()->service.publish(0,new AssistantEntryFlags(false,false,false)),ErrorCode.ACCESS_DENIED);verify(repository,never()).active();}
    @Test void anonymousCannotManageButCanReadPublicProjection(){when(principals.current()).thenReturn(Optional.empty());when(repository.active()).thenReturn(Optional.empty());code(()->service.read(),ErrorCode.UNAUTHORIZED);code(()->service.publish(0,new AssistantEntryFlags(false,false,false)),ErrorCode.UNAUTHORIZED);assertThat(service.capabilities()).isEqualTo(new AssistantEntryFlags(true,true,true));}
    @Test void publicationRetiresAndAuditsExactBooleans(){actor();active(true,true,true);when(repository.retire(1)).thenReturn(true);when(repository.nextVersion()).thenReturn(2);when(repository.insert(2,json(false,true,false),7)).thenReturn(version(2,json(false,true,false),false,"ACTIVE"));assertThat(service.publish(1,new AssistantEntryFlags(false,true,false)).flags()).isEqualTo(new AssistantEntryFlags(false,true,false));var o=inOrder(repository);o.verify(repository).retire(1);o.verify(repository).insert(2,json(false,true,false),7);o.verify(repository).audit(eq(7L),anyString(),eq(602L),eq(json(true,true,true)),eq(json(false,true,false)));}
    @Test void staleOrRacedVersionDoesNotInsert(){actor();active(true,true,true);code(()->service.publish(0,new AssistantEntryFlags(true,true,true)),ErrorCode.STATE_CONFLICT);when(repository.retire(1)).thenReturn(false);code(()->service.publish(1,new AssistantEntryFlags(true,true,true)),ErrorCode.STATE_CONFLICT);verify(repository,never()).insert(anyInt(),anyString(),anyLong());}
    @Test void concurrentFirstVersionConflictIs409(){actor();when(repository.active()).thenReturn(Optional.empty());when(repository.nextVersion()).thenReturn(1);when(repository.insert(anyInt(),anyString(),anyLong())).thenThrow(new DuplicateKeyException("synthetic"));code(()->service.publish(0,new AssistantEntryFlags(true,true,true)),ErrorCode.STATE_CONFLICT);verify(repository,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
    @Test void malformedSensitiveAndWrongTypesFailClosed(){for(String s:List.of("{}","{\"aiChat\":1,\"aiGuide\":true,\"guestAiChat\":true}","{\"aiChat\":\"false\",\"aiGuide\":true,\"guestAiChat\":true}",json(true,true,true)+" {}",json(true,true,true).replace("{","{\"aiChat\":false,"),json(true,true,true).replace("{","{\"other\":true,"))){when(repository.active()).thenReturn(Optional.of(version(1,s,false,"ACTIVE")));code(()->service.capabilities(),ErrorCode.DEPENDENCY_UNAVAILABLE);}when(repository.active()).thenReturn(Optional.of(version(1,null,true,"ACTIVE")));code(()->service.capabilities(),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test void databaseFailureDoesNotBecomeDefaultsOrFalseSuccess(){when(repository.active()).thenThrow(new DataAccessResourceFailureException("synthetic"));code(()->service.capabilities(),ErrorCode.DEPENDENCY_UNAVAILABLE);code(()->service.check(false),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test void invalidExpectedVersionIsRejectedBeforeDatabase(){code(()->service.publish(-1,new AssistantEntryFlags(true,true,true)),ErrorCode.VALIDATION_FAILED);code(()->service.publish(Integer.MAX_VALUE,new AssistantEntryFlags(true,true,true)),ErrorCode.VALIDATION_FAILED);verifyNoInteractions(repository);}
    @Test void gateAndPublicProjectionUseIndependentCurrentReads()throws Exception{for(var m:List.of(AssistantEntrySettingsService.class.getMethod("check",boolean.class),AssistantEntrySettingsService.class.getMethod("capabilities"))){var t=m.getAnnotation(Transactional.class);assertThat(t.propagation()).isEqualTo(Propagation.REQUIRES_NEW);assertThat(t.isolation()).isEqualTo(Isolation.READ_COMMITTED);}}
    @Test void administrationReturnsImmutableHistory(){actor();active(true,true,true);when(repository.history()).thenReturn(List.of(version(1,json(true,true,true),false,"ACTIVE")));assertThat(service.read().history()).hasSize(1);assertThatThrownBy(()->service.read().history().clear()).isInstanceOf(UnsupportedOperationException.class);}
    private void prepareAuthorityRead() {
        actor();
        var row=version(1,"{\"aiChat\":true,\"aiGuide\":true,\"guestAiChat\":true}",false,"ACTIVE");
        when(repository.active()).thenReturn(Optional.of(row));
        when(repository.history()).thenReturn(List.of(row));
    }
    private void prepareAuthorityPublish() {
        actor();
        when(repository.active()).thenReturn(Optional.empty());
        when(repository.nextVersion()).thenReturn(1);
        when(repository.insert(1,"{\"aiChat\":true,\"aiGuide\":true,\"guestAiChat\":true}",7)).thenReturn(version(1,"{\"aiChat\":true,\"aiGuide\":true,\"guestAiChat\":true}",false,"ACTIVE"));
    }
    @Test void managementReadWithholdsSnapshotAfterCurrentGrantRevocation() {
        prepareAuthorityRead();when(repository.mayManage(7)).thenReturn(true,false);
        code(()->service.read(),ErrorCode.ACCESS_DENIED);verify(repository).history();
    }
    @Test void managementReadFinalDatabaseFailureIsNotAReadableSnapshot() {
        prepareAuthorityRead();when(repository.mayManage(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("synthetic private settings diagnostic"));
        code(()->service.read(),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(repository).history();
    }
    @Test void managementReadPinsTheOriginalActorThroughItsLastCheck() {
        prepareAuthorityRead();
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))),Optional.of(new CurrentPrincipal(8,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));
        when(repository.mayManage(8)).thenReturn(true);
        code(()->service.read(),ErrorCode.ACCESS_DENIED);
    }
    @Test void managementReadRejectsAChangedActiveDocumentRatherThanMixingHistory() {
        prepareAuthorityRead();
        when(repository.active()).thenReturn(Optional.of(version(1,"{\"aiChat\":true,\"aiGuide\":true,\"guestAiChat\":true}",false,"ACTIVE")),Optional.of(version(2,"{\"aiChat\":true,\"aiGuide\":true,\"guestAiChat\":true}",false,"ACTIVE")));
        code(()->service.read(),ErrorCode.STATE_CONFLICT);
    }
    @Test void publicationRechecksCurrentGrantAfterTheAuditWrite() {
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true,false);
        code(()->service.publish(0,new AssistantEntryFlags(true,true,true)),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    @Test void publicationFinalDatabaseFailureIsNotSuccessful() {
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("synthetic private settings diagnostic"));
        code(()->service.publish(0,new AssistantEntryFlags(true,true,true)),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    @Test void publicationCannotSwitchActorsAfterWritingAudit() {
        prepareAuthorityPublish();
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))),Optional.of(new CurrentPrincipal(8,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));
        when(repository.mayManage(8)).thenReturn(true);
        code(()->service.publish(0,new AssistantEntryFlags(true,true,true)),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    @Test void successfulPublicationChecksTheCurrentGrantAfterAudit() {
        prepareAuthorityPublish();assertThat(service.publish(0,new AssistantEntryFlags(true,true,true)).version()).isEqualTo(1);
        var ordered=inOrder(repository);ordered.verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());ordered.verify(repository).mayManage(7);
    }

}
