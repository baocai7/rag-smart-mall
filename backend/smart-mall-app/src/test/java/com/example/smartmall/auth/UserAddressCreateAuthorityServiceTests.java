package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.CreateUserAddressCommand;
import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.auth.domain.SensitiveTextProtector;
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
import com.example.smartmall.auth.domain.SensitiveValueHasher;
import com.example.smartmall.auth.domain.UserAddressIdGenerator;
import com.example.smartmall.auth.domain.UserAddressRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class UserAddressCreateAuthorityServiceTests {
    final UserAddressRepository repository = mock(UserAddressRepository.class);
    final UserAddressIdGenerator ids = mock(UserAddressIdGenerator.class);
    final SensitiveTextProtector protector = mock(SensitiveTextProtector.class);
    final SensitiveValueHasher hasher = mock(SensitiveValueHasher.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final UserAddressService service = new UserAddressService(repository, ids, protector, hasher, principals);
    final CreateUserAddressCommand command = new CreateUserAddressCommand(
            7, "张三", "13800138000", "110000", "110100", "110105", "建国路88号", "家", true);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of())));
        when(repository.canAccessOwnAddresses(7)).thenReturn(true);
        when(repository.lockActiveUser(7)).thenReturn(true);
        when(repository.hasActiveAddress(7)).thenReturn(false);
        when(ids.nextId()).thenReturn(11L);
        when(protector.protect(any(), any())).thenReturn(new byte[] {1});
        when(hasher.hash(any())).thenReturn(new byte[] {2});
        when(protector.reveal(eq(SensitiveTextPurpose.ADDRESS_RECEIVER), any())).thenReturn("张三");
        when(protector.reveal(eq(SensitiveTextPurpose.ADDRESS_PHONE), any())).thenReturn("13800138000");
        when(protector.reveal(eq(SensitiveTextPurpose.ADDRESS_DETAIL), any())).thenReturn("建国路88号");
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.create(command), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(ids, hasher);
        verify(repository, never()).create(any());
        verify(repository, never()).lockActiveUser(anyLong());
    }

    @Test void forgedCustomerRoleCannotReplaceFreshDatabaseGrant() {
        when(repository.canAccessOwnAddresses(7)).thenReturn(false);
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).create(any());
        verify(repository, never()).lockActiveUser(anyLong());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.create(new CreateUserAddressCommand(
                8, "张三", "13800138000", "110000", "110100", "110105", "建国路88号", "家", true)),
                ErrorCode.ACCESS_DENIED);
        verify(repository, never()).create(any());
        verify(repository, never()).lockActiveUser(anyLong());
    }

    @Test void stillGrantedCreateSucceeds() {
        assertThat(service.create(command).id()).isEqualTo(11);
        verify(repository, times(2)).canAccessOwnAddresses(7);
        verify(repository).create(any());
    }

    @Test void createThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canAccessOwnAddresses(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> {
            after.set(true);
            return null;
        }).when(repository).create(any());
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
        verify(repository).create(any());
    }

    @Test void createThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of())));
        when(repository.canAccessOwnAddresses(anyLong())).thenReturn(true);
        doAnswer(i -> {
            id.set(8);
            return null;
        }).when(repository).create(any());
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
    }

    @Test void missingUserThenRevocationIsDeniedNotNotFound() {
        when(repository.lockActiveUser(7)).thenReturn(false);
        when(repository.canAccessOwnAddresses(7)).thenReturn(true, false);
        expect(() -> service.create(command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).create(any());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canAccessOwnAddresses(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> service.create(command), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).create(any());
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
