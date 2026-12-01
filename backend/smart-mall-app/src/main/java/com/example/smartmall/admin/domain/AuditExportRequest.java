// 声明审计导出申请所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 通过构造器接收审计导出申请所需依赖，并保存供后续业务调用。
public record AuditExportRequest(long id, String jobNo, String status, int progressPercent,
        // 接收申请人 ID、导出结果文件 ID、记录创建时间、任务结束时间，供本方法或记录组件使用。
        Long requestedBy, Long resultFileId, LocalDateTime createdAt, LocalDateTime finishedAt) {
}
