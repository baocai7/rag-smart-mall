package com.example.smartmall.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.file.application.ManagedFileAccessService;
import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.domain.FileObjectRepository;
import com.example.smartmall.file.domain.ObjectUrlSigner;
import com.example.smartmall.file.domain.PublicFileObject;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class ManagedFileAccessServiceTests {
    final FileObjectRepository repository = mock(FileObjectRepository.class);
    final ObjectUrlSigner urlSigner = mock(ObjectUrlSigner.class);
    final FailedProductMediaRepository catalogAuthority = mock(FailedProductMediaRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final ManagedFileAccessService service = new ManagedFileAccessService(
            repository, urlSigner, catalogAuthority, principals);
    final PublicFileObject file = new PublicFileObject(99, "media-test", "products/cover.png");
    final URI signed = URI.create("http://127.0.0.1:9000/media-test/products/cover.png?sig=test");

    @BeforeEach void setup() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(catalogAuthority.canManageCatalog(7)).thenReturn(true);
        when(repository.findManagedProductMedia(99)).thenReturn(Optional.of(file));
        when(urlSigner.signGet(anyString(), anyString(), any(Duration.class))).thenReturn(signed);
    }

    @Test void createProductMediaUrlUsesShortReadCommittedReadTransaction() throws Exception {
        var transaction = ManagedFileAccessService.class.getMethod("createProductMediaUrl", long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    @Test void missingFileThenCurrentGrantRevocationIsDeniedNotFound() {
        var after = new AtomicBoolean();
        when(catalogAuthority.canManageCatalog(7)).thenAnswer(i -> !after.get());
        when(repository.findManagedProductMedia(99)).thenAnswer(i -> {
            after.set(true);
            return Optional.empty();
        });
        expect(() -> service.createProductMediaUrl(99), ErrorCode.ACCESS_DENIED);
        verify(urlSigner, never()).signGet(anyString(), anyString(), any(Duration.class));
    }

    @Test void contentThenCurrentGrantRevocationWithholdsTheUrl() {
        var after = new AtomicBoolean();
        when(catalogAuthority.canManageCatalog(7)).thenAnswer(i -> !after.get());
        when(repository.findManagedProductMedia(99)).thenAnswer(i -> {
            after.set(true);
            return Optional.of(file);
        });
        expect(() -> service.createProductMediaUrl(99), ErrorCode.ACCESS_DENIED);
        verify(urlSigner, never()).signGet(anyString(), anyString(), any(Duration.class));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.createProductMediaUrl(99), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findManagedProductMedia(anyLong());
        verify(catalogAuthority, never()).canManageCatalog(anyLong());
    }

    @Test void missingGrantIsDeniedBeforeFind() {
        when(catalogAuthority.canManageCatalog(7)).thenReturn(false);
        expect(() -> service.createProductMediaUrl(99), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findManagedProductMedia(anyLong());
    }

    @Test void contentAuthorizationDatabaseFailureIsSanitized() {
        when(catalogAuthority.canManageCatalog(7)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.createProductMediaUrl(99)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(repository, never()).findManagedProductMedia(anyLong());
    }

    @Test void findDatabaseFailureIsSanitized() {
        when(repository.findManagedProductMedia(99)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.createProductMediaUrl(99)).isInstanceOf(ApiException.class)
                .hasMessageNotContaining("private SQL")
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        verify(urlSigner, never()).signGet(anyString(), anyString(), any(Duration.class));
    }

    @Test void identityChangeOnRecheckIsDenied() {
        when(repository.findManagedProductMedia(99)).thenAnswer(i -> {
            when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of(), Set.of())));
            when(catalogAuthority.canManageCatalog(8)).thenReturn(true);
            return Optional.of(file);
        });
        expect(() -> service.createProductMediaUrl(99), ErrorCode.ACCESS_DENIED);
        verify(urlSigner, never()).signGet(anyString(), anyString(), any(Duration.class));
    }

    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
