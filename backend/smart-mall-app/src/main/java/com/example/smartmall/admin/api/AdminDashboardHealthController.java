package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.DashboardHealthService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.List;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN+"/dashboard")
public class AdminDashboardHealthController {
    private final DashboardHealthService service;
    private final CurrentPrincipalProvider principals;
    public AdminDashboardHealthController(DashboardHealthService service,CurrentPrincipalProvider principals) {
        this.service=service;this.principals=principals;
    }
    @GetMapping(params="view=health")
    @PreAuthorize("hasAuthority('health:read')")
    public ResponseEntity<ApiResponse<DashboardHealthService.Snapshot>> read(@RequestParam MultiValueMap<String,String> parameters) {
        if(parameters.size()!=1 || !List.of("health").equals(parameters.get("view"))) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,"Only one view=health parameter is accepted.");
        }
        var actor=principals.current().orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read(actor)));
    }
}
