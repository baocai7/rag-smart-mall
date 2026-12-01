// 声明AuditLogEntry所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 通过构造器接收AuditLogEntry所需依赖，并保存供后续业务调用。
public record AuditLogEntry(
        // 接收记录 ID，供本方法或记录组件使用。
        long id,
        // 接收请求链路标识，供本方法或记录组件使用。
        String traceId,
        // 接收操作者用户 ID，供本方法或记录组件使用。
        Long actorUserId,
        // 接收审计采用的操作者角色编码，供本方法或记录组件使用。
        String actorRoleCode,
        // 接收审计动作编码，供本方法或记录组件使用。
        String actionCode,
        // 接收审计目标类型，供本方法或记录组件使用。
        String targetType,
        // 接收审计目标 ID，供本方法或记录组件使用。
        String targetId,
        // 接收审计结果编码，供本方法或记录组件使用。
        String resultCode,
        // 接收变更前审计 JSON，供本方法或记录组件使用。
        String beforeJson,
        // 接收变更后审计 JSON，供本方法或记录组件使用。
        String afterJson,
        // 接收记录创建时间，供本方法或记录组件使用。
        LocalDateTime createdAt) {
}
