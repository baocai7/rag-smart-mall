package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.application.EmbeddingTimeoutSettingsService;
import com.example.smartmall.admin.domain.EmbeddingTimeoutSettingsRepository;
import com.example.smartmall.shared.model.EmbeddingRequestTimeoutDefaults;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.dao.*;
import org.springframework.transaction.annotation.*;

class EmbeddingTimeoutSettingsServiceTests {
    final EmbeddingTimeoutSettingsRepository repository=mock(EmbeddingTimeoutSettingsRepository.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final EmbeddingTimeoutSettingsService service=new EmbeddingTimeoutSettingsService(repository,new EmbeddingRequestTimeoutDefaults(Duration.ofMillis(1500)),principals,new TraceIdGenerator());
    EmbeddingTimeoutSettingsRepository.Version version(int n,String json,boolean sensitive,String status){return new EmbeddingTimeoutSettingsRepository.Version(800+n,n,json,sensitive,status,Instant.parse("2026-10-26T12:00:00Z"));}
    void authorize(){when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));when(repository.mayManage(7)).thenReturn(true);}
    void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code){assertThatThrownBy(action).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(code);}
    @Test void absencePreservesPreciseDeploymentTimeoutWithoutWrites(){when(repository.active()).thenReturn(Optional.empty());assertThat(service.current()).isEqualTo(Duration.ofMillis(1500));verify(repository,never()).insert(anyInt(),anyString(),anyLong());}
    @Test void typedActiveDocumentAndHistoryAreExposedWithoutRawJson(){authorize();var v=version(2,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE");when(repository.active()).thenReturn(Optional.of(v));when(repository.history()).thenReturn(List.of(v));var s=service.read();assertThat(s.effective().requestTimeout()).isEqualTo(Duration.ofSeconds(3));assertThat(s.deploymentDefaultTimeout()).isEqualTo(Duration.ofMillis(1500));assertThat(s.effective().source()).isEqualTo("DATABASE_ACTIVE");assertThatThrownBy(()->s.history().clear()).isInstanceOf(UnsupportedOperationException.class);}
    @Test void highCachedClaimsDoNotReplaceCurrentDatabasePermission(){authorize();when(repository.mayManage(7)).thenReturn(false);code(()->service.read(),ErrorCode.ACCESS_DENIED);code(()->service.publish(0,3),ErrorCode.ACCESS_DENIED);verify(repository,never()).active();}
    @Test void anonymousCannotReadOrPublish(){when(principals.current()).thenReturn(Optional.empty());code(()->service.read(),ErrorCode.UNAUTHORIZED);code(()->service.publish(0,3),ErrorCode.UNAUTHORIZED);verifyNoInteractions(repository);}
    @Test void publicationChangesOneVersionAndAuditsTypedDurations(){authorize();when(repository.active()).thenReturn(Optional.of(version(1,"{\"requestTimeoutSeconds\":6}",false,"ACTIVE")));when(repository.retire(1)).thenReturn(true);when(repository.nextVersion()).thenReturn(2);when(repository.insert(2,"{\"requestTimeoutSeconds\":3}",7)).thenReturn(version(2,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE"));assertThat(service.publish(1,3).version()).isEqualTo(2);var order=inOrder(repository);order.verify(repository).retire(1);order.verify(repository).insert(2,"{\"requestTimeoutSeconds\":3}",7);order.verify(repository).audit(eq(7L),anyString(),eq(802L),eq("{\"requestTimeout\":\"PT6S\"}"),eq("{\"requestTimeout\":\"PT3S\"}"));}
    @Test void staleVersionAndLostRetireCasCannotInsert(){authorize();when(repository.active()).thenReturn(Optional.of(version(1,"{\"requestTimeoutSeconds\":6}",false,"ACTIVE")));code(()->service.publish(0,3),ErrorCode.STATE_CONFLICT);when(repository.retire(1)).thenReturn(false);code(()->service.publish(1,3),ErrorCode.STATE_CONFLICT);verify(repository,never()).insert(anyInt(),anyString(),anyLong());}
    @Test void initialUniqueActiveConflictIs409(){authorize();when(repository.active()).thenReturn(Optional.empty());when(repository.nextVersion()).thenReturn(1);when(repository.insert(anyInt(),anyString(),anyLong())).thenThrow(new DuplicateKeyException("synthetic"));code(()->service.publish(0,3),ErrorCode.STATE_CONFLICT);verify(repository,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
    @Test void malformedAndSensitiveActiveDocumentsFailClosed(){for(String json:List.of("{}","{\"requestTimeoutSeconds\":2}","{\"requestTimeoutSeconds\":61}","{\"requestTimeoutSeconds\":3.0}","{\"requestTimeoutSeconds\":\"3\"}","{\"requestTimeoutSeconds\":3,\"extra\":1}","{\"requestTimeoutSeconds\":3,\"requestTimeoutSeconds\":4}","{\"requestTimeoutSeconds\":3} {}")){when(repository.active()).thenReturn(Optional.of(version(1,json,false,"ACTIVE")));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);}when(repository.active()).thenReturn(Optional.of(version(1,null,true,"ACTIVE")));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test void databaseFaultDoesNotBecomeDeploymentDefault(){when(repository.active()).thenThrow(new DataAccessResourceFailureException("synthetic"));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test void currentReadIsIndependentAndPublicationIsTransactional()throws Exception{var t=EmbeddingTimeoutSettingsService.class.getMethod("current").getAnnotation(Transactional.class);assertThat(t.propagation()).isEqualTo(Propagation.REQUIRES_NEW);assertThat(t.isolation()).isEqualTo(Isolation.READ_COMMITTED);assertThat(EmbeddingTimeoutSettingsService.class.getMethod("read").getAnnotation(Transactional.class).isolation()).isEqualTo(Isolation.READ_COMMITTED);assertThat(EmbeddingTimeoutSettingsService.class.getMethod("publish",int.class,int.class).getAnnotation(Transactional.class).readOnly()).isFalse();}
    @Test void publicationBoundsAreStrictAndDeploymentPrecisionIsPreserved(){code(()->service.publish(-1,3),ErrorCode.VALIDATION_FAILED);code(()->service.publish(0,2),ErrorCode.VALIDATION_FAILED);code(()->service.publish(0,61),ErrorCode.VALIDATION_FAILED);code(()->service.publish(Integer.MAX_VALUE,3),ErrorCode.VALIDATION_FAILED);assertThatThrownBy(()->new EmbeddingRequestTimeoutDefaults(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);}
    private void prepareAuthorityRead() {
        authorize();
        var row=version(1,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE");
        when(repository.active()).thenReturn(Optional.of(row));
        when(repository.history()).thenReturn(List.of(row));
    }
    private void prepareAuthorityPublish() {
        authorize();
        when(repository.active()).thenReturn(Optional.empty());
        when(repository.nextVersion()).thenReturn(1);
        when(repository.insert(1,"{\"requestTimeoutSeconds\":3}",7)).thenReturn(version(1,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE"));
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
        when(repository.active()).thenReturn(Optional.of(version(1,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE")),Optional.of(version(2,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE")));
        code(()->service.read(),ErrorCode.STATE_CONFLICT);
    }
    @Test void publicationRechecksCurrentGrantAfterTheAuditWrite() {
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true,false);
        code(()->service.publish(0,3),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    @Test void publicationFinalDatabaseFailureIsNotSuccessful() {
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("synthetic private settings diagnostic"));
        code(()->service.publish(0,3),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    @Test void publicationCannotSwitchActorsAfterWritingAudit() {
        prepareAuthorityPublish();
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))),Optional.of(new CurrentPrincipal(8,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));
        when(repository.mayManage(8)).thenReturn(true);
        code(()->service.publish(0,3),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    @Test void successfulPublicationChecksTheCurrentGrantAfterAudit() {
        prepareAuthorityPublish();assertThat(service.publish(0,3).version()).isEqualTo(1);
        var ordered=inOrder(repository);ordered.verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());ordered.verify(repository).mayManage(7);
    }
}
