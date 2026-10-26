package com.example.smartmall.admin.api;

import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/platform/model-budget")
@PreAuthorize("hasAuthority('config:manage')")
public class AdminModelBudgetController {
    private final ModelCallBudgetStatusPort status;

    public AdminModelBudgetController(ModelCallBudgetStatusPort status) {
        this.status = status;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<SnapshotResponse>> snapshot() {
        return ResponseEntity.ok(ApiResponse.ok(SnapshotResponse.from(status.snapshot())));
    }

    public record SnapshotResponse(int chatLimit, int chatUsed, int embeddingLimit,
            int embeddingUsed, Instant resetsAt) {
        static SnapshotResponse from(ModelCallBudgetSnapshot value) {
            return new SnapshotResponse(value.chatLimit(), value.chatUsed(), value.embeddingLimit(),
                    value.embeddingUsed(), value.resetsAt());
        }
    }
}
