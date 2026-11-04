package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.CreateProductMediaCommand;
import com.example.smartmall.catalog.application.ProductMediaWriteService;
import com.example.smartmall.catalog.application.ReplaceProductMediaCommand;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/products/{productId}/media")
public class AdminProductMediaController {

    private final ProductMediaWriteService service;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public AdminProductMediaController(
            ProductMediaWriteService service,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.service = service;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> create(
            @PathVariable String productId,
            @Valid @RequestBody CreateProductMediaRequest request) {
        long fileId = parseId(request.fileId(), "fileId");
        var detail = service.create(
                parseId(productId, "productId"),
                new CreateProductMediaCommand(
                        fileId, request.mediaType(), request.main(), request.sort(),
                        request.altText(), request.productVersion(), currentUserId()));
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{fileId}").buildAndExpand(Long.toUnsignedString(fileId)).toUri();
        return ResponseEntity.created(location).header("Cache-Control", "no-store")
                .body(ApiResponse.ok(AdminProductDetailResponse.from(detail)));
    }

    @PutMapping("/{fileId}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> replace(
            @PathVariable String productId,
            @PathVariable String fileId,
            @Valid @RequestBody ReplaceProductMediaRequest request) {
        var detail = service.replace(
                parseId(productId, "productId"),
                parseId(fileId, "fileId"),
                new ReplaceProductMediaCommand(
                        request.mediaType(), request.main(), request.sort(), request.altText(),
                        request.productVersion(), currentUserId()));
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(ApiResponse.ok(AdminProductDetailResponse.from(detail)));
    }

    @DeleteMapping("/{fileId}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<Void> delete(
            @PathVariable String productId,
            @PathVariable String fileId,
            @RequestParam(required = false) Long productVersion) {
        long parsedProductId = parseId(productId, "productId");
        long parsedFileId = parseId(fileId, "fileId");
        if (productVersion == null || productVersion < 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "productVersion must be greater than or equal to 0.");
        }
        service.delete(parsedProductId, parsedFileId, productVersion, currentUserId());
        return ResponseEntity.noContent().header("Cache-Control", "no-store").build();
    }

    private long currentUserId() {
        return currentPrincipalProvider.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
    }

    private long parseId(String value, String field) {
        try {
            long id = Long.parseUnsignedLong(value);
            if (id < 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    field + " must be an unsigned integer within the supported ID range.");
        }
    }
}
