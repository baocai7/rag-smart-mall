package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.ReplaceUserRolesCommand;
import com.example.smartmall.auth.application.RbacService;
import com.example.smartmall.auth.application.UserRoleAdministrationService;
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository;
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.ManagedUser;
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.RoleDefinition;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

class UserRoleReplaceMissingAuthorityServiceTests {
    static final ReplaceUserRolesCommand COMMAND = new ReplaceUserRolesCommand(
            19, Set.of("CUSTOMER_SERVICE"), 7, Set.of("PLATFORM_ADMIN"));
    final UserRoleAdministrationRepository repository = mock(UserRoleAdministrationRepository.class);
    final RbacService rbac = mock(RbacService.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final UserRoleAdministrationService service = new UserRoleAdministrationService(
            repository, rbac, mock(TraceIdGenerator.class),
            Clock.fixed(Instant.parse("2026-11-02T02:00:00Z"), ZoneOffset.UTC), principals);

    @Test
    void replaceRolesUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = UserRoleAdministrationService.class
                .getMethod("replaceRoles", ReplaceUserRolesCommand.class)
                .getAnnotation(Transactional.class);

        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    void actor() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("rbac:manage"))));
        when(repository.mayManage(7)).thenReturn(true);
        when(repository.lockPlatformAdminRole()).thenReturn(OptionalLong.of(5));
    }

    void expect(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        when(principals.current()).thenReturn(Optional.empty());
        expect(() -> service.replaceRoles(COMMAND), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).lockUser(anyLong());
        verifyNoInteractions(rbac);
    }

    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        actor();
        when(repository.mayManage(7)).thenReturn(false);
        expect(() -> service.replaceRoles(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockUser(anyLong());
        verifyNoInteractions(rbac);
    }

    @Test void emptyRoleCodesAreRejectedBeforeAuthorize() {
        expect(() -> service.replaceRoles(new ReplaceUserRolesCommand(
                19, Set.of(), 7, Set.of("PLATFORM_ADMIN"))), ErrorCode.VALIDATION_FAILED);
        verifyNoInteractions(principals, repository, rbac);
    }

    @Test void missingUserStillGrantedIsNotFound() {
        actor();
        when(repository.lockUser(19)).thenReturn(Optional.empty());
        expect(() -> service.replaceRoles(COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).replaceRoles(anyLong(), any(), anyLong(), any());
        verifyNoInteractions(rbac);
    }

    @Test void missingUserThenCurrentGrantRevocationIsDeniedNotFound() {
        actor();
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.lockUser(19)).thenAnswer(i -> {
            after.set(true);
            return Optional.empty();
        });
        expect(() -> service.replaceRoles(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).replaceRoles(anyLong(), any(), anyLong(), any());
        verifyNoInteractions(rbac);
    }

    @Test void missingUserThenIdentityChangeIsDeniedNotFound() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("rbac:manage"))));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.lockPlatformAdminRole()).thenReturn(OptionalLong.of(5));
        when(repository.lockUser(19)).thenAnswer(i -> {
            id.set(8);
            return Optional.empty();
        });
        expect(() -> service.replaceRoles(COMMAND), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).replaceRoles(anyLong(), any(), anyLong(), any());
        verifyNoInteractions(rbac);
    }

    @Test void actorMismatchIsDeniedBeforeLookup() {
        actor();
        expect(() -> service.replaceRoles(new ReplaceUserRolesCommand(
                19, Set.of("CUSTOMER_SERVICE"), 8, Set.of("PLATFORM_ADMIN"))), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).lockUser(anyLong());
        verifyNoInteractions(rbac);
    }

    @Test void successfulReplaceRechecksThenInvalidates() {
        actor();
        when(repository.lockUser(19)).thenReturn(Optional.of(new ManagedUser(19, "ACTIVE")));
        when(repository.findActiveRoles()).thenReturn(List.of(
                new RoleDefinition(1, "CUSTOMER"),
                new RoleDefinition(2, "CUSTOMER_SERVICE"),
                new RoleDefinition(5, "PLATFORM_ADMIN")));
        when(repository.findAssignedRoleCodes(19)).thenReturn(Set.of("CUSTOMER"));
        var result = service.replaceRoles(COMMAND);
        assertThat(result.changed()).isTrue();
        assertThat(result.roleCodes()).containsExactly("CUSTOMER_SERVICE");
        verify(repository).replaceRoles(anyLong(), any(), anyLong(), any());
        verify(rbac).invalidateForCommittedChange(19);
    }
}
