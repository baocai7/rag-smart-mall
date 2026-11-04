package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.knowledge.application.KnowledgeSourceWriteService;
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
import com.example.smartmall.knowledge.domain.KnowledgeSourceWriteRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.*;

class KnowledgeSourceStatusServiceTests {

    private final KnowledgeSourceWriteRepository repository = mock(KnowledgeSourceWriteRepository.class);
    private final KnowledgeManagementAuthorization authorization=mock(KnowledgeManagementAuthorization.class);
    private final KnowledgeManagementAuthorization.Manager actor=new KnowledgeManagementAuthorization.Manager(7,"PRODUCT_OPERATOR");
    private final KnowledgeSourceWriteService service = new KnowledgeSourceWriteService(repository,authorization,new TraceIdGenerator(),Clock.fixed(Instant.parse("2026-10-28T12:00:00Z"),ZoneOffset.UTC));
    @BeforeEach void authority() {when(authorization.requireManager()).thenReturn(actor);when(authorization.recheck(any())).thenReturn(actor);}

    @Test
    void togglesStatusWithOptimisticVersion() {
        KnowledgeSourceSummary current = source("ENABLED", 4);
        KnowledgeSourceSummary updated = source("DISABLED", 5);
        when(repository.findById(12L)).thenReturn(current, updated);
        when(repository.updateStatus(12L, "DISABLED", 4)).thenReturn(true);

        assertThat(service.updateStatus(12L, "disabled", 4)).isSameAs(updated);
        verify(repository).updateStatus(12L, "DISABLED", 4);
        verify(repository).failUnfinishedIndexJobs(eq(12L), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsSameStatusAndInvalidStatusBeforeWriting() {
        when(repository.findById(12L)).thenReturn(source("ENABLED", 4));

        assertThatThrownBy(() -> service.updateStatus(12L, "enabled", 4))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
        assertThatThrownBy(() -> service.updateStatus(12L, "ARCHIVED", 4))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void rejectsStaleVersion() {
        when(repository.findById(12L)).thenReturn(source("ENABLED", 5));

        assertThatThrownBy(() -> service.updateStatus(12L, "DISABLED", 4))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }

    @Test void sourceCreationUsesCurrentActorAndAuditsNormalizedResult() {
        when(repository.findById(anyLong())).thenAnswer(i -> new KnowledgeSourceSummary(i.getArgument(0),"DOCS",null,"MANUAL","Docs",null,"ENABLED",0,0,null,null));
        var result=service.create(" docs ",null,"manual"," Docs "," ");
        verify(repository).insert(result.id(),"DOCS",null,"MANUAL","Docs",null,7);
        verify(repository).auditSource(eq(7L),eq("PRODUCT_OPERATOR"),anyString(),eq("KNOWLEDGE_SOURCE_CREATED"),isNull(),eq(result));
    }
    @Test void metadataUpdateAuditsPriorAndCurrentVersions() {
        var before=source("ENABLED",4);var after=source("ENABLED",5);
        when(repository.findById(12)).thenReturn(before,after);
        when(repository.updateMetadata(12,"FAQ","Title",null,4)).thenReturn(true);
        assertThat(service.updateMetadata(12,"faq"," Title ",null,4)).isSameAs(after);
        verify(repository).auditSource(eq(7L),eq("PRODUCT_OPERATOR"),anyString(),eq("KNOWLEDGE_SOURCE_METADATA_UPDATED"),eq(before),eq(after));
    }
    @Test void receivedVersionStillBlocksProductRebinding() {
        when(repository.findById(12)).thenReturn(source("ENABLED",4));when(repository.hasVersion(12)).thenReturn(true);
        expect(() -> service.updateProduct(12,null,4),ErrorCode.BUSINESS_RULE_VIOLATION);
        verify(repository,never()).updateProduct(anyLong(),any(),anyInt());
    }
    @Test void auditFailurePropagatesAsSanitizedDependencyFailure() {
        when(repository.findById(12)).thenReturn(source("ENABLED",4),source("DISABLED",5));
        when(repository.updateStatus(12,"DISABLED",4)).thenReturn(true);
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"))
                .when(repository).auditSource(anyLong(),anyString(),anyString(),anyString(),any(),any());
        expect(() -> service.updateStatus(12,"DISABLED",4),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).failUnfinishedIndexJobs(eq(12L),any());
    }
    @Test void postWriteRevocationPreventsAudit() {
        when(repository.findById(12)).thenReturn(source("ENABLED",4),source("DISABLED",5));
        when(repository.updateStatus(12,"DISABLED",4)).thenReturn(true);
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current authority required."));
        expect(() -> service.updateStatus(12,"DISABLED",4),ErrorCode.ACCESS_DENIED);
        verify(repository,never()).auditSource(anyLong(),anyString(),anyString(),anyString(),any(),any());
    }
    @ParameterizedTest @ValueSource(strings={"product","metadata","status"})
    void versionOverflowStopsBeforeTargetRead(String action) {
        expect(() -> act(action,Integer.MAX_VALUE),ErrorCode.VALIDATION_FAILED);
        verify(repository,never()).findById(anyLong());
    }
    @ParameterizedTest @ValueSource(strings={"create","product","metadata","status"})
    void currentAuthorityIsRequiredForEveryWrite(String action) {
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current authority required."));
        expect(() -> act(action,4),ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository);
    }
    @Test void invalidCreateCodeIsRejectedBeforeAuthorization() {
        expect(() -> service.create("???", null, "MANUAL", "Docs", null), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verifyNoInteractions(repository);
    }
    @Test void invalidCreateTitleIsRejectedBeforeAuthorization() {
        expect(() -> service.create("DOCS", null, "MANUAL", "", null), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verifyNoInteractions(repository);
    }
    @Test void invalidCreateTypeIsRejectedBeforeAuthorization() {
        expect(() -> service.create("DOCS", null, "UNKNOWN", "Docs", null), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verifyNoInteractions(repository);
    }
    @Test void invalidCreateProductIdIsRejectedBeforeAuthorization() {
        expect(() -> service.create("DOCS", "0", "MANUAL", "Docs", null), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verifyNoInteractions(repository);
    }
    @Test void createThenCurrentGrantRevocationRollsBackInsert() {
        when(repository.findById(anyLong())).thenAnswer(i -> new KnowledgeSourceSummary(
                i.getArgument(0), "DOCS", null, "MANUAL", "Docs", null, "ENABLED", 0, 0, null, null));
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required."));
        expect(() -> service.create("DOCS", null, "MANUAL", "Docs", null), ErrorCode.ACCESS_DENIED);
        verify(repository).insert(anyLong(), eq("DOCS"), isNull(), eq("MANUAL"), eq("Docs"), isNull(), eq(7L));
        verify(repository, never()).auditSource(anyLong(), anyString(), anyString(), anyString(), any(), any());
    }
    @Test void missingCreateProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.productAvailable(12)).thenAnswer(i -> { after.set(true); return false; });
        when(authorization.recheck(actor)).thenAnswer(i -> {
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            return actor;
        });
        expect(() -> service.create("DOCS", "12", "MANUAL", "Docs", null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insert(anyLong(), anyString(), any(), anyString(), anyString(), any(), anyLong());
    }
    @Test void createProductLookupFailureIsSanitized() {
        when(repository.productAvailable(12)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        expect(() -> service.create("DOCS", "12", "MANUAL", "Docs", null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).insert(anyLong(), anyString(), any(), anyString(), anyString(), any(), anyLong());
    }
    @Test void invalidUpdateMetadataTypeIsRejectedBeforeAuthorization() {
        expect(() -> service.updateMetadata(12, "UNKNOWN", "Docs", null, 4), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verify(repository, never()).findById(anyLong());
    }
    @Test void invalidUpdateMetadataTitleIsRejectedBeforeAuthorization() {
        expect(() -> service.updateMetadata(12, "MANUAL", "", null, 4), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verify(repository, never()).findById(anyLong());
    }
    @Test void invalidUpdateMetadataVersionIsRejectedBeforeAuthorization() {
        expect(() -> service.updateMetadata(12, "MANUAL", "Docs", null, Integer.MAX_VALUE), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verify(repository, never()).findById(anyLong());
    }
    @Test void updateMetadataThenCurrentGrantRevocationRollsBackWrite() {
        var before = source("ENABLED", 4);
        var after = source("ENABLED", 5);
        when(repository.findById(12)).thenReturn(before, after);
        when(repository.updateMetadata(12, "FAQ", "Title", null, 4)).thenReturn(true);
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required."));
        expect(() -> service.updateMetadata(12, "faq", " Title ", null, 4), ErrorCode.ACCESS_DENIED);
        verify(repository).updateMetadata(12, "FAQ", "Title", null, 4);
        verify(repository, never()).auditSource(anyLong(), anyString(), anyString(), anyString(), any(), any());
    }
    @Test void missingUpdateMetadataThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findById(12)).thenAnswer(i -> { after.set(true); return null; });
        when(authorization.recheck(actor)).thenAnswer(i -> {
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            return actor;
        });
        expect(() -> service.updateMetadata(12, "MANUAL", "Docs", null, 4), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateMetadata(anyLong(), anyString(), anyString(), any(), anyInt());
    }
    @Test void receivedVersionThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findById(12)).thenReturn(source("ENABLED", 4));
        when(repository.hasVersion(12)).thenAnswer(i -> { after.set(true); return true; });
        when(authorization.recheck(actor)).thenAnswer(i -> {
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            return actor;
        });
        expect(() -> service.updateMetadata(12, "MANUAL", "Docs", null, 4), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateMetadata(anyLong(), anyString(), anyString(), any(), anyInt());
    }
    @Test void updateMetadataLookupFailureIsSanitized() {
        when(repository.findById(12)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        expect(() -> service.updateMetadata(12, "MANUAL", "Docs", null, 4), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).updateMetadata(anyLong(), anyString(), anyString(), any(), anyInt());
    }
    @Test void invalidUpdateProductIdIsRejectedBeforeAuthorization() {
        expect(() -> service.updateProduct(12, "0", 4), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verify(repository, never()).findById(anyLong());
    }
    @Test void invalidUpdateProductVersionIsRejectedBeforeAuthorization() {
        expect(() -> service.updateProduct(12, null, Integer.MAX_VALUE), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verify(repository, never()).findById(anyLong());
    }
    @Test void updateProductThenCurrentGrantRevocationRollsBackWrite() {
        var before = source("ENABLED", 4);
        var after = source("ENABLED", 5);
        when(repository.findById(12)).thenReturn(before, after);
        when(repository.updateProduct(12, null, 4)).thenReturn(true);
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required."));
        expect(() -> service.updateProduct(12, null, 4), ErrorCode.ACCESS_DENIED);
        verify(repository).updateProduct(12, null, 4);
        verify(repository, never()).auditSource(anyLong(), anyString(), anyString(), anyString(), any(), any());
    }
    @Test void missingUpdateProductSourceThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findById(12)).thenAnswer(i -> { after.set(true); return null; });
        when(authorization.recheck(actor)).thenAnswer(i -> {
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            return actor;
        });
        expect(() -> service.updateProduct(12, null, 4), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateProduct(anyLong(), any(), anyInt());
    }
    @Test void missingUpdateProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findById(12)).thenReturn(source("ENABLED", 4));
        when(repository.productAvailable(99)).thenAnswer(i -> { after.set(true); return false; });
        when(authorization.recheck(actor)).thenAnswer(i -> {
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            return actor;
        });
        expect(() -> service.updateProduct(12, "99", 4), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateProduct(anyLong(), any(), anyInt());
    }
    @Test void receivedProductVersionThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findById(12)).thenReturn(source("ENABLED", 4));
        when(repository.hasVersion(12)).thenAnswer(i -> { after.set(true); return true; });
        when(authorization.recheck(actor)).thenAnswer(i -> {
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            return actor;
        });
        expect(() -> service.updateProduct(12, null, 4), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateProduct(anyLong(), any(), anyInt());
    }
    @Test void updateProductLookupFailureIsSanitized() {
        when(repository.findById(12)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        expect(() -> service.updateProduct(12, null, 4), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).updateProduct(anyLong(), any(), anyInt());
    }
    @Test void invalidUpdateStatusIsRejectedBeforeAuthorization() {
        expect(() -> service.updateStatus(12, "ARCHIVED", 4), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verify(repository, never()).findById(anyLong());
    }
    @Test void invalidUpdateStatusVersionIsRejectedBeforeAuthorization() {
        expect(() -> service.updateStatus(12, "DISABLED", Integer.MAX_VALUE), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verify(repository, never()).findById(anyLong());
    }
    @Test void invalidUpdateStatusSourceIdIsRejectedBeforeAuthorization() {
        expect(() -> service.updateStatus(0, "DISABLED", 4), ErrorCode.VALIDATION_FAILED);
        verify(authorization, never()).requireManager();
        verify(repository, never()).findById(anyLong());
    }
    @Test void updateStatusThenCurrentGrantRevocationRollsBackWrite() {
        when(repository.findById(12)).thenReturn(source("ENABLED", 4), source("DISABLED", 5));
        when(repository.updateStatus(12, "DISABLED", 4)).thenReturn(true);
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required."));
        expect(() -> service.updateStatus(12, "DISABLED", 4), ErrorCode.ACCESS_DENIED);
        verify(repository).updateStatus(12, "DISABLED", 4);
        verify(repository, never()).auditSource(anyLong(), anyString(), anyString(), anyString(), any(), any());
    }
    @Test void missingUpdateStatusThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findById(12)).thenAnswer(i -> { after.set(true); return null; });
        when(authorization.recheck(actor)).thenAnswer(i -> {
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            return actor;
        });
        expect(() -> service.updateStatus(12, "DISABLED", 4), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyInt());
    }
    @Test void sameStatusThenCurrentGrantRevocationIsDeniedNotConflict() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(repository.findById(12)).thenAnswer(i -> { after.set(true); return source("DISABLED", 4); });
        when(authorization.recheck(actor)).thenAnswer(i -> {
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            return actor;
        });
        expect(() -> service.updateStatus(12, "DISABLED", 4), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyInt());
    }
    @Test void updateStatusLookupFailureIsSanitized() {
        when(repository.findById(12)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        expect(() -> service.updateStatus(12, "DISABLED", 4), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyInt());
    }
    private void act(String action,int version) {
        switch(action) {
            case "create" -> service.create("DOCS",null,"MANUAL","Docs",null);
            case "product" -> service.updateProduct(12,null,version);
            case "metadata" -> service.updateMetadata(12,"MANUAL","Docs",null,version);
            default -> service.updateStatus(12,"DISABLED",version);
        }
    }
    private void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(code))
                .hasMessageNotContaining("private SQL");
    }

    private KnowledgeSourceSummary source(String status, int version) {
        return new KnowledgeSourceSummary(12L, "DOCS", null, "MANUAL", "Docs", null,
                status, version, 0L, null, null);
    }
}
