// 声明工作台待办任务所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;

// 定义工作台待办任务端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface DashboardTaskRepository {
    // 约定 SAFE_ERROR_CODES：工作台待办任务使用的固定参数，集中约束 SAFE_ERROR_CODES 的取值。
    Set<String> SAFE_ERROR_CODES=Set.of("EMBEDDING_UNAVAILABLE","INDEX_UNAVAILABLE","MODEL_QUOTA_EXHAUSTED",
            // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
            "MODEL_DAILY_CALL_LIMIT","WORKER_TIMEOUT","LEASE_EXPIRED","KNOWLEDGE_SOURCE_DISABLED","INDEX_JOB_FAILED");
    // 核实当前数据库授权是否允许读取。
    boolean mayRead(long actor, DashboardMetric metric);
    // 按筛选条件查询总数和当前页数据。
    Page findPage(DashboardTaskQuery query);
    // 查询fulfillmentPage。
    Page findFulfillmentPage(DashboardTaskQuery query,long userId,boolean allWarehouses);
    // 以不可变记录承载工作台待办任务的 Page，供层间传递或形成快照。
    record Page(long total,List<Row> items) {
        // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
        public Page { if(total<0) throw new IllegalArgumentException("Invalid dashboard total.");items=List.copyOf(items); }
    }
    // 以不可变记录承载工作台待办任务的 Row，供层间传递或形成快照。
    record Row(String id,String resourceId,String taskType,String status,LocalDateTime updatedAt,String errorCode,String warehouseId) {
        // Row。
        public Row(String id,String resourceId,String taskType,String status,LocalDateTime updatedAt,String errorCode) {
            // 委托完整构造器初始化，并显式提供此调用采用的默认参数。
            this(id,resourceId,taskType,status,updatedAt,errorCode,null);
        }
    }
}
