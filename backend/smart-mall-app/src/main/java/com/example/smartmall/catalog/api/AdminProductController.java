package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.AdminProductListCriteria;
import com.example.smartmall.catalog.application.CreateProductCommand;
import com.example.smartmall.catalog.application.ProductAdministrationService;
import com.example.smartmall.catalog.application.ChangeProductStatusCommand;
import com.example.smartmall.catalog.application.ProductStatusService;
import com.example.smartmall.catalog.application.ProductWriteService;
import com.example.smartmall.catalog.application.UpdateProductCommand;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/products")
public class AdminProductController {

    private final ProductAdministrationService service;
    private final ProductWriteService writeService;
    private final ProductStatusService statusService;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public AdminProductController(
            ProductAdministrationService service,
            ProductWriteService writeService,
            ProductStatusService statusService,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.service = service;
        this.writeService = writeService;
        this.statusService = statusService;
        this.currentPrincipalProvider = currentPrincipalProvider;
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
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(AdminProductPageResponse.from(
                service.list(criteria))));
    }

    @GetMapping("/{productId}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> detail(
            @PathVariable String productId) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(AdminProductDetailResponse.from(
                service.getDetail(parseId(productId)))));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> create(
            @Valid @RequestBody CreateProductRequest request) {
        AdminProductDetailResponse response = AdminProductDetailResponse.from(writeService.create(
                new CreateProductCommand(
                        request.productNo(), request.categoryId(), request.brandId(), request.title(),
                        request.subtitle(), request.sellingPoints(), request.description(),
                        request.servicePolicy(), currentUserId())));
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{productId}").buildAndExpand(response.id()).toUri();
        return ResponseEntity.created(location).header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    @PatchMapping("/{productId}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> update(
            @PathVariable String productId,
            @Valid @RequestBody UpdateProductRequest request) {
        AdminProductDetailResponse response = AdminProductDetailResponse.from(writeService.update(
                parseId(productId), toUpdateCommand(request)));
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    @PatchMapping("/{productId}/status")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<ProductStatusChangeResponse>> changeStatus(
            @PathVariable String productId,
            @Valid @RequestBody ChangeProductStatusRequest request) {
        CurrentPrincipal principal = currentPrincipal();
        var result = statusService.change(
                parseId(productId),
                new ChangeProductStatusCommand(
                        request.status(), request.version(), principal.userId(), principal.roles()));
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(ApiResponse.ok(ProductStatusChangeResponse.from(result)));
    }

    private UpdateProductCommand toUpdateCommand(UpdateProductRequest request) {
        return new UpdateProductCommand(
                optionalPositiveLong(request.categoryId(), "categoryId"),
                request.brandId() != null,
                nullablePositiveLong(request.brandId(), "brandId"),
                optionalText(request.title(), "title"),
                request.subtitle() != null,
                nullableText(request.subtitle(), "subtitle"),
                request.sellingPoints() != null,
                optionalStringList(request.sellingPoints(), "sellingPoints"),
                request.description() != null,
                nullableText(request.description(), "description"),
                request.servicePolicy() != null,
                nullableText(request.servicePolicy(), "servicePolicy"),
                request.version(),
                currentUserId());
    }

    private Long optionalPositiveLong(JsonNode node, String field) {
        return node == null ? null : nullablePositiveLong(node, field);
    }

    private Long nullablePositiveLong(JsonNode node, String field) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isIntegralNumber() || node.longValue() <= 0) {
            throw validation(field + " must be a positive integer or null.");
        }
        return node.longValue();
    }

    private String optionalText(JsonNode node, String field) {
        return node == null ? null : nullableText(node, field);
    }

    private String nullableText(JsonNode node, String field) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isTextual()) {
            throw validation(field + " must be a string or null.");
        }
        return node.textValue();
    }

    private List<String> optionalStringList(JsonNode node, String field) {
        if (node == null || node.isNull()) {
            return List.of();
        }
        if (!node.isArray()) {
            throw validation(field + " must be an array of strings or null.");
        }
        List<String> values = new java.util.ArrayList<>();
        node.forEach(item -> {
            if (!item.isTextual()) {
                throw validation(field + " must contain strings only.");
            }
            values.add(item.textValue());
        });
        return List.copyOf(values);
    }

    private long currentUserId() {
        return currentPrincipal().userId();
    }

    private CurrentPrincipal currentPrincipal() {
        return currentPrincipalProvider.current()
                .orElseThrow(() -> new IllegalStateException("Authenticated principal is unavailable"));
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    private long parseId(String productId) {
        try {
            long id = Long.parseUnsignedLong(productId);
            if (id < 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "productId must be an unsigned integer within the supported ID range.");
        }
    }
}
