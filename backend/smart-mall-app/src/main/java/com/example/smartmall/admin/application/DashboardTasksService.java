package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class DashboardTasksService {
    private final DashboardTaskRepository repository;
    private final Clock clock;
    public DashboardTasksService(DashboardTaskRepository repository,Clock clock) { this.repository=repository;this.clock=clock; }
    public Snapshot read(CurrentPrincipal actor,DashboardTaskQuery query) {
        if(actor==null || actor.userId()<=0) throw new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.");
        if(query==null) throw new ApiException(ErrorCode.VALIDATION_FAILED,"A dashboard task query is required.");
        Set<String> required=switch(query.metric()) {
            case CATALOG_REVIEW -> Set.of("catalog:manage");
            case PRODUCT_INDEX_FAILURES -> Set.of("catalog:manage","index-job:manage");
            case KNOWLEDGE_INDEX_FAILURES -> Set.of("knowledge:manage","index-job:manage");
            case FULFILLMENT_WAITING -> Set.of("fulfillment:manage");
            case SUPPORT_ACTIVE -> Set.of("cs-conversation:read");
            case PLATFORM_ALERTS -> Set.of("health:read","alert:manage");
            default -> throw new ApiException(ErrorCode.VALIDATION_FAILED,"Unsupported dashboard task metric.");
        };
        String role=query.metric()==DashboardMetric.PLATFORM_ALERTS?"PLATFORM_ADMIN":query.metric()==DashboardMetric.SUPPORT_ACTIVE?"CUSTOMER_SERVICE":query.metric()==DashboardMetric.FULFILLMENT_WAITING?"FULFILLMENT_OPERATOR":"PRODUCT_OPERATOR";
        if(!actor.roles().contains(role) || !actor.permissions().containsAll(required)) {
            throw new ApiException(ErrorCode.ACCESS_DENIED,"The requested work-area task list is not authorized.");
        }
        DashboardTaskRepository.Page page;
        try { page=query.metric()==DashboardMetric.FULFILLMENT_WAITING?repository.findFulfillmentPage(query,actor.userId(),actor.roles().contains("PLATFORM_ADMIN")):repository.findPage(query); } catch(DataAccessException | org.springframework.transaction.CannotCreateTransactionException ex) { throw unavailable(); }
        if(page==null || page.items().size()>query.size() || !page.items().isEmpty() && query.offset()+page.items().size()>page.total()
                || page.items().stream().anyMatch(row->!valid(row,query.metric()))) throw unavailable();
        String route=switch(query.metric()) { case CATALOG_REVIEW -> "/catalog/products";case PRODUCT_INDEX_FAILURES -> "/index-sync";case PLATFORM_ALERTS -> "/governance/health";case SUPPORT_ACTIVE -> "/cs/inbox";case FULFILLMENT_WAITING -> "/fulfillment/queue";default -> "/knowledge/jobs"; };
        var items=page.items().stream().map(row->new Item(row.id(),row.resourceId(),row.taskType(),row.status(),row.updatedAt(),row.errorCode(),
                query.metric()==DashboardMetric.CATALOG_REVIEW?route+"/"+row.resourceId():route,row.warehouseId())).toList();
        return new Snapshot(clock.instant(),query.metric().name(),page.total(),query.page(),query.size(),items);
    }
    private boolean valid(DashboardTaskRepository.Row row,DashboardMetric metric) {
        if(metric==DashboardMetric.FULFILLMENT_WAITING) return row!=null && numeric(row.resourceId()) && numeric(row.warehouseId())
                && (row.resourceId()+":"+row.warehouseId()).equals(row.id()) && row.updatedAt()!=null && row.errorCode()==null
                && "FULFILLMENT_GROUP".equals(row.taskType()) && Set.of("PAID","PICKING").contains(row.status()==null?"":row.status());
        if(row==null || row.warehouseId()!=null || row.id()==null || !row.id().matches("[1-9][0-9]{0,19}") || row.resourceId()==null
                || !row.resourceId().matches("[1-9][0-9]{0,19}") || row.updatedAt()==null
                || (metric==DashboardMetric.PRODUCT_INDEX_FAILURES || metric==DashboardMetric.KNOWLEDGE_INDEX_FAILURES) && !DashboardTaskRepository.SAFE_ERROR_CODES.contains(row.errorCode()==null?"":row.errorCode())) return false;
        return switch(metric) {
            case CATALOG_REVIEW -> "PRODUCT_REVIEW".equals(row.taskType()) && "PENDING_REVIEW".equals(row.status()) && row.errorCode()==null;
            case PRODUCT_INDEX_FAILURES -> Set.of("PRODUCT_UPSERT","PRODUCT_DELETE").contains(row.taskType()==null?"":row.taskType()) && "FAILED".equals(row.status());
            case KNOWLEDGE_INDEX_FAILURES -> Set.of("KNOWLEDGE_INDEX","KNOWLEDGE_DELETE").contains(row.taskType()==null?"":row.taskType()) && "FAILED".equals(row.status());
            case PLATFORM_ALERTS -> row.id().equals(row.resourceId()) && "PLATFORM_ALERT".equals(row.taskType()) && Set.of("OPEN","ACKNOWLEDGED").contains(row.status()==null?"":row.status()) && row.errorCode()==null;
            case SUPPORT_ACTIVE -> row.id().equals(row.resourceId()) && "SUPPORT_CONVERSATION".equals(row.taskType()) && "ACTIVE".equals(row.status()) && row.errorCode()==null;
            default -> false;
        };
    }
    private boolean numeric(String value) { return value!=null && value.matches("[1-9][0-9]{0,19}"); }
    private ApiException unavailable() { return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Dashboard tasks are temporarily unavailable."); }
    public record Snapshot(Instant generatedAt,String metric,long total,int page,int size,List<Item> items) { }
    public record Item(String id,String resourceId,String taskType,String status,LocalDateTime updatedAt,String errorCode,String route,String warehouseId) { }
}
