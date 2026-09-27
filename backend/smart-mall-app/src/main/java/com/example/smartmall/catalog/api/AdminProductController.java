package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.AdminProductListCriteria;
import com.example.smartmall.catalog.application.ProductAdministrationService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/products")
public class AdminProductController {

    private final ProductAdministrationService service;

    public AdminProductController(ProductAdministrationService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminProductPageResponse>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        AdminProductListCriteria criteria = new AdminProductListCriteria(
                q, categoryId, status, page, size);
        return ResponseEntity.ok(ApiResponse.ok(AdminProductPageResponse.from(
                service.list(criteria))));
    }
}
