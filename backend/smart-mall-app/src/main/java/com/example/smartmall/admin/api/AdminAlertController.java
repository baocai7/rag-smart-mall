package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.AlertEventService;
import com.example.smartmall.admin.domain.AlertEvent;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/platform/alerts")
public class AdminAlertController {
    private final AlertEventService service;

    public AdminAlertController(AlertEventService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('alert:manage')")
    public ResponseEntity<ApiResponse<List<AlertResponse>>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String component,
            @RequestParam(required = false) String limit) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.list(status, severity, component, limit)
                .stream().map(AlertResponse::from).toList()));
    }

    @PostMapping("/{alertId}/acknowledgement")
    @PreAuthorize("hasAuthority('alert:manage')")
    public ResponseEntity<ApiResponse<AlertResponse>> acknowledge(@PathVariable String alertId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(AlertResponse.from(
                service.acknowledge(parseId(alertId)))));
    }

    @PostMapping("/{alertId}/closure")
    @PreAuthorize("hasAuthority('alert:manage')")
    public ResponseEntity<ApiResponse<AlertResponse>> close(@PathVariable String alertId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(AlertResponse.from(
                service.close(parseId(alertId)))));
    }

    private long parseId(String raw) {
        try {
            long id = Long.parseUnsignedLong(raw);
            if (id <= 0) throw new NumberFormatException();
            return id;
        } catch (NumberFormatException ex) {
            throw new com.example.smartmall.shared.error.ApiException(
                    com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED,
                    "alertId must be a positive integer.");
        }
    }

    public record AlertResponse(String id, String alertCode, String severity, String component,
            String status, BigDecimal metricValue, BigDecimal thresholdValue, String traceId,
            String summary, String acknowledgedBy, LocalDateTime acknowledgedAt,
            LocalDateTime closedAt, LocalDateTime createdAt) {
        static AlertResponse from(AlertEvent event) {
            return new AlertResponse(Long.toUnsignedString(event.id()), event.alertCode(), event.severity(),
                    event.component(), event.status(), event.metricValue(), event.thresholdValue(),
                    event.traceId(), event.summary(), event.acknowledgedBy() == null ? null
                    : Long.toUnsignedString(event.acknowledgedBy()), event.acknowledgedAt(),
                    event.closedAt(), event.createdAt());
        }
    }
}
