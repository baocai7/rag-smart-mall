package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.AttributeAdministrationService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/attributes")
public class AdminAttributeController {

    private final AttributeAdministrationService attributeAdministrationService;

    public AdminAttributeController(AttributeAdministrationService attributeAdministrationService) {
        this.attributeAdministrationService = attributeAdministrationService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<List<AdminAttributeResponse>>> list() {
        List<AdminAttributeResponse> response = attributeAdministrationService.list().stream()
                .map(AdminAttributeResponse::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
