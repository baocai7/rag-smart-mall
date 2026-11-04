package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.AuthMeService;
import com.example.smartmall.auth.domain.AuthMeRepository;
import com.example.smartmall.auth.domain.AuthMeRepository.AuthMeRecord;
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

class AuthMeAuthorityServiceTests {
    final AuthMeRepository users = mock(AuthMeRepository.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final AuthMeService service = new AuthMeService(users, principals);
    final AuthMeRecord me = new AuthMeRecord(7, "buyer");

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("catalog:read"))));
        when(users.canReadCatalog(7)).thenReturn(true);
        when(users.findActiveMe(7)).thenReturn(Optional.of(me));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.current(), ErrorCode.UNAUTHORIZED);
        verify(users, never()).findActiveMe(anyLong());
        verify(users, never()).canReadCatalog(anyLong());
    }

    @Test void forgedCatalogGrantCannotReplaceFreshDatabaseGrant() {
        when(users.canReadCatalog(7)).thenReturn(false);
        expect(() -> service.current(), ErrorCode.ACCESS_DENIED);
        verify(users, never()).findActiveMe(anyLong());
    }

    @Test void stillGrantedReadSucceeds() {
        assertThat(service.current().username()).isEqualTo("buyer");
        verify(users, times(2)).canReadCatalog(7);
        verify(users).findActiveMe(7);
    }

    @Test void readThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(users.canReadCatalog(7)).thenAnswer(invocation -> !after.get());
        when(users.findActiveMe(7)).thenAnswer(invocation -> {
            after.set(true);
            return Optional.of(me);
        });
        expect(() -> service.current(), ErrorCode.ACCESS_DENIED);
    }

    @Test void readThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("catalog:read"))));
        when(users.canReadCatalog(anyLong())).thenReturn(true);
        when(users.findActiveMe(7)).thenAnswer(invocation -> {
            id.set(8);
            return Optional.of(me);
        });
        expect(() -> service.current(), ErrorCode.ACCESS_DENIED);
    }

    @Test void missingUserThenRevocationIsDeniedNotNotFound() {
        when(users.findActiveMe(7)).thenReturn(Optional.empty());
        when(users.canReadCatalog(7)).thenReturn(true, false);
        expect(() -> service.current(), ErrorCode.ACCESS_DENIED);
    }

    @Test void stillGrantedMissingUserIsNotFound() {
        when(users.findActiveMe(7)).thenReturn(Optional.empty());
        expect(() -> service.current(), ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(users.canReadCatalog(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> service.current(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(users, never()).findActiveMe(anyLong());
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
