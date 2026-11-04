package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.AttributeWriteService;
import com.example.smartmall.catalog.application.CreateAttributeCommand;
import com.example.smartmall.catalog.domain.AttributeIdGenerator;
import com.example.smartmall.catalog.domain.AttributeRepository;
import com.example.smartmall.catalog.domain.ManagedAttribute;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AttributeWriteServiceTests {
    final AttributeRepository repository = mock(AttributeRepository.class);
    final AttributeIdGenerator ids = mock(AttributeIdGenerator.class);
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final AttributeWriteService service = new AttributeWriteService(
            repository, ids, new ObjectMapper(), reads, principals);
    final CreateAttributeCommand command = new CreateAttributeCommand(
            "ATTR_OK", "Name", "TEXT", null, List.of(), 7);
    final ManagedAttribute created = new ManagedAttribute(99, "ATTR_OK", "Name", "TEXT", null, null, true);

    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(ids.nextId()).thenReturn(99L);
        when(repository.existsCode("ATTR_OK")).thenReturn(false);
        when(repository.findManagedById(99)).thenReturn(Optional.of(created));
    }

    @Test void invalidCodeIsRejectedBeforeAuthorization() {
        expect(() -> service.create(new CreateAttributeCommand(
                "???", "Name", "TEXT", null, List.of(), 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).insert(anyLong(), anyString(), anyString(), anyString(),
                nullable(String.class), nullable(String.class));
    }

    @Test void invalidNameIsRejectedBeforeAuthorization() {
        expect(() -> service.create(new CreateAttributeCommand(
                "ATTR_OK", " ", "TEXT", null, List.of(), 7)), ErrorCode.VALIDATION_FAILED);
        verify(reads, never()).mayManage(anyLong());
    }

    @Test void createThenCurrentGrantRevocationWithholdsTheRow() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> { after.set(true); return null; }).when(repository)
                .insert(eq(99L), eq("ATTR_OK"), eq("Name"), eq("TEXT"), nullable(String.class), nullable(String.class));
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
        verify(repository).insert(eq(99L), eq("ATTR_OK"), eq("Name"), eq("TEXT"),
                nullable(String.class), nullable(String.class));
    }

    @Test void duplicateCodeThenCurrentGrantRevocationIsDeniedNotConflict() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.existsCode("ATTR_OK")).thenAnswer(i -> { after.set(true); return true; });
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).insert(anyLong(), anyString(), anyString(), anyString(),
                nullable(String.class), nullable(String.class));
    }

    @Test void missingDetailThenCurrentGrantRevocationIsDeniedNotInternal() {
        var after = new AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findManagedById(99)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
        verify(repository).insert(eq(99L), eq("ATTR_OK"), eq("Name"), eq("TEXT"),
                nullable(String.class), nullable(String.class));
    }

    @Test void createActorMismatchIsDeniedBeforeExists() {
        expect(() -> service.create(new CreateAttributeCommand(
                "ATTR_OK", "Name", "TEXT", null, List.of(), 8)), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).existsCode(anyString());
    }

    @Test void createAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.create(command)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(repository, never()).insert(anyLong(), anyString(), anyString(), anyString(),
                nullable(String.class), nullable(String.class));
    }

    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
