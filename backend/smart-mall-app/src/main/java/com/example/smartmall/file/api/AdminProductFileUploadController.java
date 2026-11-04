package com.example.smartmall.file.api;

import com.example.smartmall.file.application.ProductMediaUploadService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/files")
public class AdminProductFileUploadController {

    private final ProductMediaUploadService service;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public AdminProductFileUploadController(
            ProductMediaUploadService service,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.service = service;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @PostMapping(value = "/product-media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<ProductMediaUploadResponse>> upload(
            @RequestPart("file") MultipartFile file) {
        var uploaded = service.upload(file, currentUserId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Cache-Control", "no-store")
                .body(ApiResponse.ok(ProductMediaUploadResponse.from(uploaded)));
    }

    private long currentUserId() {
        return currentPrincipalProvider.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
    }
}
