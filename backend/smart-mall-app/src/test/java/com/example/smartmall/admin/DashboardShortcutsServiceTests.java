package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.admin.application.DashboardShortcutsService;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class DashboardShortcutsServiceTests {
    final Clock clock=Clock.fixed(Instant.parse("2026-10-24T15:00:00Z"),ZoneOffset.UTC);
    final DashboardShortcutsService service=new DashboardShortcutsService(clock);
    DashboardShortcutsService.Snapshot read(Set<String> roles,String... permissions) { return service.read(new CurrentPrincipal(7,roles,Set.of(permissions))); }
    @Test void missingIdentityAndRolesWithoutAnyAuthorizedWorkAreaAreDenied() {
        assertThatThrownBy(()->service.read(null)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        assertThatThrownBy(()->read(Set.of("CUSTOMER"),"catalog:manage","health:read")).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->read(Set.of("PRODUCT_OPERATOR"))).isInstanceOf(ApiException.class);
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
}
