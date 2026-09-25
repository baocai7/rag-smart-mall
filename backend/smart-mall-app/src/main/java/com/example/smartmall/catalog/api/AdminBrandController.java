package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.BrandAdministrationService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/brands")
public class AdminBrandController {

    private final BrandAdministrationService brandAdministrationService;

    public AdminBrandController(BrandAdministrationService brandAdministrationService) {
        this.brandAdministrationService = brandAdministrationService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<List<AdminBrandResponse>>> list() {
        List<AdminBrandResponse> response = brandAdministrationService.list().stream()
                .map(AdminBrandResponse::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
