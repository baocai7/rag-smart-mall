package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.AdminHealthService;
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/platform")
public class AdminHealthController {

    private final AdminHealthService service;

    public AdminHealthController(AdminHealthService service) {
        this.service = service;
    }

    @GetMapping("/health")
    @PreAuthorize("hasAuthority('health:read')")
    public ResponseEntity<ApiResponse<AdminHealthResponse>> health() {
        AdminHealthService.Bundle bundle = service.read();
        AdminHealthSnapshotPort.AdminHealthSnapshot snapshot = bundle.snapshot();
        AdminHealthSnapshotPort.AdminTaskSnapshot taskSnapshot = bundle.tasks();
        Map<String, AdminHealthResponse.ComponentStatus> components = snapshot.components().entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(
                        Map.Entry::getKey,
                        entry -> new AdminHealthResponse.ComponentStatus(entry.getValue())));
        Map<String, AdminHealthResponse.ModelStatus> models = new LinkedHashMap<>();
        snapshot.models().forEach((name, model) -> models.put(name,
                new AdminHealthResponse.ModelStatus(model.status(), model.modelName(), model.dimensions())));
        AdminHealthResponse response = new AdminHealthResponse(
                snapshot.status(),
                Map.copyOf(components),
                Map.copyOf(models),
                taskSnapshot.queues().stream()
                        .map(queue -> new AdminHealthResponse.QueueStatus(
                                queue.name(), queue.pending(), queue.failed()))
                        .toList(),
                taskSnapshot.failedTasks().stream()
                        .map(task -> new AdminHealthResponse.FailedTask(
                                task.id(), task.type(), task.target(), task.error(),
                                task.retries(), task.failedAt()))
                        .toList(),
                OffsetDateTime.now(ZoneOffset.UTC));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(response));
    }
}
