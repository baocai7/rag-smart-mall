package com.example.smartmall.admin.api;

import com.example.smartmall.admin.application.DashboardTasksService;
import com.example.smartmall.admin.domain.DashboardMetric;
import com.example.smartmall.admin.domain.DashboardTaskQuery;
import com.example.smartmall.shared.api.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(ApiPaths.ADMIN+"/dashboard")
public class AdminDashboardTasksController {
    private final DashboardTasksService service;
    private final CurrentPrincipalProvider principals;
    public AdminDashboardTasksController(DashboardTasksService service,CurrentPrincipalProvider principals) { this.service=service;this.principals=principals; }
    @GetMapping(params="view=tasks")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<DashboardTasksService.Snapshot>> read(@RequestParam MultiValueMap<String,String> params) {
        DashboardTaskQuery query;
        try {
            if(!Set.of("view","metric","page","size").containsAll(params.keySet()) || params.values().stream().anyMatch(v->v.size()!=1)
                    || !List.of("tasks").equals(params.get("view")) || params.getFirst("metric")==null) throw new IllegalArgumentException();
            query=new DashboardTaskQuery(DashboardMetric.valueOf(params.getFirst("metric")),number(params.getFirst("page"),1),number(params.getFirst("size"),10));
        } catch(IllegalArgumentException ex) { throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid dashboard task query."); }
        var actor=principals.current().orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read(actor,query)));
    }
    private int number(String value,int fallback) { if(value==null) return fallback;if(!value.matches("[1-9][0-9]{0,2}")) throw new IllegalArgumentException();return Integer.parseInt(value); }
}
