package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.application.FulfillmentQueueCriteria;
import com.example.smartmall.fulfillment.application.FulfillmentQueueService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/fulfillment")
public class AdminFulfillmentController {

    private final FulfillmentQueueService queueService;

    public AdminFulfillmentController(FulfillmentQueueService queueService) {
        this.queueService = queueService;
    }

    @GetMapping("/orders")
    @PreAuthorize("hasAuthority('fulfillment:manage') and "
            + "hasAuthority('order:read-authorized')")
    public ResponseEntity<ApiResponse<FulfillmentQueuePageResponse>> listOrders(
            @RequestParam(required = false) String warehouseId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String paidFrom,
            @RequestParam(required = false) String paidTo,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ResponseEntity.ok(ApiResponse.ok(FulfillmentQueuePageResponse.from(
                queueService.list(new FulfillmentQueueCriteria(
                        warehouseId, status, paidFrom, paidTo, page, size)))));
    }
}
