// 声明审计日志所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.domain;

// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 定义审计日志端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface AuditLogRepository {
    // 核实当前数据库授权是否允许读取。
    boolean mayRead(long actor);
    // 核实当前数据库授权是否允许审批或下载审计导出。
    boolean mayExport(long actor);
    // find。
    List<AuditLogEntry> find(AuditLogQuery query);

    // 写入导出申请及其范围和确认凭据。
    void appendExportRequest(long jobId, long actorUserId, String actorRoleCode, String traceId,
            // 接收已审批的导出范围 JSON、申请确认语绑定摘要，供本方法或记录组件使用。
            String scopeJson, String confirmationHash);

    // 按申请 ID 查询导出审批与执行状态。
    AuditExportRequest findExportRequest(long jobId);
    // 禁止申请人自审，并以条件更新写入审批决定和审计记录。
    boolean decideExport(long jobId, long requesterId, long reviewerId, boolean approve,
            // 接收申请或审批原因、请求链路标识，供本方法或记录组件使用。
            String reason, String traceId);

    // 原子领取一条已批准且可执行的导出任务。
    AuditExportJob claimApprovedExport(String workerId);
    // 按已审批的筛选范围读取待导出审计日志。
    List<AuditLogEntry> findForExport(AuditLogQuery query);
    // 把运行中的导出任务关联文件并标记完成。
    boolean completeExport(long jobId, long fileId, LocalDateTime expiresAt);
    // 将导出任务标记失败并记录允许的错误码。
    boolean failExport(long jobId, String errorCode);
    // 批量查询需要清理的过期导出记录。
    List<ExpiredAuditExport> findExpiredExports(int limit);
    // 条件更新导出记录为已过期。
    boolean markExpired(long jobId);
    // 读取尚未下载且未过期的导出文件信息。
    AuditExportDownload findExportDownload(long jobId);
    // 原子消耗一次性下载资格并追加审计记录。
    boolean markDownloaded(long jobId, long actorId, String traceId);
    // 把运行时间超过配置上限的任务标记失败。
    int failStaleExports(int maxRunningAgeSeconds, int limit);
    // 查找当前桶中失败导出任务遗留的文件对象。
    List<FailedExportArtifact> findFailedExportArtifacts(String bucket, int limit);
    // 确认文件对象删除后标记元数据已清理。
    boolean markFailedExportArtifactDeleted(long jobId, long fileId, String bucket);

    // 以不可变记录承载审计日志的 AuditExportJob，供层间传递或形成快照。
    record AuditExportJob(long id, String scopeJson, long requestedBy) {}
    // 以不可变记录承载审计日志的 FailedExportArtifact，供层间传递或形成快照。
    record FailedExportArtifact(long jobId, long fileId, String objectKey) {}
    // 以不可变记录承载审计日志的 ExpiredAuditExport，供层间传递或形成快照。
    record ExpiredAuditExport(long id, Long fileId, String bucket, String objectKey) {}
    // 以不可变记录承载审计日志的 AuditExportDownload，供层间传递或形成快照。
    record AuditExportDownload(long id, String objectKey, String contentType,
            // 接收下载文件原名、文件字节数，供本方法或记录组件使用。
            String originalName, long sizeBytes) {}
}
