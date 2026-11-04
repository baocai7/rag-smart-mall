package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.CategoryAttributeAdministrationService;
import com.example.smartmall.catalog.application.CategoryAttributeWriteService;
import com.example.smartmall.catalog.application.CreateCategoryAttributeCommand;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/categories/{categoryId}/attributes")
public class AdminCategoryAttributeController {

    private final CategoryAttributeAdministrationService service;
    private final CategoryAttributeWriteService writeService;
    private final CurrentPrincipalProvider principals;

    public AdminCategoryAttributeController(CategoryAttributeAdministrationService service,
            CategoryAttributeWriteService writeService,
            CurrentPrincipalProvider principals) {
        this.service = service;
        this.writeService = writeService;
        this.principals = principals;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<List<AdminCategoryAttributeResponse>>> list(
            @PathVariable String categoryId) {
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(ApiResponse.ok(service.list(parseId(categoryId, "categoryId")).stream()
                        .map(AdminCategoryAttributeResponse::from)
                        .toList()));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminCategoryAttributeResponse>> create(
            @PathVariable String categoryId,
            @Valid @RequestBody CreateCategoryAttributeRequest request) {
        long parsedCategoryId = parseId(categoryId, "categoryId");
        long parsedAttributeId = parseId(request.attributeId(), "attributeId");
        AdminCategoryAttributeResponse response = AdminCategoryAttributeResponse.from(
                writeService.create(new CreateCategoryAttributeCommand(
                        parsedCategoryId,
                        parsedAttributeId,
                        request.required(),
                        request.sku(),
                        request.sortOrder(),
                        currentUserId())));
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{attributeId}").buildAndExpand(response.attributeId()).toUri();
        return ResponseEntity.created(location).header("Cache-Control", "no-store")
                .body(ApiResponse.ok(response));
    }

    private long currentUserId() {
        return principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
    }

    private long parseId(String value, String fieldName) {
        try {
            long id = Long.parseUnsignedLong(value);
            if (id < 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    fieldName + " must be an unsigned integer within the supported ID range.");
        }
    }
}
