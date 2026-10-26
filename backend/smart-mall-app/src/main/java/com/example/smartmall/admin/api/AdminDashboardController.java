package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.DashboardService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN + "/dashboard")
@PreAuthorize("hasAnyAuthority('catalog:manage','cs-conversation:read','fulfillment:manage','health:read','index-job:manage')")
public class AdminDashboardController {
    private final DashboardService service;
    private final CurrentPrincipalProvider principals;
    public AdminDashboardController(DashboardService service, CurrentPrincipalProvider principals) {
        this.service = service; this.principals = principals;
    }
    @GetMapping
    public ResponseEntity<ApiResponse<DashboardService.Snapshot>> read(@RequestParam MultiValueMap<String,String> parameters) {
        if(!parameters.isEmpty()) throw new ApiException(ErrorCode.VALIDATION_FAILED,"The dashboard count view does not accept query parameters.");
        var actor = principals.current().orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read(actor)));
    }
}
