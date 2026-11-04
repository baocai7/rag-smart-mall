package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.application.ModelBudgetSettingsService;
import com.example.smartmall.admin.domain.ModelBudgetSettingsRepository;
import com.example.smartmall.shared.model.ModelCallBudgetLimits;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.dao.*;
import org.springframework.transaction.annotation.*;

class ModelBudgetSettingsServiceTests {
    final ModelBudgetSettingsRepository repository=mock(ModelBudgetSettingsRepository.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final ModelBudgetSettingsService service=new ModelBudgetSettingsService(repository,new ModelCallBudgetLimits(200,1000),principals,new TraceIdGenerator());
    ModelBudgetSettingsRepository.Version version(int n,String json,boolean sensitive,String status) {
        return new ModelBudgetSettingsRepository.Version(900+n,n,json,sensitive,status,Instant.parse("2026-10-26T12:00:00Z"));
    }
    void authorize() {when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));when(repository.mayManage(7)).thenReturn(true);}
    void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(code);
    }
    @Test void absenceUsesDeploymentDefaultsWithoutWriting() {
        when(repository.active()).thenReturn(Optional.empty());
        assertThat(service.current()).isEqualTo(new ModelCallBudgetLimits(200,1000));
        verify(repository,never()).insert(anyInt(),anyString(),anyLong());
    }
    @Test void readsTypedEffectiveAndBoundedHistory() {
        authorize();var v=version(2,"{\"chatCalls\":0,\"embeddingCalls\":7}",false,"ACTIVE");
        when(repository.active()).thenReturn(Optional.of(v));when(repository.history()).thenReturn(List.of(v));
        var result=service.read();assertThat(result.effective().version()).isEqualTo(2);assertThat(result.effective().source()).isEqualTo("DATABASE_ACTIVE");
        assertThat(result.effective().limits()).isEqualTo(new ModelCallBudgetLimits(0,7));assertThat(result.history()).hasSize(1);
        assertThatThrownBy(()->result.history().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    @Test void databaseAuthorizationIsRequiredEvenWithHighClaims() {
        authorize();when(repository.mayManage(7)).thenReturn(false);
        code(()->service.publish(0,new ModelCallBudgetLimits(1,2)),ErrorCode.ACCESS_DENIED);
        code(()->service.read(),ErrorCode.ACCESS_DENIED);verify(repository,never()).active();
    }
    @Test void anonymousCannotReadOrPublish() {
        when(principals.current()).thenReturn(Optional.empty());
        code(()->service.read(),ErrorCode.UNAUTHORIZED);code(()->service.publish(0,new ModelCallBudgetLimits(1,2)),ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(repository);
    }
    @Test void publicationRetiresExpectedVersionAndAuditsOnlyTypedValues() {
        authorize();when(repository.active()).thenReturn(Optional.of(version(1,"{\"chatCalls\":200,\"embeddingCalls\":1000}",false,"ACTIVE")));
        when(repository.retire(1)).thenReturn(true);when(repository.nextVersion()).thenReturn(2);
        when(repository.insert(eq(2),anyString(),eq(7L))).thenReturn(version(2,"{\"chatCalls\":3,\"embeddingCalls\":4}",false,"ACTIVE"));
        assertThat(service.publish(1,new ModelCallBudgetLimits(3,4)).version()).isEqualTo(2);
        var order=inOrder(repository);order.verify(repository).retire(1);order.verify(repository).insert(2,"{\"chatCalls\":3,\"embeddingCalls\":4}",7);
        order.verify(repository).audit(eq(7L),anyString(),eq(902L),eq("{\"chatCalls\":200,\"embeddingCalls\":1000}"),eq("{\"chatCalls\":3,\"embeddingCalls\":4}"));
    }
    @Test void staleVersionAndLostCasCannotPublish() {
        authorize();when(repository.active()).thenReturn(Optional.of(version(1,"{\"chatCalls\":2,\"embeddingCalls\":3}",false,"ACTIVE")));
        code(()->service.publish(0,new ModelCallBudgetLimits(1,1)),ErrorCode.STATE_CONFLICT);
        when(repository.retire(1)).thenReturn(false);code(()->service.publish(1,new ModelCallBudgetLimits(1,1)),ErrorCode.STATE_CONFLICT);
        verify(repository,never()).insert(anyInt(),anyString(),anyLong());
    }
    @Test void concurrentFirstVersionConstraintConflictIsReportedAs409() {
        authorize();when(repository.active()).thenReturn(Optional.empty());when(repository.nextVersion()).thenReturn(1);
        when(repository.insert(anyInt(),anyString(),anyLong())).thenThrow(new DuplicateKeyException("synthetic"));
        code(()->service.publish(0,new ModelCallBudgetLimits(1,1)),ErrorCode.STATE_CONFLICT);
        verify(repository,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
    }
    @Test void malformedOrSensitiveActiveValuesFailClosed() {
        for(String json:List.of("{}","{\"chatCalls\":-1,\"embeddingCalls\":1}","{\"chatCalls\":1.0,\"embeddingCalls\":1}","{\"chatCalls\":\"1\",\"embeddingCalls\":1}","{\"chatCalls\":1,\"chatCalls\":2,\"embeddingCalls\":1}","{\"chatCalls\":1,\"embeddingCalls\":1,\"extra\":1}","{\"chatCalls\":1,\"embeddingCalls\":1} {}")) {
            when(repository.active()).thenReturn(Optional.of(version(1,json,false,"ACTIVE")));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        when(repository.active()).thenReturn(Optional.of(version(1,null,true,"ACTIVE")));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    @Test void databaseFaultCannotBeDisguisedAsDefaults() {
        when(repository.active()).thenThrow(new DataAccessResourceFailureException("synthetic"));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    @Test void currentReadHasIndependentTransactionAndPublicationRollsBackRuntimeErrors()throws Exception {
        var current=ModelBudgetSettingsService.class.getMethod("current").getAnnotation(Transactional.class);
        assertThat(current.propagation()).isEqualTo(Propagation.REQUIRES_NEW);assertThat(current.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        var publish=ModelBudgetSettingsService.class.getMethod("publish",int.class,ModelCallBudgetLimits.class).getAnnotation(Transactional.class);
        assertThat(publish.readOnly()).isFalse();assertThat(publish.isolation()).isEqualTo(Isolation.READ_COMMITTED);
    }
    @Test void invalidExpectedVersionAndLimitsAreRejected() {
        code(()->service.publish(-1,new ModelCallBudgetLimits(1,1)),ErrorCode.VALIDATION_FAILED);
        code(()->service.publish(Integer.MAX_VALUE,new ModelCallBudgetLimits(1,1)),ErrorCode.VALIDATION_FAILED);
        assertThatThrownBy(()->new ModelCallBudgetLimits(-1,1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new ModelCallBudgetLimits(1,1000001)).isInstanceOf(IllegalArgumentException.class);
    }
    private void prepareAuthorityRead() {
        authorize();
        var row=version(1,"{\"chatCalls\":7,\"embeddingCalls\":11}",false,"ACTIVE");
        when(repository.active()).thenReturn(Optional.of(row));
        when(repository.history()).thenReturn(List.of(row));
    }
    private void prepareAuthorityPublish() {
        authorize();
        when(repository.active()).thenReturn(Optional.empty());
        when(repository.nextVersion()).thenReturn(1);
        when(repository.insert(1,"{\"chatCalls\":7,\"embeddingCalls\":11}",7)).thenReturn(version(1,"{\"chatCalls\":7,\"embeddingCalls\":11}",false,"ACTIVE"));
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
        when(repository.active()).thenReturn(Optional.of(version(1,"{\"chatCalls\":7,\"embeddingCalls\":11}",false,"ACTIVE")),Optional.of(version(2,"{\"chatCalls\":7,\"embeddingCalls\":11}",false,"ACTIVE")));
        code(()->service.read(),ErrorCode.STATE_CONFLICT);
    }
    @Test void publicationRechecksCurrentGrantAfterTheAuditWrite() {
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true,false);
        code(()->service.publish(0,new ModelCallBudgetLimits(7,11)),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    @Test void publicationFinalDatabaseFailureIsNotSuccessful() {
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("synthetic private settings diagnostic"));
        code(()->service.publish(0,new ModelCallBudgetLimits(7,11)),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    @Test void publicationCannotSwitchActorsAfterWritingAudit() {
        prepareAuthorityPublish();
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))),Optional.of(new CurrentPrincipal(8,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));
        when(repository.mayManage(8)).thenReturn(true);
        code(()->service.publish(0,new ModelCallBudgetLimits(7,11)),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    @Test void successfulPublicationChecksTheCurrentGrantAfterAudit() {
        prepareAuthorityPublish();assertThat(service.publish(0,new ModelCallBudgetLimits(7,11)).version()).isEqualTo(1);
        var ordered=inOrder(repository);ordered.verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());ordered.verify(repository).mayManage(7);
    }

}
