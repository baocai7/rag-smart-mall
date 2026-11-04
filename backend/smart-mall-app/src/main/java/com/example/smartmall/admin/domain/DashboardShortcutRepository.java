package com.example.smartmall.admin.domain;

import java.util.Set;

public interface DashboardShortcutRepository {
    boolean mayRead(long actor, Set<String> codes);
}
