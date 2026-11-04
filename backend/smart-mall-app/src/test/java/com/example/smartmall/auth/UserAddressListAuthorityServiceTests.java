package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.auth.domain.SensitiveTextProtector;
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
import com.example.smartmall.auth.domain.SensitiveValueHasher;
import com.example.smartmall.auth.domain.UserAddressIdGenerator;
import com.example.smartmall.auth.domain.UserAddressRepository;
import com.example.smartmall.auth.domain.UserAddressRepository.StoredUserAddress;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;

class UserAddressListAuthorityServiceTests {
    final UserAddressRepository repository = mock(UserAddressRepository.class);
    final UserAddressIdGenerator ids = mock(UserAddressIdGenerator.class);
    final SensitiveTextProtector protector = mock(SensitiveTextProtector.class);
    final SensitiveValueHasher hasher = mock(SensitiveValueHasher.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final UserAddressService service = new UserAddressService(repository, ids, protector, hasher, principals);
    final StoredUserAddress row = new StoredUserAddress(
            11, 7, new byte[] {1}, new byte[] {2}, new byte[] {3},
            "110000", "110100", "110105", new byte[] {4}, "home", true);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of())));
        when(repository.canAccessOwnAddresses(7)).thenReturn(true);
        when(repository.findActiveByOwner(7)).thenReturn(List.of(row));
        when(protector.reveal(eq(SensitiveTextPurpose.ADDRESS_RECEIVER), any())).thenReturn("张三");
        when(protector.reveal(eq(SensitiveTextPurpose.ADDRESS_PHONE), any())).thenReturn("13800138000");
        when(protector.reveal(eq(SensitiveTextPurpose.ADDRESS_DETAIL), any())).thenReturn("建国路88号");
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(service::list, ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(ids, hasher);
        verify(repository, never()).findActiveByOwner(anyLong());
        verify(repository, never()).canAccessOwnAddresses(anyLong());
    }

    @Test void forgedCustomerRoleCannotReplaceFreshDatabaseGrant() {
        when(repository.canAccessOwnAddresses(7)).thenReturn(false);
        expect(service::list, ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findActiveByOwner(anyLong());
    }

    @Test void stillGrantedListSucceeds() {
        var views = service.list();
        assertThat(views).hasSize(1);
        assertThat(views.getFirst().id()).isEqualTo(11);
        verify(repository, times(2)).canAccessOwnAddresses(7);
        verify(repository).findActiveByOwner(7);
    }

    @Test void listThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canAccessOwnAddresses(7)).thenAnswer(i -> !after.get());
        when(repository.findActiveByOwner(7)).thenAnswer(i -> {
            after.set(true);
            return List.of(row);
        });
        expect(service::list, ErrorCode.ACCESS_DENIED);
        verify(protector, never()).reveal(any(), any());
    }

    @Test void listThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of())));
        when(repository.canAccessOwnAddresses(anyLong())).thenReturn(true);
        when(repository.findActiveByOwner(7)).thenAnswer(i -> {
            id.set(8);
            return List.of(row);
        });
        expect(service::list, ErrorCode.ACCESS_DENIED);
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canAccessOwnAddresses(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(service::list, ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).findActiveByOwner(anyLong());
    }

    @Test void listDatabaseFailureIsUnavailable() {
        when(repository.findActiveByOwner(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(service::list, ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
