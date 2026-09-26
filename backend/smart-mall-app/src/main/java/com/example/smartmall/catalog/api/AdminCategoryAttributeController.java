package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.CategoryAttributeAdministrationService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/categories/{categoryId}/attributes")
public class AdminCategoryAttributeController {

    private final CategoryAttributeAdministrationService service;

    public AdminCategoryAttributeController(CategoryAttributeAdministrationService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<List<AdminCategoryAttributeResponse>>> list(
            @PathVariable String categoryId) {
        return ResponseEntity.ok(ApiResponse.ok(service.list(parseId(categoryId)).stream()
                .map(AdminCategoryAttributeResponse::from)
                .toList()));
    }

    private long parseId(String categoryId) {
        try {
            long id = Long.parseUnsignedLong(categoryId);
            if (id < 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "categoryId must be an unsigned integer within the supported ID range.");
        }
    }
}
