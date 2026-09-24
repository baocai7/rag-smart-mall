package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.CategoryAdministrationService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/categories")
public class AdminCategoryController {

    private final CategoryAdministrationService categoryAdministrationService;

    public AdminCategoryController(CategoryAdministrationService categoryAdministrationService) {
        this.categoryAdministrationService = categoryAdministrationService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<List<AdminCategoryResponse>>> list() {
        List<AdminCategoryResponse> response = categoryAdministrationService.list().stream()
                .map(AdminCategoryResponse::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
