package com.example.smartmall.catalog.api;

import com.example.smartmall.catalog.application.PublicProductService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/products")
public class PublicProductController {

    private final PublicProductService service;

    public PublicProductController(PublicProductService service) {
        this.service = service;
    }

    @GetMapping("/{productId}")
    public ResponseEntity<ApiResponse<PublicProductDetailResponse>> detail(
            @PathVariable String productId) {
        return ResponseEntity.ok(ApiResponse.ok(
                PublicProductDetailResponse.from(service.getDetail(parseId(productId)))));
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
