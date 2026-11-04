package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.application.DashboardTasksService;
import com.example.smartmall.admin.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class DashboardTasksServiceTests {
    final DashboardTaskRepository repository=mock(DashboardTaskRepository.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final Clock clock=Clock.fixed(Instant.parse("2026-10-25T00:00:00Z"),ZoneOffset.UTC);
    final DashboardTasksService service=new DashboardTasksService(repository,clock,principals);
    final CurrentPrincipal product=new CurrentPrincipal(7,Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","knowledge:manage","index-job:manage"));
    DashboardTaskQuery query(DashboardMetric metric) { return new DashboardTaskQuery(metric,1,10); }
    DashboardTaskRepository.Row row(String type,String status,String error) { return new DashboardTaskRepository.Row("9","8",type,status,LocalDateTime.of(2026,10,25,0,0),error); }
    void code(Runnable work,ErrorCode code) { assertThatThrownBy(work::run).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(code)); }
    @BeforeEach void currentGrant() {
        when(principals.current()).thenReturn(Optional.of(product));
        when(repository.mayRead(eq(7L), any())).thenReturn(true);
    }
    @Test void unauthorizedActorsNeverReachTheTaskRepository() {
        var query=query(DashboardMetric.CATALOG_REVIEW);
        code(()->service.read(null,query),ErrorCode.UNAUTHORIZED);
        code(()->service.read(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),product.permissions()),query),ErrorCode.ACCESS_DENIED);
        code(()->service.read(new CurrentPrincipal(7,Set.of("CUSTOMER_SERVICE"),product.permissions()),query),ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository);
    }
    @Test void eachMetricRequiresItsOwnCompletePermissionSet() {
        var partial=new CurrentPrincipal(7,Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","knowledge:manage"));
        code(()->service.read(partial,query(DashboardMetric.PRODUCT_INDEX_FAILURES)),ErrorCode.ACCESS_DENIED);
        code(()->service.read(partial,query(DashboardMetric.KNOWLEDGE_INDEX_FAILURES)),ErrorCode.ACCESS_DENIED);
        code(()->service.read(new CurrentPrincipal(7,Set.of("PRODUCT_OPERATOR"),Set.of("index-job:manage")),query(DashboardMetric.PRODUCT_INDEX_FAILURES)),ErrorCode.ACCESS_DENIED);
        verifyNoInteractions(repository);
    }
    @Test void productReviewProjectsOnlyIdentifiersStatusAndFixedLocalRoute() {
        var query=query(DashboardMetric.CATALOG_REVIEW);when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(row("PRODUCT_REVIEW","PENDING_REVIEW",null))));
        var result=service.read(product,query);assertThat(result.generatedAt()).isEqualTo(clock.instant());assertThat(result.total()).isEqualTo(1);
        assertThat(result.items().getFirst().route()).isEqualTo("/catalog/products/8");assertThat(result.items().getFirst().errorCode()).isNull();
        assertThatThrownBy(()->result.items().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    @Test void indexFailureRoutesRemainBoundedAndDoNotAuthorizeRetry() {
        for(var metric:List.of(DashboardMetric.PRODUCT_INDEX_FAILURES,DashboardMetric.KNOWLEDGE_INDEX_FAILURES)) {
            var query=query(metric);String type=metric==DashboardMetric.PRODUCT_INDEX_FAILURES?"PRODUCT_DELETE":"KNOWLEDGE_INDEX";
            when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(row(type,"FAILED","INDEX_JOB_FAILED"))));
            var result=service.read(product,query);assertThat(result.items().getFirst().route()).isEqualTo(metric==DashboardMetric.PRODUCT_INDEX_FAILURES?"/index-sync":"/knowledge/jobs");
            assertThat(result.items().getFirst().errorCode()).isEqualTo("INDEX_JOB_FAILED");
        }
    }
    @Test void databaseFailureIs503WithoutInventingAnEmptyPage() {
        var query=query(DashboardMetric.CATALOG_REVIEW);when(repository.findPage(query)).thenThrow(new DataAccessResourceFailureException("synthetic-private-db-body"));
        code(()->service.read(product,query),ErrorCode.DEPENDENCY_UNAVAILABLE);
        assertThatThrownBy(()->service.read(product,query)).hasMessage("Dashboard tasks are temporarily unavailable.");
    }
    @Test void invalidProjectionFailsClosedRatherThanLeakingForeignOrUnsafeRows() {
        var query=query(DashboardMetric.PRODUCT_INDEX_FAILURES);
        for(var invalid:List.of(row("KNOWLEDGE_INDEX","FAILED","INDEX_JOB_FAILED"),row("PRODUCT_UPSERT","RETRY_WAIT","INDEX_JOB_FAILED"),row("PRODUCT_UPSERT","FAILED","synthetic-private-error"))) {
            when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(invalid)));
            code(()->service.read(product,query),ErrorCode.DEPENDENCY_UNAVAILABLE);
        }
    }
    @Test void queryBoundsAndBeyondLastPageAreExplicit() {
        assertThatThrownBy(()->new DashboardTaskQuery(null,1,10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new DashboardTaskQuery(DashboardMetric.CATALOG_REVIEW,201,10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new DashboardTaskQuery(DashboardMetric.CATALOG_REVIEW,1,51)).isInstanceOf(IllegalArgumentException.class);
        var query=new DashboardTaskQuery(DashboardMetric.CATALOG_REVIEW,2,10);when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of()));
        var empty=service.read(product,query);assertThat(empty.total()).isEqualTo(1);assertThat(empty.items()).isEmpty();
    }
    @Test void currentDatabaseRevocationStopsTasksBeforeQuery() {
        when(repository.mayRead(eq(7L), any())).thenReturn(false);
        code(()->service.read(product,query(DashboardMetric.CATALOG_REVIEW)),ErrorCode.ACCESS_DENIED);
        verify(repository,never()).findPage(any());
    }
    @Test void pageThenCurrentGrantRevocationWithholdsTasks() {
        var after=new AtomicBoolean();
        when(repository.mayRead(eq(7L), any())).thenAnswer(i->!after.get());
        var query=query(DashboardMetric.CATALOG_REVIEW);
        when(repository.findPage(query)).thenAnswer(i->{
            after.set(true);
            return new DashboardTaskRepository.Page(1,List.of(row("PRODUCT_REVIEW","PENDING_REVIEW",null)));
        });
        code(()->service.read(product,query),ErrorCode.ACCESS_DENIED);
        verify(repository).findPage(query);
    }
    @Test void pageThenIdentityChangeWithholdsTasks() {
        var id=new AtomicLong(7);
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),product.roles(),product.permissions())));
        when(repository.mayRead(anyLong(), any())).thenReturn(true);
        var query=query(DashboardMetric.CATALOG_REVIEW);
        when(repository.findPage(query)).thenAnswer(i->{
            id.set(8);
            return new DashboardTaskRepository.Page(1,List.of(row("PRODUCT_REVIEW","PENDING_REVIEW",null)));
        });
        code(()->service.read(product,query),ErrorCode.ACCESS_DENIED);
    }
    @Test void currentAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayRead(eq(7L), any())).thenThrow(new DataAccessResourceFailureException("private pool details"));
        code(()->service.read(product,query(DashboardMetric.CATALOG_REVIEW)),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository,never()).findPage(any());
    }
    @Test void pageThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayRead(eq(7L), any())).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        var query=query(DashboardMetric.CATALOG_REVIEW);
        when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(row("PRODUCT_REVIEW","PENDING_REVIEW",null))));
        code(()->service.read(product,query),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findPage(query);
    }
    @Test void absentAuthenticationDuringCurrentCheckStopsTasksBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        code(()->service.read(product,query(DashboardMetric.CATALOG_REVIEW)),ErrorCode.UNAUTHORIZED);
        verify(repository,never()).findPage(any());
    }
    @Test void actorIdentityMismatchStopsTasksBeforeQuery() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8,product.roles(),product.permissions())));
        when(repository.mayRead(anyLong(), any())).thenReturn(true);
        code(()->service.read(product,query(DashboardMetric.CATALOG_REVIEW)),ErrorCode.ACCESS_DENIED);
        verify(repository,never()).findPage(any());
    }
}
