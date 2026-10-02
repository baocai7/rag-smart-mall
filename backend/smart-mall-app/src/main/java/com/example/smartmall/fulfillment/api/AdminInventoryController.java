package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.application.FulfillmentReadService;
import com.example.smartmall.fulfillment.application.AdjustInventoryCommand;
import com.example.smartmall.fulfillment.application.InventoryAdjustmentResult;
import com.example.smartmall.fulfillment.application.InventoryAdjustmentService;
import com.example.smartmall.fulfillment.application.InventoryLedgerCriteria;
import com.example.smartmall.fulfillment.application.InventoryListCriteria;
import com.example.smartmall.shared.api.ApiHeaders;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN)
public class AdminInventoryController {

    private final FulfillmentReadService service;
    private final InventoryAdjustmentService adjustmentService;

    public AdminInventoryController(
            FulfillmentReadService service,
            InventoryAdjustmentService adjustmentService) {
        this.service = service;
        this.adjustmentService = adjustmentService;
    }

    @GetMapping("/warehouses")
    @PreAuthorize("hasAuthority('inventory:manage')")
    public ResponseEntity<ApiResponse<WarehouseListResponse>> warehouses() {
        return ResponseEntity.ok(ApiResponse.ok(
                WarehouseListResponse.from(service.listWarehouses())));
    }

    @GetMapping("/inventory")
    @PreAuthorize("hasAuthority('inventory:manage')")
    public ResponseEntity<ApiResponse<InventoryPageResponse>> inventory(
            @RequestParam(required = false) String warehouseId,
            @RequestParam(required = false) String skuId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok(ApiResponse.ok(InventoryPageResponse.from(
                service.listInventory(new InventoryListCriteria(
                        warehouseId, skuId, q, page, size)))));
    }

    @GetMapping("/inventory/{inventoryId}/logs")
    @PreAuthorize("hasAuthority('inventory:manage')")
    public ResponseEntity<ApiResponse<InventoryLedgerPageResponse>> inventoryLogs(
            @PathVariable String inventoryId,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok(ApiResponse.ok(InventoryLedgerPageResponse.from(
                service.listInventoryLedger(
                        inventoryId, new InventoryLedgerCriteria(page, size)))));
    }

    @PostMapping("/inventory/{inventoryId}/adjustments")
    @PreAuthorize("hasAuthority('inventory:manage')")
    public ResponseEntity<ApiResponse<InventoryAdjustmentResponse>> adjustInventory(
            @PathVariable String inventoryId,
            @RequestHeader(value = ApiHeaders.IDEMPOTENCY_KEY, required = false)
            String idempotencyKey,
            @Valid @RequestBody AdjustInventoryRequest request) {
        InventoryAdjustmentResult result = adjustmentService.adjust(new AdjustInventoryCommand(
                inventoryId,
                request.deltaOnHand(),
                request.version(),
                request.reason(),
                idempotencyKey));
        return ResponseEntity.ok()
                .header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.toString(result.replayed()))
                .body(ApiResponse.ok(InventoryAdjustmentResponse.from(result.adjustment())));
    }
}
