package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.knowledge.application.KnowledgeSourceQueryService;
import com.example.smartmall.knowledge.domain.KnowledgeSourceDetailRepository;
import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
import com.example.smartmall.knowledge.domain.KnowledgeSourceQuery;
import com.example.smartmall.knowledge.domain.KnowledgeSourceRepository;
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;
import com.example.smartmall.shared.security.CurrentPrincipal;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class KnowledgeSourceQueryServiceTests {

    @Test
    void appliesDefaultsAndNormalizesStatus() {
        AtomicReference<KnowledgeSourceQuery> captured = new AtomicReference<>();
        KnowledgeSourceQueryService service = new KnowledgeSourceQueryService(query -> {
            captured.set(query);
            return new KnowledgeSourcePage(java.util.List.of(), 0, query.page(), query.size());
        }, id -> null, authorization());

        service.list("88010001", " enabled ", null, null);

        assertThat(captured.get()).isEqualTo(new KnowledgeSourceQuery(88010001L, "ENABLED", 1, 20));
    }

    @Test
    void rejectsInvalidFilterAndPagingValues() {
        KnowledgeSourceQueryService service = new KnowledgeSourceQueryService(emptyRepository(), id -> null, authorization());

        assertThatThrownBy(() -> service.list("not-a-number", null, null, null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("productId");
        assertThatThrownBy(() -> service.list(null, "ACTIVE", null, null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("status");
        assertThatThrownBy(() -> service.list(null, null, "0", null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("page");
        assertThatThrownBy(() -> service.list(null, null, null, "101"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("size");
    }

    @ParameterizedTest @ValueSource(strings={"0","-1","9223372036854775808","18446744073709551615"})
    void rejectsUnsupportedIds(String id) {
        var service=new KnowledgeSourceQueryService(emptyRepository(),value -> null,authorization());
        assertThatThrownBy(() -> service.list(id,null,null,null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.detail(id)).isInstanceOf(ApiException.class);
    }
    @Test void authorizationFailurePrecedesTargetLookup() {
        var access=mock(KnowledgeManagementAuthorization.class);var repo=mock(KnowledgeSourceRepository.class);
        when(access.requireManager()).thenThrow(new ApiException(com.example.smartmall.shared.error.ErrorCode.ACCESS_DENIED,"Denied"));
        var service=new KnowledgeSourceQueryService(repo,id -> null,access);
        assertThatThrownBy(() -> service.list(null,null,null,null)).isInstanceOf(ApiException.class);
        verifyNoInteractions(repo);
    }
    @Test void dependencyFailureDoesNotExposeSql() {
        var repo=mock(KnowledgeSourceRepository.class);
        when(repo.findPage(any())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        var service=new KnowledgeSourceQueryService(repo,id -> null,authorization());
        assertThatThrownBy(() -> service.list(null,null,null,null)).isInstanceOf(ApiException.class).hasMessageNotContaining("private SQL");
    }
    @Test void invalidStatusIsRejectedBeforeAuthorization() { invalid(null,"ACTIVE",null,null); }
    @Test void invalidPageIsRejectedBeforeAuthorization() { invalid(null,null,"0",null); }
    @Test void invalidSizeIsRejectedBeforeAuthorization() { invalid(null,null,null,"101"); }
    @Test void invalidProductIdIsRejectedBeforeAuthorization() { invalid("0",null,null,null); }
    @Test void invalidSourceIdIsRejectedBeforeAuthorization() {
        var access=mock(KnowledgeManagementAuthorization.class);
        var repo=mock(KnowledgeSourceRepository.class);
        var details=mock(KnowledgeSourceDetailRepository.class);
        var service=new KnowledgeSourceQueryService(repo,details,access);
        assertThatThrownBy(() -> service.detail("0")).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verifyNoInteractions(repo,details,access);
    }
    @Test void detailUsesShortReadCommittedReadTransaction() throws Exception {
        var transaction = KnowledgeSourceQueryService.class.getMethod("detail", String.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    @Test void detailThenCurrentGrantRevocationWithholdsSource() {
        var actor=new KnowledgeManagementAuthorization.Manager(7,"PLATFORM_ADMIN");
        var access=mock(KnowledgeManagementAuthorization.class);
        var details=mock(KnowledgeSourceDetailRepository.class);
        when(access.requireManager()).thenReturn(actor);
        when(details.findById(12L)).thenAnswer(i->{
            when(access.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            return new KnowledgeSourceSummary(12L,"CODE",null,"FAQ","Title",null,"ENABLED",1,0,null,null);
        });
        var service=new KnowledgeSourceQueryService(emptyRepository(),details,access);
        assertThatThrownBy(() -> service.detail("12")).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    @Test void listThenCurrentGrantRevocationWithholdsPage() {
        var actor=new KnowledgeManagementAuthorization.Manager(7,"PLATFORM_ADMIN");
        var access=mock(KnowledgeManagementAuthorization.class);
        var repo=mock(KnowledgeSourceRepository.class);
        when(access.requireManager()).thenReturn(actor);
        when(repo.findPage(any())).thenAnswer(i->{
            when(access.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            return new KnowledgeSourcePage(java.util.List.of(),0,1,20);
        });
        var service=new KnowledgeSourceQueryService(repo,id -> null,access);
        assertThatThrownBy(() -> service.list(null,null,null,null)).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    @Test void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var actor=new KnowledgeManagementAuthorization.Manager(7,"PLATFORM_ADMIN");
        var access=mock(KnowledgeManagementAuthorization.class);
        var details=mock(KnowledgeSourceDetailRepository.class);
        when(access.requireManager()).thenReturn(actor);
        when(details.findById(12L)).thenAnswer(i->{
            when(access.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            return null;
        });
        var service=new KnowledgeSourceQueryService(emptyRepository(),details,access);
        assertThatThrownBy(() -> service.detail("12")).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    private void invalid(String productId,String status,String page,String size) {
        var access=mock(KnowledgeManagementAuthorization.class);
        var repo=mock(KnowledgeSourceRepository.class);
        var service=new KnowledgeSourceQueryService(repo,id -> null,access);
        assertThatThrownBy(() -> service.list(productId,status,page,size)).isInstanceOfSatisfying(ApiException.class,
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verifyNoInteractions(repo,access);
    }
    private KnowledgeManagementAuthorization authorization() {
        return new KnowledgeManagementAuthorization(id -> "PRODUCT_OPERATOR",() -> java.util.Optional.of(new CurrentPrincipal(7,java.util.Set.of(),java.util.Set.of())));
    }

    private KnowledgeSourceRepository emptyRepository() {
        return query -> new KnowledgeSourcePage(java.util.List.of(), 0, query.page(), query.size());
    }
}
