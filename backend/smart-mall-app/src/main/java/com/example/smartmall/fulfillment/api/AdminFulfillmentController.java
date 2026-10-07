package com.example.smartmall.fulfillment.api;

import com.example.smartmall.fulfillment.application.FulfillmentQueueCriteria;
import com.example.smartmall.fulfillment.application.FulfillmentClaimService;
import com.example.smartmall.fulfillment.application.FulfillmentShipmentService;
import com.example.smartmall.fulfillment.application.FulfillmentQueueService;
import com.example.smartmall.fulfillment.application.ShipFulfillmentCommand;
import com.example.smartmall.fulfillment.application.AppendShipmentEventCommand;
import com.example.smartmall.fulfillment.application.ShipmentEventService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/admin/fulfillment")
public class AdminFulfillmentController {

    private final FulfillmentQueueService queueService;
    private final FulfillmentClaimService claimService;
    private final FulfillmentShipmentService shipmentService;
    private final ShipmentEventService eventService;

    public AdminFulfillmentController(
            FulfillmentQueueService queueService,
            FulfillmentClaimService claimService,
            FulfillmentShipmentService shipmentService,
            ShipmentEventService eventService) {
        this.queueService = queueService;
        this.claimService = claimService;
        this.shipmentService = shipmentService;
        this.eventService = eventService;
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

    @PostMapping("/orders/{orderId}/warehouses/{warehouseId}/claim")
    @PreAuthorize("hasAuthority('fulfillment:manage') and "
            + "hasAuthority('order:read-authorized')")
    public ResponseEntity<ApiResponse<FulfillmentClaimResponse>> claim(
            @PathVariable String orderId,
            @PathVariable String warehouseId) {
        FulfillmentClaimResponse response = FulfillmentClaimResponse.from(
                claimService.claim(orderId, warehouseId));
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create(ApiPaths.BASE + "/admin/fulfillment/shipments/"
                        + response.shipmentId()))
                .body(ApiResponse.ok(response));
    }

    @PostMapping("/shipments/{shipmentId}/ship")
    @PreAuthorize("hasAuthority('fulfillment:manage') and "
            + "hasAuthority('order:read-authorized')")
    public ResponseEntity<ApiResponse<FulfillmentShipmentResponse>> ship(
            @PathVariable String shipmentId,
            @Valid @RequestBody ShipFulfillmentRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(FulfillmentShipmentResponse.from(
                shipmentService.ship(new ShipFulfillmentCommand(
                        shipmentId,
                        request.carrierCode(),
                        request.carrierName(),
                        request.trackingNo(),
                        request.version())))));
    }

    @PostMapping("/shipments/{shipmentId}/events")
    @PreAuthorize("hasAuthority('fulfillment:manage') and "
            + "hasAuthority('order:read-authorized')")
    public ResponseEntity<ApiResponse<ShipmentEventResponse>> appendEvent(
            @PathVariable String shipmentId,
            @Valid @RequestBody AppendShipmentEventRequest request) {
        var result = eventService.append(new AppendShipmentEventCommand(
                shipmentId,
                request.eventType(),
                request.eventTime(),
                request.location(),
                request.description(),
                request.visibleToUser()));
        var response = ShipmentEventResponse.from(result);
        if (result.replayed()) {
            return ResponseEntity.ok(ApiResponse.ok(response));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create(ApiPaths.BASE + "/admin/fulfillment/shipments/"
                        + response.shipmentId() + "/events/" + response.eventId()))
                .body(ApiResponse.ok(response));
    }

    @PostMapping("/shipments/{shipmentId}/mock-events")
    @PreAuthorize("hasRole('PLATFORM_ADMIN') and hasAuthority('fulfillment:manage')")
    public ResponseEntity<ApiResponse<ShipmentEventResponse>> appendMockEvent(
            @PathVariable String shipmentId,
            @Valid @RequestBody AppendShipmentEventRequest request) {
        var result = eventService.appendFromMockLogistics(new AppendShipmentEventCommand(
                shipmentId,
                request.eventType(),
                request.eventTime(),
                request.location(),
                request.description(),
                request.visibleToUser()));
        var response = ShipmentEventResponse.from(result);
        if (result.replayed()) {
            return ResponseEntity.ok(ApiResponse.ok(response));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create(ApiPaths.BASE + "/admin/fulfillment/shipments/"
                        + response.shipmentId() + "/mock-events/" + response.eventId()))
                .body(ApiResponse.ok(response));
    }
}
