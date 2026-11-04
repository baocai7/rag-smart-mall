package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.UserProfileService;
import com.example.smartmall.auth.domain.MobileProtector;
import com.example.smartmall.auth.domain.UserProfileRepository;
import com.example.smartmall.auth.domain.UserProfileRepository.StoredUserProfile;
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

class UserProfileReadAuthorityServiceTests {
    final UserProfileRepository repository = mock(UserProfileRepository.class);
    final MobileProtector protector = mock(MobileProtector.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final UserProfileService service = new UserProfileService(repository, protector, principals);
    final StoredUserProfile row = new StoredUserProfile(7, "customer", null, "张三", "ACTIVE", 1);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of())));
        when(repository.canAccessOwnProfile(7)).thenReturn(true);
        when(repository.findActiveById(7)).thenReturn(Optional.of(row));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(service::get, ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(protector);
        verify(repository, never()).findActiveById(anyLong());
        verify(repository, never()).canAccessOwnProfile(anyLong());
    }

    @Test void forgedCustomerRoleCannotReplaceFreshDatabaseGrant() {
        when(repository.canAccessOwnProfile(7)).thenReturn(false);
        expect(service::get, ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findActiveById(anyLong());
    }

    @Test void stillGrantedReadSucceeds() {
        assertThat(service.get().id()).isEqualTo(7);
        verify(repository, times(2)).canAccessOwnProfile(7);
        verify(repository).findActiveById(7);
    }

    @Test void readThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canAccessOwnProfile(7)).thenAnswer(i -> !after.get());
        when(repository.findActiveById(7)).thenAnswer(i -> {
            after.set(true);
            return Optional.of(row);
        });
        expect(service::get, ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(protector);
    }

    @Test void readThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of())));
        when(repository.canAccessOwnProfile(anyLong())).thenReturn(true);
        when(repository.findActiveById(7)).thenAnswer(i -> {
            id.set(8);
            return Optional.of(row);
        });
        expect(service::get, ErrorCode.ACCESS_DENIED);
    }

    @Test void missingProfileThenRevocationIsDeniedNotNotFound() {
        when(repository.findActiveById(7)).thenReturn(Optional.empty());
        when(repository.canAccessOwnProfile(7)).thenReturn(true, false);
        expect(service::get, ErrorCode.ACCESS_DENIED);
    }

    @Test void missingProfileWhenStillAuthorizedIsNotFound() {
        when(repository.findActiveById(7)).thenReturn(Optional.empty());
        expect(service::get, ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canAccessOwnProfile(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(service::get, ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).findActiveById(anyLong());
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
