package com.example.smartmall.fulfillment.application;

import com.example.smartmall.fulfillment.domain.ShipmentTimeline;
import com.example.smartmall.fulfillment.domain.ShipmentTimelineRepository;
import org.springframework.stereotype.Service;

@Service
public class ShipmentTimelineService {

    private final ShipmentTimelineRepository repository;

    public ShipmentTimelineService(ShipmentTimelineRepository repository) {
        this.repository = repository;
    }

    public ShipmentTimelineView findLatestForOrder(long orderId) {
        return repository.findLatestForOrder(orderId)
                .map(ShipmentTimelineService::toView)
                .orElse(null);
    }

    private static ShipmentTimelineView toView(ShipmentTimeline timeline) {
        return new ShipmentTimelineView(
                timeline.company(),
                timeline.trackingNo(),
                timeline.events().stream()
                        .map(event -> new ShipmentTimelineView.Event(
                                event.status(),
                                event.label(),
                                event.at(),
                                event.source()))
                        .toList());
    }
}
