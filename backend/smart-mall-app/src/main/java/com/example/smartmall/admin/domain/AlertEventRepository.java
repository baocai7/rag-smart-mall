// 声明平台告警事件所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.domain;

// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;

// 定义平台告警事件端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface AlertEventRepository {
    // 查询authorizedRole。
    String findAuthorizedRole(long actorId);
    // find。
    List<AlertEvent> find(String status, String severity, String component, int limit);
    // 查询byId。
    AlertEvent findById(long id);
    // 把仍处于 OPEN 的告警确认为已知，并写入操作者审计。
    boolean acknowledge(long id, long actorId);
    // 将已确认的告警关闭，并记录审计信息。
    boolean close(long id);
    // 追加audit。
    void appendAudit(long actorId, String roleCode, String traceId, String action, long alertId);
}
