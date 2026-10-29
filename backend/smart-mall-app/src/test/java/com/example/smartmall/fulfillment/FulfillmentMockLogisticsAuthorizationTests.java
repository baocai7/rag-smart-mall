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

class FulfillmentMockLogisticsAuthorizationTests {
    private final FulfillmentManagementAccess access=mock(FulfillmentManagementAccess.class);
    private final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    private final FulfillmentManagementAuthorization guard=new FulfillmentManagementAuthorization(access,principals);
    private final WarehouseAccessScope admin=new WarehouseAccessScope(7,true);

    @BeforeEach void principal() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,
                Set.of("PLATFORM_ADMIN"),Set.of("fulfillment:manage"))));
    }

    @Test void mockAdmissionUsesItsOwnAdministratorGrantWithoutRequiringOrderRead() {
        when(access.findMockLogisticsScope(7)).thenReturn(Optional.of(admin));
        assertThat(guard.requireMockLogisticsScope()).isEqualTo(admin);
        verify(access,never()).findCurrentScope(anyLong());
    }

    @Test void cachedAdministratorCannotReplaceAbsentCurrentAdministratorGrant() {
        when(access.findMockLogisticsScope(7)).thenReturn(Optional.empty());
        assertCode(guard::requireMockLogisticsScope,ErrorCode.ACCESS_DENIED);
    }

    @Test void missingIdentityDoesNotQueryEitherGrant() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(guard::requireMockLogisticsScope,ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(access);
    }

    @Test void mockAuthorizationDependencyFailureIsFixed503() {
        when(access.findMockLogisticsScope(7)).thenThrow(new DataAccessResourceFailureException("private driver detail"));
        assertThatThrownBy(guard::requireMockLogisticsScope).isInstanceOfSatisfying(ApiException.class,e -> {
            assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
            assertThat(e.getMessage()).doesNotContain("private driver");
        });
    }

    @Test void finalMockCheckDoesNotFallBackToOrdinaryDualGrant() {
        when(access.findMockLogisticsScope(7)).thenReturn(Optional.empty());
        assertCode(() -> guard.recheckMockLogistics(admin),ErrorCode.ACCESS_DENIED);
        verify(access,never()).findCurrentScope(anyLong());
    }

    @Test void finalMockCheckRejectsChangedActorScope() {
        when(access.findMockLogisticsScope(7)).thenReturn(Optional.of(new WarehouseAccessScope(8,true)));
        assertCode(() -> guard.recheckMockLogistics(admin),ErrorCode.ACCESS_DENIED);
    }

    private void assertCode(Runnable action,ErrorCode expected) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(expected));
    }
}
