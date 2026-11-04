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

class DashboardSupportTasksServiceTests {
    final DashboardTaskRepository repository=mock(DashboardTaskRepository.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final DashboardTasksService service=new DashboardTasksService(repository,Clock.systemUTC(),principals);
    final DashboardTaskQuery query=new DashboardTaskQuery(DashboardMetric.SUPPORT_ACTIVE,1,10);
    final CurrentPrincipal support=new CurrentPrincipal(7,Set.of("CUSTOMER_SERVICE"),Set.of("cs-conversation:read"));
    DashboardTaskRepository.Row row(String status,String error) { return new DashboardTaskRepository.Row("9","9","SUPPORT_CONVERSATION",status,LocalDateTime.of(2026,10,25,0,0),error); }
    void denied(CurrentPrincipal actor) { assertThatThrownBy(()->service.read(actor,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED)); }
    @BeforeEach void currentGrant() {
        when(principals.current()).thenReturn(Optional.of(support));
        when(repository.mayRead(anyLong(), any())).thenReturn(true);
    }
    @Test void customerServiceWorkRoleIsRequiredDespiteAReadPermission() {
        for(String role:List.of("PLATFORM_ADMIN","PRODUCT_OPERATOR","FULFILLMENT_OPERATOR","CUSTOMER")) denied(new CurrentPrincipal(7,Set.of(role),support.permissions()));
        verifyNoInteractions(repository);
    }
    @Test void theWorkRoleAloneCannotReadConversations() {
        denied(new CurrentPrincipal(7,support.roles(),Set.of()));verifyNoInteractions(repository);
    }
    @Test void activeSessionsExposeOnlyTheFixedInboxProjection() {
        when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(row("ACTIVE",null))));
        var result=service.read(support,query);assertThat(result.total()).isEqualTo(1);var item=result.items().getFirst();
        assertThat(item.route()).isEqualTo("/cs/inbox");assertThat(item.errorCode()).isNull();assertThat(item.resourceId()).isEqualTo(item.id());
        assertThatThrownBy(()->result.items().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    @Test void explicitAdminCustomerServiceCombinationCanReadTheQueue() {
        when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(0,List.of()));
        var result=service.read(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN","CUSTOMER_SERVICE"),support.permissions()),query);
        assertThat(result.metric()).isEqualTo("SUPPORT_ACTIVE");assertThat(result.items()).isEmpty();
    }
    @Test void closedDeletedOrUnsafeSessionProjectionsFailClosed() {
        var wrongResource=new DashboardTaskRepository.Row("9","8","SUPPORT_CONVERSATION","ACTIVE",LocalDateTime.now(),null);
        for(var invalid:List.of(row("CLOSED",null),row("DELETED",null),row("ACTIVE","INDEX_JOB_FAILED"),wrongResource)) {
            when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(invalid)));
            assertThatThrownBy(()->service.read(support,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        }
    }
    @Test void dependencyFailureDoesNotBecomeAnEmptySupportQueue() {
        when(repository.findPage(query)).thenThrow(new DataAccessResourceFailureException("synthetic-private-error"));
        assertThatThrownBy(()->service.read(support,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE)).hasMessage("Dashboard tasks are temporarily unavailable.");
    }
}
