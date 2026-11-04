package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.auth.domain.SensitiveTextProtector;
import com.example.smartmall.auth.domain.SensitiveValueHasher;
import com.example.smartmall.auth.domain.UserAddressIdGenerator;
import com.example.smartmall.auth.domain.UserAddressRepository;
import com.example.smartmall.auth.domain.UserAddressRepository.StoredUserAddress;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class UserAddressDeleteAuthorityServiceTests {
    final UserAddressRepository repository = mock(UserAddressRepository.class);
    final UserAddressIdGenerator ids = mock(UserAddressIdGenerator.class);
    final SensitiveTextProtector protector = mock(SensitiveTextProtector.class);
    final SensitiveValueHasher hasher = mock(SensitiveValueHasher.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final UserAddressService service = new UserAddressService(repository, ids, protector, hasher, principals);
    final StoredUserAddress existing = new StoredUserAddress(
            11, 7, new byte[] {1}, new byte[] {2}, new byte[] {3},
            "110000", "110100", "110105", new byte[] {4}, "家", true);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of())));
        when(repository.canAccessOwnAddresses(7)).thenReturn(true);
        when(repository.lockActiveUser(7)).thenReturn(true);
        when(repository.lockActiveByOwner(7, 11)).thenReturn(Optional.of(existing));
        when(repository.findReplacementDefault(7, 11)).thenReturn(OptionalLong.empty());
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.delete(7, 11), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(ids, hasher);
        verify(repository, never()).softDelete(anyLong(), anyLong());
        verify(repository, never()).lockActiveUser(anyLong());
    }

    @Test void forgedCustomerRoleCannotReplaceFreshDatabaseGrant() {
        when(repository.canAccessOwnAddresses(7)).thenReturn(false);
        expect(() -> service.delete(7, 11), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.delete(8, 11), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockActiveUser(anyLong());
    }

    @Test void stillGrantedDeleteSucceeds() {
        service.delete(7, 11);
        verify(repository, times(2)).canAccessOwnAddresses(7);
        verify(repository).softDelete(7L, 11L);
    }

    @Test void deleteThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canAccessOwnAddresses(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> {
            after.set(true);
            return null;
        }).when(repository).softDelete(anyLong(), anyLong());
        expect(() -> service.delete(7, 11), ErrorCode.ACCESS_DENIED);
        verify(repository).softDelete(7L, 11L);
    }

    @Test void deleteThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of())));
        when(repository.canAccessOwnAddresses(anyLong())).thenReturn(true);
        doAnswer(i -> {
            id.set(8);
            return null;
        }).when(repository).softDelete(anyLong(), anyLong());
        expect(() -> service.delete(7, 11), ErrorCode.ACCESS_DENIED);
    }

    @Test void missingUserThenRevocationIsDeniedNotNotFound() {
        when(repository.lockActiveUser(7)).thenReturn(false);
        when(repository.canAccessOwnAddresses(7)).thenReturn(true, false);
        expect(() -> service.delete(7, 11), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    @Test void missingAddressThenRevocationIsDeniedNotNotFound() {
        when(repository.lockActiveByOwner(7, 11)).thenReturn(Optional.empty());
        when(repository.canAccessOwnAddresses(7)).thenReturn(true, false);
        expect(() -> service.delete(7, 11), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    @Test void missingAddressWhenStillAuthorizedIsNotFound() {
        when(repository.lockActiveByOwner(7, 11)).thenReturn(Optional.empty());
        expect(() -> service.delete(7, 11), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canAccessOwnAddresses(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> service.delete(7, 11), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
