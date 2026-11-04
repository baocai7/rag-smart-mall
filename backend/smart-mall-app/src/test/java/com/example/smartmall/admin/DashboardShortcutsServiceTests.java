package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import com.example.smartmall.admin.application.DashboardShortcutsService;
import com.example.smartmall.admin.domain.DashboardShortcutRepository;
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

class DashboardShortcutsServiceTests {
    final Clock clock=Clock.fixed(Instant.parse("2026-10-24T15:00:00Z"),ZoneOffset.UTC);
    final DashboardShortcutRepository repository=mock(DashboardShortcutRepository.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final DashboardShortcutsService service=new DashboardShortcutsService(clock,repository,principals);
    DashboardShortcutsService.Snapshot read(Set<String> roles,String... permissions) { return service.read(new CurrentPrincipal(7,roles,Set.of(permissions))); }
    void code(Runnable work,ErrorCode expected) {
        assertThatThrownBy(work::run).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(expected));
    }
    @BeforeEach void currentGrant() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage"))));
        when(repository.mayRead(eq(7L), anySet())).thenReturn(true);
    }
    @Test void missingIdentityAndRolesWithoutAnyAuthorizedWorkAreaAreDenied() {
        assertThatThrownBy(()->service.read(null)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        assertThatThrownBy(()->read(Set.of("CUSTOMER"),"catalog:manage","health:read")).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->read(Set.of("PRODUCT_OPERATOR"))).isInstanceOf(ApiException.class);
        verify(repository,never()).mayRead(anyLong(), anySet());
    }
    @Test void productIndexNeedsBothPermissionsAndKnowledgeDoesNotBorrowCatalogAuthority() {
        var onlyCatalog=read(Set.of("PRODUCT_OPERATOR"),"catalog:manage");
        assertThat(onlyCatalog.items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("CATALOG_PRODUCTS");
        var knowledge=read(Set.of("PRODUCT_OPERATOR"),"knowledge:manage","index-job:manage");
        assertThat(knowledge.items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS");
        var index=read(Set.of("PRODUCT_OPERATOR"),"catalog:manage","index-job:manage");
        assertThat(index.items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS");
    }
    @Test void supportAndFulfillmentShowOnlyIndividuallyAuthorizedLinks() {
        assertThat(read(Set.of("CUSTOMER_SERVICE"),"faq:manage").items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("FAQ_REVIEW");
        assertThat(read(Set.of("FULFILLMENT_OPERATOR"),"inventory:manage").items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("INVENTORY_ADJUSTMENTS");
    }
    @Test void platformRoleDoesNotImplicitlyTakeOtherWorkRoleShortcuts() {
        var result=read(Set.of("PLATFORM_ADMIN"),"health:read","audit:read","rbac:manage","catalog:manage","fulfillment:manage","faq:manage");
        assertThat(result.items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("PLATFORM_HEALTH","AUDIT_LOGS","RBAC_ASSIGNMENTS");
    }
    @Test void multipleRolesHaveStableUniqueUnionAndPermissionRemovalTakesEffectOnNextProjection() {
        var roles=Set.of("PRODUCT_OPERATOR","CUSTOMER_SERVICE");
        var combined=read(roles,"catalog:manage","cs-conversation:read","faq:manage");
        assertThat(combined.items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("CATALOG_PRODUCTS","SUPPORT_CONVERSATIONS","FAQ_REVIEW");
        assertThat(combined.generatedAt()).isEqualTo(clock.instant());
        assertThat(read(roles,"catalog:manage").items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("CATALOG_PRODUCTS");
        assertThatThrownBy(()->combined.items().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    @Test void destinationsAreFixedLocalPathsAndP1CapabilitiesAreNotSuggested() {
        var result=read(Set.of("PRODUCT_OPERATOR","CUSTOMER_SERVICE","FULFILLMENT_OPERATOR","PLATFORM_ADMIN"),"catalog:manage","index-job:manage","knowledge:manage","cs-conversation:read","faq:manage","fulfillment:manage","inventory:manage","health:read","audit:read","rbac:manage","mcp-tool:manage","cs-conversation:takeover","ai-quality:read");
        assertThat(result.items()).hasSize(11);
        assertThat(result.items()).allMatch(i->i.route().startsWith("/") && !i.route().startsWith("//") && !i.route().contains("?") && !i.route().contains(":"));
        assertThat(result.items()).extracting(DashboardShortcutsService.Shortcut::route).doesNotContain("/cs/takeover","/cs/quality","/cs/golden-set","/governance/mcp");
    }
    @Test void currentDatabaseRevocationStopsShortcutsBeforeReturn() {
        when(repository.mayRead(eq(7L), anySet())).thenReturn(false);
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.ACCESS_DENIED);
        verify(repository).mayRead(eq(7L), eq(Set.of("CATALOG_PRODUCTS")));
    }
    @Test void projectionThenCurrentGrantRevocationWithholdsShortcuts() {
        var after=new AtomicBoolean();
        when(repository.mayRead(eq(7L), anySet())).thenAnswer(i->{
            boolean allowed=!after.get();
            after.set(true);
            return allowed;
        });
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.ACCESS_DENIED);
        verify(repository,times(2)).mayRead(eq(7L), eq(Set.of("CATALOG_PRODUCTS")));
    }
    @Test void projectionThenIdentityChangeWithholdsShortcuts() {
        var id=new AtomicLong(7);
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage"))));
        when(repository.mayRead(anyLong(), anySet())).thenReturn(true);
        when(repository.mayRead(eq(7L), anySet())).thenAnswer(i->{
            id.set(8);
            return true;
        });
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.ACCESS_DENIED);
    }
    @Test void currentAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayRead(eq(7L), anySet())).thenThrow(new DataAccessResourceFailureException("private pool details"));
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    @Test void projectionThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayRead(eq(7L), anySet())).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository,times(2)).mayRead(eq(7L), eq(Set.of("CATALOG_PRODUCTS")));
    }
    @Test void absentAuthenticationDuringCurrentCheckStopsShortcutsBeforeReturn() {
        when(principals.current()).thenReturn(Optional.empty());
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.UNAUTHORIZED);
        verify(repository,never()).mayRead(anyLong(), anySet());
    }
    @Test void actorIdentityMismatchStopsShortcutsBeforeReturn() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8,Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage"))));
        when(repository.mayRead(anyLong(), anySet())).thenReturn(true);
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.ACCESS_DENIED);
        verify(repository,never()).mayRead(anyLong(), anySet());
    }
}
