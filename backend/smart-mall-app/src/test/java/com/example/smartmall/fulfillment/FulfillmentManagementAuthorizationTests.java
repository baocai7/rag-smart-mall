package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class FulfillmentManagementAuthorizationTests {
    private final FulfillmentManagementAccess access = mock(FulfillmentManagementAccess.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final FulfillmentManagementAuthorization authorization =
            new FulfillmentManagementAuthorization(access, principals);

    @BeforeEach
    void principal() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                956001, Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
    }

    @Test
    void cachedAdministratorCannotExpandCurrentDatabaseWarehouseScope() {
        WarehouseAccessScope scoped = new WarehouseAccessScope(956001, false);
        when(access.findCurrentScope(956001)).thenReturn(Optional.of(scoped));
        assertThat(authorization.requireCurrentScope()).isEqualTo(scoped);
    }

    @Test
    void databaseAdministratorGetsGlobalScopeWithoutTrustingCachedRoles() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                956001, Set.of("FULFILLMENT_OPERATOR"), Set.of("inventory:manage"))));
        when(access.findCurrentScope(956001)).thenReturn(
                Optional.of(new WarehouseAccessScope(956001, true)));
        assertThat(authorization.requireCurrentScope().allWarehouses()).isTrue();
    }

    @Test
    void cachedPermissionCannotOverrideAbsentCurrentDatabaseAuthorization() {
        when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
        assertCode(authorization::requireCurrentScope, ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingPrincipalIsUnauthorizedWithoutQueryingDatabase() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(authorization::requireCurrentScope, ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(access);
    }

    @Test
    void databaseFailureIsUnavailableWithFixedMessage() {
        when(access.findCurrentScope(956001)).thenThrow(
                new DataAccessResourceFailureException("driver connection secret"));
        assertThatThrownBy(authorization::requireCurrentScope)
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
                    assertThat(exception.getMessage()).doesNotContain("secret");
                });
    }

    @Test
    void recheckRejectsDatabaseRevocation() {
        when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
        assertCode(() -> authorization.recheck(new WarehouseAccessScope(956001, false)),
                ErrorCode.ACCESS_DENIED);
    }

    @Test
    void recheckRejectsGlobalScopeChangeBeforeReturningPriorData() {
        when(access.findCurrentScope(956001)).thenReturn(
                Optional.of(new WarehouseAccessScope(956001, false)));
        assertCode(() -> authorization.recheck(new WarehouseAccessScope(956001, true)),
                ErrorCode.ACCESS_DENIED);
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
