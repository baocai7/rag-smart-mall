package com.example.smartmall.admin.application;

import java.util.Map;
import java.time.LocalDateTime;
import java.util.List;

public interface AdminHealthSnapshotPort {

    boolean mayRead(long actorId);

    AdminHealthSnapshot snapshot();

    /** Optional operational queue data; lightweight test adapters may omit it. */
    default AdminTaskSnapshot taskSnapshot() {
        return new AdminTaskSnapshot(List.of(), List.of());
    }

    record AdminHealthSnapshot(
            String status,
            Map<String, String> components,
            Map<String, ModelSnapshot> models) {
    }

    record ModelSnapshot(String status, String modelName, Integer dimensions) {
    }

    record AdminTaskSnapshot(List<QueueSnapshot> queues, List<FailedTaskSnapshot> failedTasks) {
    }

    record QueueSnapshot(String name, long pending, long failed) {
    }

    record FailedTaskSnapshot(
            String id,
            String type,
            String target,
            String error,
            int retries,
            LocalDateTime failedAt) {
    }
}
