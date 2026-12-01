// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;

// 增量索引任务的权限检查、分页/详情、重试状态、队列重排与审计存储端口。
public interface ProductIndexJobRepository {

    // 从SQL核验用户、角色及所需权限当前都有效。
    boolean mayManage(long actor);

    // 应用已验证筛选条件查询总数与当前页，并返回管理端分页模型。
    ProductIndexJobPage findPage(ProductIndexJobQuery query);

    // 按任务ID读取单个增量索引任务详情。
    ProductIndexJobSummary findDetail(long jobId);

    // 读取任务与关联事件的状态和重试计数，供重试策略判定。
    ProductIndexJobRetryState findRetryState(long jobId);

    // 锁定任务及关联事件，校验双方业务标识与版本一致，再以条件更新同时重新排队。
    boolean scheduleRetry(long jobId, int expectedRetryCount, LocalDateTime nextRetryAt);

    // 写入人工重试审计，只记录任务标识、重试次数和下次执行时间。
    void auditRetry(long actor, String trace, long jobId, int retryCount, LocalDateTime nextRetryAt);
}
