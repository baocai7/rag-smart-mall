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

class DashboardFulfillmentTasksServiceTests {
    final DashboardTaskRepository repository=mock(DashboardTaskRepository.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final DashboardTasksService service=new DashboardTasksService(repository,Clock.systemUTC(),principals);
    final DashboardTaskQuery query=new DashboardTaskQuery(DashboardMetric.FULFILLMENT_WAITING,1,10);
    final CurrentPrincipal worker=new CurrentPrincipal(7,Set.of("FULFILLMENT_OPERATOR"),Set.of("fulfillment:manage"));
    DashboardTaskRepository.Row row(String warehouse,String status) { return new DashboardTaskRepository.Row("9:"+warehouse,"9","FULFILLMENT_GROUP",status,LocalDateTime.of(2026,10,25,0,0),null,warehouse); }
    void denied(CurrentPrincipal actor) { assertThatThrownBy(()->service.read(actor,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED)); }
    @BeforeEach void currentGrant() {
        when(principals.current()).thenReturn(Optional.of(worker));
        when(repository.mayRead(anyLong(), any())).thenReturn(true);
    }
    @Test void fulfillmentWorkRoleIsRequiredEvenForAnAdministrator() {
        for(String role:List.of("PLATFORM_ADMIN","PRODUCT_OPERATOR","CUSTOMER_SERVICE","CUSTOMER")) denied(new CurrentPrincipal(7,Set.of(role),worker.permissions()));
        verifyNoInteractions(repository);
    }
    @Test void workRoleRequiresItsOwnFulfillmentPermission() {
        denied(new CurrentPrincipal(7,worker.roles(),Set.of("inventory:manage")));verifyNoInteractions(repository);
    }
    @Test void currentActorIdIsAlwaysUsedForTheWarehouseScope() {
        when(repository.findFulfillmentPage(query,7,false)).thenReturn(new DashboardTaskRepository.Page(0,List.of()));
        var result=service.read(worker,query);assertThat(result.total()).isZero();verify(repository).findFulfillmentPage(query,7,false);verify(repository,never()).findPage(any());
    }
    @Test void onlyAnExplicitAdminFulfillmentCombinationGetsAllWarehouses() {
        when(repository.findFulfillmentPage(query,7,true)).thenReturn(new DashboardTaskRepository.Page(0,List.of()));
        service.read(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN","FULFILLMENT_OPERATOR"),worker.permissions()),query);
        verify(repository).findFulfillmentPage(query,7,true);
    }
    @Test void splitOrderGroupsHaveUniqueIdsAndExplicitWarehouseMetadata() {
        when(repository.findFulfillmentPage(query,7,false)).thenReturn(new DashboardTaskRepository.Page(2,List.of(row("8","PAID"),row("10","PICKING"))));
        var result=service.read(worker,query);assertThat(result.items()).extracting(DashboardTasksService.Item::id).containsExactly("9:8","9:10");
        assertThat(result.items()).allSatisfy(i->{assertThat(i.resourceId()).isEqualTo("9");assertThat(i.warehouseId()).isNotBlank();assertThat(i.route()).isEqualTo("/fulfillment/queue");assertThat(i.errorCode()).isNull();});
        assertThatThrownBy(()->result.items().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    @Test void invalidGroupWarehouseStatusOrErrorFailsClosed() {
        var mismatch=new DashboardTaskRepository.Row("9:wrong","9","FULFILLMENT_GROUP","PAID",LocalDateTime.now(),null,"8");
        var error=new DashboardTaskRepository.Row("9:8","9","FULFILLMENT_GROUP","PAID",LocalDateTime.now(),"synthetic-private-error","8");
        for(var invalid:List.of(row("8","SHIPPED"),row("invalid","PAID"),mismatch,error)) {
            when(repository.findFulfillmentPage(query,7,false)).thenReturn(new DashboardTaskRepository.Page(1,List.of(invalid)));
            assertThatThrownBy(()->service.read(worker,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        }
    }
    @Test void dependencyFailureCannotBecomeAnEmptyWarehouseQueue() {
        when(repository.findFulfillmentPage(query,7,false)).thenThrow(new DataAccessResourceFailureException("synthetic-private-error"));
        assertThatThrownBy(()->service.read(worker,query)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE)).hasMessage("Dashboard tasks are temporarily unavailable.");
    }
}
