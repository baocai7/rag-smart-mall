package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.CreateProductSkuCommand;
import com.example.smartmall.catalog.application.ProductSkuSpecCommand;
import com.example.smartmall.catalog.application.ProductSkuWriteService;
import com.example.smartmall.catalog.application.ProductSkuWriteService.SkuMutationResult;
import com.example.smartmall.catalog.application.ReplaceProductSkuCommand;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping(ApiPaths.BASE + "/admin/products/{productId}/skus")
public class AdminProductSkuController {

    private final ProductSkuWriteService service;
    private final CurrentPrincipalProvider currentPrincipalProvider;

    public AdminProductSkuController(
            ProductSkuWriteService service,
            CurrentPrincipalProvider currentPrincipalProvider) {
        this.service = service;
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> create(
            @PathVariable String productId,
            @Valid @RequestBody CreateProductSkuRequest request) {
        SkuMutationResult result = service.create(
                parseId(productId, "productId"),
                new CreateProductSkuCommand(
                        request.skuCode(), request.barcode(), toSpecs(request.specs()),
                        request.salePrice(), request.marketPrice(), request.weightGrams(),
                        request.enabled(), request.sort(), request.productVersion(), currentUserId()));
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{skuId}").buildAndExpand(Long.toUnsignedString(result.skuId())).toUri();
        return ResponseEntity.created(location).header("Cache-Control", "no-store")
                .body(ApiResponse.ok(AdminProductDetailResponse.from(result.product())));
    }

    @PutMapping("/{skuId}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> replace(
            @PathVariable String productId,
            @PathVariable String skuId,
            @Valid @RequestBody ReplaceProductSkuRequest request) {
        var detail = service.replace(
                parseId(productId, "productId"),
                parseId(skuId, "skuId"),
                new ReplaceProductSkuCommand(
                        request.skuCode(), request.barcode(), toSpecs(request.specs()),
                        request.salePrice(), request.marketPrice(), request.weightGrams(),
                        request.enabled(), request.sort(), request.version(),
                        request.productVersion(), currentUserId()));
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(ApiResponse.ok(AdminProductDetailResponse.from(detail)));
    }

    @DeleteMapping("/{skuId}")
    @PreAuthorize("hasAuthority('catalog:manage')")
    public ResponseEntity<Void> delete(
            @PathVariable String productId,
            @PathVariable String skuId,
            @RequestParam(required = false) Long version,
            @RequestParam(required = false) Long productVersion) {
        long parsedProductId = parseId(productId, "productId");
        long parsedSkuId = parseId(skuId, "skuId");
        if (version == null || productVersion == null || version < 0 || productVersion < 0) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "version and productVersion must be greater than or equal to 0.");
        }
        service.delete(parsedProductId, parsedSkuId, version, productVersion, currentUserId());
        return ResponseEntity.noContent().header("Cache-Control", "no-store").build();
    }

    private List<ProductSkuSpecCommand> toSpecs(List<ProductSkuSpecRequest> specs) {
        return specs.stream()
                .map(spec -> new ProductSkuSpecCommand(spec.attributeId(), spec.value()))
                .toList();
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
