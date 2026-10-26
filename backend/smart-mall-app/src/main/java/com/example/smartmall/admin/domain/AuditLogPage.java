package com.example.smartmall.admin.domain;

import java.util.List;

public record AuditLogPage(List<AuditLogEntry> items, boolean hasMore, String nextCursor) {
    public AuditLogPage {
        items = List.copyOf(items);
    }
}
