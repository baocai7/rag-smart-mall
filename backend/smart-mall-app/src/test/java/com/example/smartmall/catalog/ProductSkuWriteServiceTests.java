package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.CreateProductSkuCommand;
import com.example.smartmall.catalog.application.ProductSkuWriteService;
import com.example.smartmall.catalog.application.ReplaceProductSkuCommand;
import com.example.smartmall.catalog.domain.ManagedProductDetail;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.catalog.domain.ProductSkuIdGenerator;
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository;
import com.example.smartmall.catalog.domain.ProductWriteRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProductSkuWriteServiceTests {
    final ProductWriteRepository products = mock(ProductWriteRepository.class);
    final ProductSkuWriteRepository skus = mock(ProductSkuWriteRepository.class);
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    final ProductSkuIdGenerator ids = mock(ProductSkuIdGenerator.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final ProductSkuWriteService service = new ProductSkuWriteService(
            products, skus, reads, ids, new ObjectMapper(), principals);
    final CreateProductSkuCommand command = new CreateProductSkuCommand(
            "SKU_OK", null, List.of(), "10.00", null, 0, true, 0, 1L, 7);
    final ReplaceProductSkuCommand replace = new ReplaceProductSkuCommand(
            "SKU_OK", null, List.of(), "10.00", null, 0, true, 0, 1L, 1L, 7);
    final ProductWriteRepository.ProductRecord draft = new ProductWriteRepository.ProductRecord(
            1, "P-1", 12, null, "Title", null, null, null, null, "DRAFT", 1);
    final ProductSkuWriteRepository.SkuRecord sku = new ProductSkuWriteRepository.SkuRecord(
            99, 1, "SKU_OK", null, "ENABLED", 1);
    final ProductSkuWriteRepository.SkuRecord disabledSku = new ProductSkuWriteRepository.SkuRecord(
            99, 1, "SKU_OK", null, "DISABLED", 1);

    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(products.findForUpdate(1)).thenReturn(Optional.of(draft));
        when(ids.nextId()).thenReturn(99L);
        when(skus.findSkuAttributeDefinitions(12)).thenReturn(List.of());
        when(skus.existsSkuCode(anyString(), anyLong())).thenReturn(false);
        when(skus.existsSpecHash(anyLong(), any(), anyLong())).thenReturn(false);
        when(products.bumpVersion(1, 1, 7)).thenReturn(true);
        when(reads.findDetail(1)).thenReturn(Optional.of(mock(ManagedProductDetail.class)));
        when(skus.findForUpdate(1, 99)).thenReturn(Optional.of(sku));
        when(skus.update(anyLong(), anyLong(), anyString(), nullable(String.class), anyString(),
                any(), any(), nullable(BigDecimal.class), anyInt(), anyString(), anyInt(), anyLong()))
                .thenReturn(true);
    }

    @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ProductSkuWriteService.class.getMethod("create", long.class, CreateProductSkuCommand.class)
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
        var transaction = ProductSkuWriteService.class.getMethod("replace", long.class, long.class, ReplaceProductSkuCommand.class)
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
        var transaction = ProductSkuWriteService.class.getMethod("delete", long.class, long.class, long.class, long.class, long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    @Test void invalidSkuCodeIsRejectedBeforeAuthorization() {
        expect(() -> service.create(1, new CreateProductSkuCommand(
                "???", null, List.of(), "10.00", null, 0, true, 0, 1L, 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(skus, never()).insert(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt());
    }

    @Test void invalidSalePriceIsRejectedBeforeAuthorization() {
        expect(() -> service.create(1, new CreateProductSkuCommand(
                "SKU_OK", null, List.of(), "x", null, 0, true, 0, 1L, 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
    }

    @Test void createThenCurrentGrantRevocationWithholdsTheRow() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> { after.set(true); return null; }).when(skus)
                .insert(eq(99L), eq(1L), eq("SKU_OK"), isNull(), anyString(), any(),
                        any(BigDecimal.class), isNull(), eq(0), eq("ENABLED"), eq(0));
        expect(() -> service.create(1, command), ErrorCode.ACCESS_DENIED);
        verify(skus).insert(eq(99L), eq(1L), eq("SKU_OK"), isNull(), anyString(), any(),
                any(BigDecimal.class), isNull(), eq(0), eq("ENABLED"), eq(0));
    }

    @Test void missingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(products.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.create(1, command), ErrorCode.ACCESS_DENIED);
        verify(skus, never()).insert(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt());
    }

    @Test void duplicateSkuCodeThenCurrentGrantRevocationIsDeniedNotConflict() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(skus.existsSkuCode("SKU_OK", 99L)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.create(1, command), ErrorCode.ACCESS_DENIED);
        verify(skus, never()).insert(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt());
    }

    @Test void createActorMismatchIsDeniedBeforeFind() {
        expect(() -> service.create(1, new CreateProductSkuCommand(
                "SKU_OK", null, List.of(), "10.00", null, 0, true, 0, 1L, 8)), ErrorCode.ACCESS_DENIED);
        verify(products, never()).findForUpdate(anyLong());
    }

    @Test void createAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.create(1, command)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(skus, never()).insert(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt());
    }

    @Test void replaceInvalidSkuCodeIsRejectedBeforeAuthorization() {
        expect(() -> service.replace(1, 99, new ReplaceProductSkuCommand(
                "???", null, List.of(), "10.00", null, 0, true, 0, 1L, 1L, 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(skus, never()).update(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt(), anyLong());
    }

    @Test void replaceInvalidSalePriceIsRejectedBeforeAuthorization() {
        expect(() -> service.replace(1, 99, new ReplaceProductSkuCommand(
                "SKU_OK", null, List.of(), "x", null, 0, true, 0, 1L, 1L, 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
    }

    @Test void replaceThenCurrentGrantRevocationWithholdsTheWrite() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(skus.update(eq(99L), eq(1L), eq("SKU_OK"), isNull(), anyString(), any(),
                any(BigDecimal.class), isNull(), eq(0), eq("ENABLED"), eq(0), eq(1L)))
                .thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.replace(1, 99, replace), ErrorCode.ACCESS_DENIED);
        verify(skus).update(eq(99L), eq(1L), eq("SKU_OK"), isNull(), anyString(), any(),
                any(BigDecimal.class), isNull(), eq(0), eq("ENABLED"), eq(0), eq(1L));
    }

    @Test void replaceMissingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(products.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.replace(1, 99, replace), ErrorCode.ACCESS_DENIED);
        verify(skus, never()).update(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt(), anyLong());
    }

    @Test void replaceDuplicateSkuCodeThenCurrentGrantRevocationIsDeniedNotConflict() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(skus.existsSkuCode("SKU_OK", 99L)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.replace(1, 99, replace), ErrorCode.ACCESS_DENIED);
        verify(skus, never()).update(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt(), anyLong());
    }

    @Test void replaceActorMismatchIsDeniedBeforeFind() {
        expect(() -> service.replace(1, 99, new ReplaceProductSkuCommand(
                "SKU_OK", null, List.of(), "10.00", null, 0, true, 0, 1L, 1L, 8)), ErrorCode.ACCESS_DENIED);
        verify(products, never()).findForUpdate(anyLong());
    }

    @Test void replaceAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.replace(1, 99, replace)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(skus, never()).update(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt(), anyLong());
    }

    @Test void deleteNegativeVersionIsRejectedBeforeAuthorization() {
        expect(() -> service.delete(1, 99, -1, 1, 7), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(skus, never()).softDelete(anyLong(), anyLong(), anyLong());
    }

    @Test void deleteThenCurrentGrantRevocationWithholdsTheRow() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(skus.findForUpdate(1, 99)).thenReturn(Optional.of(disabledSku));
        when(skus.hasOrderReference(99)).thenReturn(false);
        when(skus.softDelete(99, 1, 1)).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.delete(1, 99, 1, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(skus).softDelete(99, 1, 1);
    }

    @Test void deleteMissingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(products.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.delete(1, 99, 1, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(skus, never()).softDelete(anyLong(), anyLong(), anyLong());
    }

    @Test void deleteMissingSkuThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(skus.findForUpdate(1, 99)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.delete(1, 99, 1, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(skus, never()).softDelete(anyLong(), anyLong(), anyLong());
    }

    @Test void deleteEnabledSkuThenCurrentGrantRevocationIsDeniedNotBusiness() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(skus.findForUpdate(1, 99)).thenAnswer(i -> { after.set(true); return Optional.of(sku); });
        expect(() -> service.delete(1, 99, 1, 1, 7), ErrorCode.ACCESS_DENIED);
        verify(skus, never()).softDelete(anyLong(), anyLong(), anyLong());
    }

    @Test void deleteActorMismatchIsDeniedBeforeFind() {
        expect(() -> service.delete(1, 99, 1, 1, 8), ErrorCode.ACCESS_DENIED);
        verify(products, never()).findForUpdate(anyLong());
    }

    @Test void deleteAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.delete(1, 99, 1, 1, 7)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(skus, never()).softDelete(anyLong(), anyLong(), anyLong());
    }

    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
