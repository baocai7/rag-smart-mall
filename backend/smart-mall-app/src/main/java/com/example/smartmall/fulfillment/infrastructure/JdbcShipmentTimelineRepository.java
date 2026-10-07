package com.example.smartmall.fulfillment.infrastructure;

import com.example.smartmall.fulfillment.domain.ShipmentTimeline;
import com.example.smartmall.fulfillment.domain.ShipmentTimelineRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcShipmentTimelineRepository implements ShipmentTimelineRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcShipmentTimelineRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<ShipmentTimeline> findLatestForOrder(long orderId) {
        List<ShipmentRow> shipments = jdbcTemplate.query("""
                SELECT id, carrier_name, tracking_no
                FROM mall_shipment
                WHERE order_id = ? AND status <> 'CREATED'
                ORDER BY COALESCE(shipped_at, updated_at) DESC, id DESC
                """, (resultSet, rowNumber) -> new ShipmentRow(
                resultSet.getLong("id"),
                resultSet.getString("carrier_name"),
                resultSet.getString("tracking_no")), orderId);
        if (shipments.isEmpty()) {
            return Optional.empty();
        }

        ShipmentRow latest = shipments.getFirst();
        List<ShipmentTimeline.Event> events = new ArrayList<>();
        jdbcTemplate.query("""
                SELECT event_type, event_time, description, source
                FROM mall_shipment_event
                WHERE shipment_id = ? AND visible_to_user = 1
                ORDER BY event_time DESC, id DESC
                """, (RowCallbackHandler) resultSet -> events.add(new ShipmentTimeline.Event(
                resultSet.getString("event_type"),
                resultSet.getString("description"),
                resultSet.getTimestamp("event_time").toInstant(),
                resultSet.getString("source"))), latest.id());
        if (events.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ShipmentTimeline(
                latest.carrierName(), latest.trackingNo(), events));
    }

    private record ShipmentRow(long id, String carrierName, String trackingNo) {
    }
}
