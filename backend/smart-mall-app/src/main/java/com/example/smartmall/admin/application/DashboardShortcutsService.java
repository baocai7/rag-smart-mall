package com.example.smartmall.admin.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/** B01 work-area shortcuts, not a replacement permission tree or authority to execute destination actions. */
@Service
public class DashboardShortcutsService {
    private static final List<Definition> DEFINITIONS=List.of(
            definition("CATALOG_PRODUCTS","商品管理","/catalog/products","PRODUCT_OPERATOR","catalog:manage"),
            definition("PRODUCT_INDEX_JOBS","商品索引任务","/index-sync","PRODUCT_OPERATOR","catalog:manage","index-job:manage"),
            definition("KNOWLEDGE_SOURCES","知识来源","/knowledge/sources","PRODUCT_OPERATOR","knowledge:manage"),
            definition("KNOWLEDGE_JOBS","知识任务","/knowledge/jobs","PRODUCT_OPERATOR","knowledge:manage"),
            definition("SUPPORT_CONVERSATIONS","咨询队列","/cs/inbox","CUSTOMER_SERVICE","cs-conversation:read"),
            definition("FAQ_REVIEW","FAQ 管理","/cs/faq","CUSTOMER_SERVICE","faq:manage"),
            definition("FULFILLMENT_QUEUE","待履约队列","/fulfillment/queue","FULFILLMENT_OPERATOR","fulfillment:manage"),
            definition("INVENTORY_ADJUSTMENTS","库存盘点调整","/fulfillment/inventory","FULFILLMENT_OPERATOR","inventory:manage"),
            definition("PLATFORM_HEALTH","健康与任务","/governance/health","PLATFORM_ADMIN","health:read"),
            definition("AUDIT_LOGS","审计日志","/governance/audit","PLATFORM_ADMIN","audit:read"),
            definition("RBAC_ASSIGNMENTS","用户角色","/system/user-roles","PLATFORM_ADMIN","rbac:manage"));
    private final Clock clock;
    public DashboardShortcutsService(Clock clock) { this.clock=clock; }
    public Snapshot read(CurrentPrincipal actor) {
        if(actor==null || actor.userId()<=0) throw new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.");
        var items=DEFINITIONS.stream().filter(d->actor.roles().contains(d.role()) && actor.permissions().containsAll(d.permissions()))
                .map(d->new Shortcut(d.code(),d.title(),d.route())).toList();
        if(items.isEmpty()) throw new ApiException(ErrorCode.ACCESS_DENIED,"No authorized work-area shortcut is available.");
        return new Snapshot(clock.instant(),items);
    }
    private static Definition definition(String code,String title,String route,String role,String... permissions) {
        return new Definition(code,title,route,role,Set.of(permissions));
    }
    private record Definition(String code,String title,String route,String role,Set<String> permissions) { }
    public record Snapshot(Instant generatedAt,List<Shortcut> items) { }
    public record Shortcut(String code,String title,String route) { }
}
