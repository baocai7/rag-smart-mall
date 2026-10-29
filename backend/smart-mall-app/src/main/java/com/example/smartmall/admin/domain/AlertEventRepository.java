package com.example.smartmall.admin.domain;

import java.util.List;

public interface AlertEventRepository {
    String findAuthorizedRole(long actorId);
    List<AlertEvent> find(String status, String severity, String component, int limit);
    AlertEvent findById(long id);
    boolean acknowledge(long id, long actorId);
    boolean close(long id);
    void appendAudit(long actorId, String roleCode, String traceId, String action, long alertId);
}
