package com.example.smartmall.admin.application;

import java.util.Map;

public interface AdminHealthSnapshotPort {

    AdminHealthSnapshot snapshot();

    record AdminHealthSnapshot(
            String status,
            Map<String, String> components,
            Map<String, ModelSnapshot> models) {
    }

    record ModelSnapshot(String status, String modelName, Integer dimensions) {
    }
}
