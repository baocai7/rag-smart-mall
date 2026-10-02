package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.application.FulfillmentReadService;
import com.example.smartmall.fulfillment.application.InventoryLedgerCriteria;
import com.example.smartmall.fulfillment.application.InventoryListCriteria;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.ADMIN)
public class AdminInventoryController {

    private final FulfillmentReadService service;

    public AdminInventoryController(FulfillmentReadService service) {
        this.service = service;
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
}
