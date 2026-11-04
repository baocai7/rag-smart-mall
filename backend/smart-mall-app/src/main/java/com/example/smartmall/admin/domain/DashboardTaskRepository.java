package com.example.smartmall.admin.domain;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public interface DashboardTaskRepository {
    Set<String> SAFE_ERROR_CODES=Set.of("EMBEDDING_UNAVAILABLE","INDEX_UNAVAILABLE","MODEL_QUOTA_EXHAUSTED",
            "MODEL_DAILY_CALL_LIMIT","WORKER_TIMEOUT","LEASE_EXPIRED","KNOWLEDGE_SOURCE_DISABLED","INDEX_JOB_FAILED");
    boolean mayRead(long actor, DashboardMetric metric);
    Page findPage(DashboardTaskQuery query);
    Page findFulfillmentPage(DashboardTaskQuery query,long userId,boolean allWarehouses);
    record Page(long total,List<Row> items) {
        public Page { if(total<0) throw new IllegalArgumentException("Invalid dashboard total.");items=List.copyOf(items); }
    }
    record Row(String id,String resourceId,String taskType,String status,LocalDateTime updatedAt,String errorCode,String warehouseId) {
        public Row(String id,String resourceId,String taskType,String status,LocalDateTime updatedAt,String errorCode) {
            this(id,resourceId,taskType,status,updatedAt,errorCode,null);
        }
    }
}
