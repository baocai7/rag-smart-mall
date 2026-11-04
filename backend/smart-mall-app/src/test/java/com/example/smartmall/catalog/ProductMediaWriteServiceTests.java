package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.CreateProductMediaCommand;
import com.example.smartmall.catalog.application.ProductMediaWriteService;
import com.example.smartmall.catalog.application.ReplaceProductMediaCommand;
import com.example.smartmall.catalog.domain.ManagedProductDetail;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.catalog.domain.ProductMediaIdGenerator;
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository;
import com.example.smartmall.catalog.domain.ProductWriteRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProductMediaWriteServiceTests {
    final ProductWriteRepository products = mock(ProductWriteRepository.class);
    final ProductMediaWriteRepository media = mock(ProductMediaWriteRepository.class);
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    final ProductMediaIdGenerator ids = mock(ProductMediaIdGenerator.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final ProductMediaWriteService service = new ProductMediaWriteService(
            products, media, reads, ids, principals);
    final CreateProductMediaCommand command = new CreateProductMediaCommand(
            8, "IMAGE", false, 0, null, 1L, 7);
    final ReplaceProductMediaCommand replace = new ReplaceProductMediaCommand(
            "IMAGE", false, 1, "Replaced", 1L, 7);
    final ProductMediaWriteRepository.MediaRecord association =
            new ProductMediaWriteRepository.MediaRecord(1, 8, "IMAGE", false);
    final ProductWriteRepository.ProductRecord draft = new ProductWriteRepository.ProductRecord(
            1, "P-1", 12, null, "Title", null, null, null, null, "DRAFT", 1);
    final ProductMediaWriteRepository.FileRecord file = new ProductMediaWriteRepository.FileRecord(
            8, "image/png");

    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(products.findForUpdate(1)).thenReturn(Optional.of(draft));
        when(ids.nextId()).thenReturn(99L);
        when(media.findActiveProductMediaFile(8)).thenReturn(Optional.of(file));
        when(media.existsAssociation(1, 8)).thenReturn(false);
        when(products.bumpVersion(1, 1, 7)).thenReturn(true);
        when(reads.findDetail(1)).thenReturn(Optional.of(mock(ManagedProductDetail.class)));
        when(media.findForUpdate(1, 8)).thenReturn(Optional.of(association));
        when(media.update(anyLong(), anyLong(), anyString(), anyBoolean(), anyInt(), nullable(String.class)))
                .thenReturn(true);
    }

    @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ProductMediaWriteService.class.getMethod("create", long.class, CreateProductMediaCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void replaceUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ProductMediaWriteService.class.getMethod("replace", long.class, long.class, ReplaceProductMediaCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void deleteUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ProductMediaWriteService.class.getMethod("delete", long.class, long.class, long.class, long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void invalidMediaTypeIsRejectedBeforeAuthorization() {
        expect(() -> service.create(1, new CreateProductMediaCommand(
                8, "???", false, 0, null, 1L, 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(media, never()).insert(anyLong(), anyLong(), anyLong(), anyString(),
                anyBoolean(), anyInt(), nullable(String.class));
    }

    @Test void invalidSortIsRejectedBeforeAuthorization() {
        expect(() -> service.create(1, new CreateProductMediaCommand(
                8, "IMAGE", false, -1, null, 1L, 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
    }

    @Test void createThenCurrentGrantRevocationWithholdsTheRow() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> { after.set(true); return null; }).when(media)
                .insert(eq(99L), eq(1L), eq(8L), eq("IMAGE"), eq(false), eq(0), nullable(String.class));
        expect(() -> service.create(1, command), ErrorCode.ACCESS_DENIED);
        verify(media).insert(eq(99L), eq(1L), eq(8L), eq("IMAGE"), eq(false), eq(0), nullable(String.class));
    }

    @Test void missingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(products.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.create(1, command), ErrorCode.ACCESS_DENIED);
        verify(media, never()).insert(anyLong(), anyLong(), anyLong(), anyString(),
                anyBoolean(), anyInt(), nullable(String.class));
    }

    @Test void missingFileThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(media.findActiveProductMediaFile(8)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.create(1, command), ErrorCode.ACCESS_DENIED);
        verify(media, never()).insert(anyLong(), anyLong(), anyLong(), anyString(),
                anyBoolean(), anyInt(), nullable(String.class));
    }

    @Test void createActorMismatchIsDeniedBeforeFind() {
        expect(() -> service.create(1, new CreateProductMediaCommand(
                8, "IMAGE", false, 0, null, 1L, 8)), ErrorCode.ACCESS_DENIED);
        verify(products, never()).findForUpdate(anyLong());
    }

    @Test void createAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.create(1, command)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(media, never()).insert(anyLong(), anyLong(), anyLong(), anyString(),
                anyBoolean(), anyInt(), nullable(String.class));
    }

    @Test void replaceInvalidMediaTypeIsRejectedBeforeAuthorization() {
        expect(() -> service.replace(1, 8, new ReplaceProductMediaCommand(
                "???", false, 1, "Replaced", 1L, 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(media, never()).update(anyLong(), anyLong(), anyString(), anyBoolean(), anyInt(), nullable(String.class));
    }

    @Test void replaceInvalidSortIsRejectedBeforeAuthorization() {
        expect(() -> service.replace(1, 8, new ReplaceProductMediaCommand(
                "IMAGE", false, -1, "Replaced", 1L, 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
    }

    @Test void replaceThenCurrentGrantRevocationWithholdsTheWrite() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(media.update(eq(1L), eq(8L), eq("IMAGE"), eq(false), eq(1), eq("Replaced")))
                .thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.replace(1, 8, replace), ErrorCode.ACCESS_DENIED);
        verify(media).update(eq(1L), eq(8L), eq("IMAGE"), eq(false), eq(1), eq("Replaced"));
    }

    @Test void replaceMissingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(products.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.replace(1, 8, replace), ErrorCode.ACCESS_DENIED);
        verify(media, never()).update(anyLong(), anyLong(), anyString(), anyBoolean(), anyInt(), nullable(String.class));
    }

    @Test void replaceMissingMediaThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(media.findForUpdate(1, 8)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.replace(1, 8, replace), ErrorCode.ACCESS_DENIED);
        verify(media, never()).update(anyLong(), anyLong(), anyString(), anyBoolean(), anyInt(), nullable(String.class));
    }

    @Test void replaceActorMismatchIsDeniedBeforeFind() {
        expect(() -> service.replace(1, 8, new ReplaceProductMediaCommand(
                "IMAGE", false, 1, "Replaced", 1L, 8)), ErrorCode.ACCESS_DENIED);
        verify(products, never()).findForUpdate(anyLong());
    }

    @Test void replaceAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.replace(1, 8, replace)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(media, never()).update(anyLong(), anyLong(), anyString(), anyBoolean(), anyInt(), nullable(String.class));
    }

    @Test void deleteNegativeVersionIsRejectedBeforeAuthorization() {
        expect(() -> service.delete(1, 8, -1, 7), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(media, never()).delete(anyLong(), anyLong());
    }

    @Test void deleteThenCurrentGrantRevocationWithholdsTheRow() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(media.delete(1, 8)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.delete(1, 8, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(media).delete(1, 8);
    }

    @Test void deleteMissingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(products.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.delete(1, 8, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(media, never()).delete(anyLong(), anyLong());
    }

    @Test void deleteMissingMediaThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(media.findForUpdate(1, 8)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.delete(1, 8, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(media, never()).delete(anyLong(), anyLong());
    }

    @Test void deleteOnSaleProductThenCurrentGrantRevocationIsDeniedNotBusiness() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(products.findForUpdate(1)).thenAnswer(i -> {
            after.set(true);
            return Optional.of(new ProductWriteRepository.ProductRecord(
                    1, "P-1", 12, null, "Title", null, null, null, null, "ON_SALE", 1));
        });
        expect(() -> service.delete(1, 8, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(media, never()).delete(anyLong(), anyLong());
    }

    @Test void deleteActorMismatchIsDeniedBeforeFind() {
        expect(() -> service.delete(1, 8, 1, 8), ErrorCode.ACCESS_DENIED);
        verify(products, never()).findForUpdate(anyLong());
    }

    @Test void deleteAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.delete(1, 8, 1, 7)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(media, never()).delete(anyLong(), anyLong());
    }

    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
