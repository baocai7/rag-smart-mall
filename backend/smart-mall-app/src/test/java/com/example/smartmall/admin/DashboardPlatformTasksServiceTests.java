package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.application.DashboardTasksService;
import com.example.smartmall.admin.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class DashboardPlatformTasksServiceTests {
    final DashboardTaskRepository repository=mock(DashboardTaskRepository.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final DashboardTasksService service=new DashboardTasksService(repository,Clock.systemUTC(),principals);
    final DashboardTaskQuery query=new DashboardTaskQuery(DashboardMetric.PLATFORM_ALERTS,1,10);
    final CurrentPrincipal admin=new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("health:read","alert:manage"));
    DashboardTaskRepository.Row row(String status,String error) { return new DashboardTaskRepository.Row("9","9","PLATFORM_ALERT",status,LocalDateTime.of(2026,10,25,0,0),error); }
    void denied(CurrentPrincipal actor) { assertThatThrownBy(()->service.read(actor,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED)); }
    @BeforeEach void currentGrant() {
        when(principals.current()).thenReturn(Optional.of(admin));
        when(repository.mayRead(anyLong(), any())).thenReturn(true);
    }
    @Test void platformWorkRoleIsRequiredEvenWithBothPermissions() {
        for(String role:List.of("PRODUCT_OPERATOR","CUSTOMER_SERVICE","FULFILLMENT_OPERATOR","CUSTOMER")) denied(new CurrentPrincipal(7,Set.of(role),admin.permissions()));
        verifyNoInteractions(repository);
    }
    @Test void countPermissionAloneCannotBypassExistingAlertReadPermission() {
        denied(new CurrentPrincipal(7,admin.roles(),Set.of("health:read")));
        denied(new CurrentPrincipal(7,admin.roles(),Set.of("alert:manage")));
        verifyNoInteractions(repository);
    }
    @Test void openAndAcknowledgedAlertsExposeOnlyTheFixedProjection() {
        when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(2,List.of(row("OPEN",null),row("ACKNOWLEDGED",null))));
        var result=service.read(admin,query);assertThat(result.total()).isEqualTo(2);assertThat(result.items()).allSatisfy(i->{assertThat(i.route()).isEqualTo("/governance/health");assertThat(i.errorCode()).isNull();});
        assertThatThrownBy(()->result.items().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    @Test void explicitCombinedWorkRolesRetainThePlatformSlice() {
        when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(0,List.of()));
        var result=service.read(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN","PRODUCT_OPERATOR"),admin.permissions()),query);
        assertThat(result.metric()).isEqualTo("PLATFORM_ALERTS");assertThat(result.items()).isEmpty();
    }
    @Test void closedUnknownOrUnsafeAlertProjectionsFailClosed() {
        var changedResource=new DashboardTaskRepository.Row("9","8","PLATFORM_ALERT","OPEN",LocalDateTime.now(),null);
        for(var invalid:List.of(row("CLOSED",null),row("unexpected",null),row("OPEN","INDEX_JOB_FAILED"),changedResource)) {
            when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(invalid)));
            assertThatThrownBy(()->service.read(admin,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        }
    }
    @Test void dependencyFailureDoesNotBecomeAZeroAlertTotal() {
        when(repository.findPage(query)).thenThrow(new DataAccessResourceFailureException("synthetic-private-error"));
        assertThatThrownBy(()->service.read(admin,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE)).hasMessage("Dashboard tasks are temporarily unavailable.");
    }
}
