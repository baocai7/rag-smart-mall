package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.CategoryAdministrationService;
import com.example.smartmall.catalog.application.CategoryWriteService;
import com.example.smartmall.catalog.application.CreateCategoryCommand;
import com.example.smartmall.catalog.application.UpdateCategoryStatusCommand;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/categories")
public class AdminCategoryController {

    private final CategoryAdministrationService categoryAdministrationService;
    private final CategoryWriteService categoryWriteService;

    public AdminCategoryController(CategoryAdministrationService categoryAdministrationService,
            CategoryWriteService categoryWriteService) {
        this.categoryAdministrationService = categoryAdministrationService;
        this.categoryWriteService = categoryWriteService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<List<AdminCategoryResponse>>> list() {
        List<AdminCategoryResponse> response = categoryAdministrationService.list().stream()
                .map(AdminCategoryResponse::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminCategoryResponse>> create(
            @Valid @RequestBody CreateCategoryRequest request) {
        AdminCategoryResponse response = AdminCategoryResponse.from(categoryWriteService.create(
                new CreateCategoryCommand(
                        request.code(), request.name(), request.parentId(), request.sort())));
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{categoryId}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).body(ApiResponse.ok(response));
    }

    @PatchMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminCategoryResponse>> update(
            @PathVariable String categoryId,
            @Valid @RequestBody UpdateCategoryRequest request) {
        AdminCategoryResponse response = AdminCategoryResponse.from(
                categoryWriteService.update(parseId(categoryId), request.toCommand()));
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PatchMapping("/{categoryId}/status")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminCategoryResponse>> updateStatus(
            @PathVariable String categoryId,
            @Valid @RequestBody UpdateCategoryStatusRequest request) {
        long id = parseId(categoryId);
        AdminCategoryResponse response = AdminCategoryResponse.from(categoryWriteService.updateStatus(
                id, new UpdateCategoryStatusCommand(request.enabled(), request.version())));
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @DeleteMapping("/{categoryId}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<Void> delete(@PathVariable String categoryId,
            @RequestParam long version) {
        if (version < 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "version must be greater than or equal to 0.");
        }
        categoryWriteService.delete(parseId(categoryId), version);
        return ResponseEntity.noContent().build();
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
