package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.ChangeProductStatusCommand;
import com.example.smartmall.catalog.application.ProductStatusService;
import com.example.smartmall.catalog.domain.ManagedProductDetail;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.catalog.domain.ProductStatusRepository;
import com.example.smartmall.catalog.domain.ProductStatusRepository.LockedProduct;
import com.example.smartmall.catalog.domain.ProductStatusRepository.PublicationReadiness;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class ProductStatusServiceTests {
    final ProductStatusRepository repository = org.mockito.Mockito.mock(ProductStatusRepository.class);
    final ProductAdministrationRepository reads = org.mockito.Mockito.mock(ProductAdministrationRepository.class);
    final CurrentPrincipalProvider principals = org.mockito.Mockito.mock(CurrentPrincipalProvider.class);
    final LocalDateTime now = LocalDateTime.of(2026, 10, 27, 6, 0);
    final ProductStatusService service = new ProductStatusService(
            repository, reads, new TraceIdGenerator(), new ObjectMapper(),
            Clock.fixed(Instant.parse("2026-10-27T06:00:00Z"), ZoneOffset.UTC), principals);
    final ChangeProductStatusCommand command = new ChangeProductStatusCommand(
            "PENDING_REVIEW", 2, 7, Set.of("PRODUCT_OPERATOR"));
    final LockedProduct draft = new LockedProduct(1, 2, "DRAFT", 2);

    @BeforeEach
    void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(repository.findForUpdate(1)).thenReturn(Optional.of(draft));
        when(repository.updateStatus(1, "PENDING_REVIEW", 2, 7, now)).thenReturn(true);
        when(reads.findDetail(1)).thenReturn(Optional.of(org.mockito.Mockito.mock(ManagedProductDetail.class)));
    }

    @Test
    void changeUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ProductStatusService.class.getMethod("change", long.class, ChangeProductStatusCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test
    void invalidStatusIsRejectedBeforeAuthorization() {
        assertThatThrownBy(() -> service.change(1, new ChangeProductStatusCommand("UNKNOWN", 2, 7, Set.of())))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test
    void statusChangeThenCurrentGrantRevocationRollsBackWrite() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.updateStatus(1, "PENDING_REVIEW", 2, 7, now)).thenAnswer(i -> {
            after.set(true);
            return true;
        });
        assertThatThrownBy(() -> service.change(1, command)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository).updateStatus(1, "PENDING_REVIEW", 2, 7, now);
        verify(repository).appendOutbox(any());
        verify(repository).appendAudit(any());
    }

    @Test
    void missingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findForUpdate(1)).thenAnswer(i -> {
            after.set(true);
            return Optional.empty();
        });
        assertThatThrownBy(() -> service.change(1, command)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong(), anyLong(), any());
    }

    @Test
    void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(reads.findDetail(1)).thenAnswer(i -> {
            after.set(true);
            return Optional.empty();
        });
        assertThatThrownBy(() -> service.change(1, command)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository).updateStatus(1, "PENDING_REVIEW", 2, 7, now);
    }

    @Test
    void unpublishedThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findForUpdate(1)).thenReturn(Optional.of(new LockedProduct(1, 2, "PENDING_REVIEW", 2)));
        when(repository.publicationReadiness(1, 2)).thenAnswer(i -> {
            after.set(true);
            return new PublicationReadiness(false, true, true);
        });
        assertThatThrownBy(() -> service.change(1, new ChangeProductStatusCommand("ON_SALE", 2, 7, Set.of("PRODUCT_OPERATOR"))))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong(), anyLong(), any());
    }

    @Test
    void actorMismatchIsDeniedBeforeLookup() {
        assertThatThrownBy(() -> service.change(1, new ChangeProductStatusCommand("PENDING_REVIEW", 2, 8, Set.of())))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository, never()).findForUpdate(anyLong());
    }

    @Test
    void authorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.change(1, command)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private SQL");
    }
}
