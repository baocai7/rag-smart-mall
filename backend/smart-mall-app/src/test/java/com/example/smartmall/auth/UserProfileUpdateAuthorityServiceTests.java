package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.UpdateUserProfileCommand;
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

class UserProfileUpdateAuthorityServiceTests {
    final UserProfileRepository repository = mock(UserProfileRepository.class);
    final MobileProtector protector = mock(MobileProtector.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final UserProfileService service = new UserProfileService(repository, protector, principals);
    final StoredUserProfile current = new StoredUserProfile(7, "customer", null, "张三", "ACTIVE", 1);
    final StoredUserProfile updated = new StoredUserProfile(7, "customer", null, "李四", "ACTIVE", 2);
    final UpdateUserProfileCommand command = new UpdateUserProfileCommand(7, "李四", 1);

    @BeforeEach void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of())));
        when(repository.canAccessOwnProfile(7)).thenReturn(true);
        when(repository.findActiveById(7)).thenReturn(Optional.of(current), Optional.of(updated));
        when(repository.updateNickname(7, "李四", 1)).thenReturn(true);
    }

    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.update(command), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(protector);
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
        verify(repository, never()).findActiveById(anyLong());
    }

    @Test void forgedCustomerRoleCannotReplaceFreshDatabaseGrant() {
        when(repository.canAccessOwnProfile(7)).thenReturn(false);
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
    }

    @Test void actorMismatchIsDeniedBeforeWrite() {
        expect(() -> service.update(new UpdateUserProfileCommand(8, "李四", 1)), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findActiveById(anyLong());
    }

    @Test void stillGrantedUpdateSucceeds() {
        assertThat(service.update(command).nickname()).isEqualTo("李四");
        verify(repository, times(2)).canAccessOwnProfile(7);
        verify(repository).updateNickname(7L, "李四", 1L);
    }

    @Test void updateThenCurrentGrantRevocationIsDenied() {
        var after = new AtomicBoolean();
        when(repository.canAccessOwnProfile(7)).thenAnswer(i -> !after.get());
        when(repository.updateNickname(7, "李四", 1)).thenAnswer(i -> {
            after.set(true);
            return true;
        });
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        verify(repository).updateNickname(7L, "李四", 1L);
    }

    @Test void updateThenIdentityChangeIsDenied() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of())));
        when(repository.canAccessOwnProfile(anyLong())).thenReturn(true);
        when(repository.updateNickname(7, "李四", 1)).thenAnswer(i -> {
            id.set(8);
            return true;
        });
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
    }

    @Test void missingProfileThenRevocationIsDeniedNotNotFound() {
        when(repository.findActiveById(7)).thenReturn(Optional.empty());
        when(repository.canAccessOwnProfile(7)).thenReturn(true, false);
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
    }

    @Test void missingProfileWhenStillAuthorizedIsNotFound() {
        when(repository.findActiveById(7)).thenReturn(Optional.empty());
        expect(() -> service.update(command), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
    }

    @Test void staleVersionThenRevocationIsDeniedNotConflict() {
        when(repository.findActiveById(7)).thenReturn(Optional.of(
                new StoredUserProfile(7, "customer", null, "张三", "ACTIVE", 2)));
        when(repository.canAccessOwnProfile(7)).thenReturn(true, false);
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
    }

    @Test void authorizationDatabaseFailureIsUnavailable() {
        when(repository.canAccessOwnProfile(7)).thenThrow(new QueryTimeoutException("synthetic"));
        expect(() -> service.update(command), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
