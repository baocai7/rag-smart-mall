package com.example.smartmall.fulfillment.infrastructure;

import com.example.smartmall.fulfillment.domain.FulfillmentOrderGroup;
import com.example.smartmall.fulfillment.domain.FulfillmentQueuePage;
import com.example.smartmall.fulfillment.domain.FulfillmentQueueQuery;
import com.example.smartmall.fulfillment.domain.FulfillmentQueueRepository;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcFulfillmentQueueRepository implements FulfillmentQueueRepository {

    private static final String QUEUE_FROM = """
            FROM (
              SELECT l.order_id, l.warehouse_id
              FROM mall_inventory_log l
              JOIN mall_order queue_order ON queue_order.id = l.order_id
              WHERE l.order_id IS NOT NULL
                AND queue_order.status IN ('PAID', 'PICKING')
                AND queue_order.paid_at IS NOT NULL
              GROUP BY l.order_id, l.warehouse_id
              HAVING SUM(l.delta_reserved) > 0
            ) queue_group
            JOIN mall_order o ON o.id = queue_group.order_id
            JOIN mall_warehouse w ON w.id = queue_group.warehouse_id
            JOIN mall_order_address a ON a.order_id = o.id
            WHERE NOT EXISTS (
              SELECT 1
              FROM mall_shipment claimed
              WHERE claimed.order_id = queue_group.order_id
                AND claimed.warehouse_id = queue_group.warehouse_id
            )
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcFulfillmentQueueRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public FulfillmentQueuePage findQueue(
            WarehouseAccessScope scope, FulfillmentQueueQuery query) {
        SqlFilter filter = queueFilter(scope, query);
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + QUEUE_FROM + filter.sql(),
                Long.class,
                filter.arguments().toArray());

        List<Object> arguments = new ArrayList<>(filter.arguments());
        arguments.add(query.size());
        arguments.add((long) (query.page() - 1) * query.size());
        List<Header> headers = jdbcTemplate.query("""
                SELECT o.id AS order_id,
                       o.order_no,
                       o.status,
                       o.paid_at,
                       o.created_at,
                       o.version,
                       w.id AS warehouse_id,
                       w.warehouse_code,
                       w.name AS warehouse_name,
                       a.receiver_cipher,
                       a.phone_cipher,
                       a.province_code,
                       a.city_code,
                       a.district_code,
                       a.detail_cipher
                """ + QUEUE_FROM + filter.sql()
                + " ORDER BY o.paid_at, o.id, w.id LIMIT ? OFFSET ?",
                (resultSet, rowNumber) -> toHeader(resultSet),
                arguments.toArray());

        Map<GroupKey, List<FulfillmentOrderGroup.Line>> lines = loadLines(headers);
        List<FulfillmentOrderGroup> items = headers.stream().map(header -> new FulfillmentOrderGroup(
                header.orderId(),
                header.orderNo(),
                header.status(),
                header.paidAt(),
                header.createdAt(),
                header.version(),
                header.warehouseId(),
                header.warehouseCode(),
                header.warehouseName(),
                header.receiverCipher(),
                header.phoneCipher(),
                header.provinceCode(),
                header.cityCode(),
                header.districtCode(),
                header.detailCipher(),
                lines.getOrDefault(new GroupKey(header.orderId(), header.warehouseId()), List.of())))
                .toList();
        return new FulfillmentQueuePage(
                items, total == null ? 0 : total, query.page(), query.size());
    }

    private Map<GroupKey, List<FulfillmentOrderGroup.Line>> loadLines(List<Header> headers) {
        if (headers.isEmpty()) {
            return Map.of();
        }
        String predicates = headers.stream()
                .map(ignored -> "(reserve.order_id = ? AND reserve.warehouse_id = ?)")
                .collect(Collectors.joining(" OR "));
        List<Object> arguments = new ArrayList<>();
        for (Header header : headers) {
            arguments.add(header.orderId());
            arguments.add(header.warehouseId());
        }
        Map<GroupKey, List<FulfillmentOrderGroup.Line>> result = new HashMap<>();
        String lineSql = """
                SELECT reserve.order_id,
                       reserve.warehouse_id,
                       oi.id AS order_item_id,
                       oi.sku_id,
                       oi.sku_code_snapshot,
                       oi.title_snapshot,
                       CAST(oi.spec_snapshot AS CHAR) AS spec_json,
                       oi.quantity,
                       reserve.remaining_quantity
                FROM (
                  SELECT order_id, warehouse_id, sku_id,
                         SUM(delta_reserved) AS remaining_quantity
                  FROM mall_inventory_log
                  WHERE order_id IS NOT NULL
                  GROUP BY order_id, warehouse_id, sku_id
                  HAVING SUM(delta_reserved) > 0
                ) reserve
                JOIN mall_order_item oi
                  ON oi.order_id = reserve.order_id AND oi.sku_id = reserve.sku_id
                WHERE %s
                ORDER BY reserve.order_id, reserve.warehouse_id, oi.id
                """.formatted(predicates);
        jdbcTemplate.query(lineSql, resultSet -> {
            GroupKey key = new GroupKey(
                    resultSet.getLong("order_id"), resultSet.getLong("warehouse_id"));
            result.computeIfAbsent(key, ignored -> new ArrayList<>()).add(
                    new FulfillmentOrderGroup.Line(
                            resultSet.getLong("order_item_id"),
                            resultSet.getLong("sku_id"),
                            resultSet.getString("sku_code_snapshot"),
                            resultSet.getString("title_snapshot"),
                            resultSet.getString("spec_json"),
                            resultSet.getInt("quantity"),
                            resultSet.getInt("remaining_quantity")));
        }, arguments.toArray());
        return result;
    }

    private SqlFilter queueFilter(
            WarehouseAccessScope scope, FulfillmentQueueQuery query) {
        StringBuilder sql = new StringBuilder();
        List<Object> arguments = new ArrayList<>();
        if (!scope.allWarehouses()) {
            sql.append("""
                    AND EXISTS (
                      SELECT 1
                      FROM sys_user_warehouse uw
                      WHERE uw.user_id = ? AND uw.warehouse_id = w.id
                    )
                    """);
            arguments.add(scope.userId());
        }
        if (query.warehouseId() != null) {
            sql.append("AND w.id = ?\n");
            arguments.add(query.warehouseId());
        }
        if (query.status() != null) {
            sql.append("AND o.status = ?\n");
            arguments.add(query.status());
        }
        if (query.paidFrom() != null) {
            sql.append("AND o.paid_at >= ?\n");
            arguments.add(Timestamp.from(query.paidFrom()));
        }
        if (query.paidTo() != null) {
            sql.append("AND o.paid_at <= ?\n");
            arguments.add(Timestamp.from(query.paidTo()));
        }
        return new SqlFilter(sql.toString(), List.copyOf(arguments));
    }

    private Header toHeader(ResultSet resultSet) throws SQLException {
        return new Header(
                resultSet.getLong("order_id"),
                resultSet.getString("order_no"),
                resultSet.getString("status"),
                resultSet.getTimestamp("paid_at").toInstant(),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getInt("version"),
                resultSet.getLong("warehouse_id"),
                resultSet.getString("warehouse_code"),
                resultSet.getString("warehouse_name"),
                resultSet.getBytes("receiver_cipher"),
                resultSet.getBytes("phone_cipher"),
                resultSet.getString("province_code"),
                resultSet.getString("city_code"),
                resultSet.getString("district_code"),
                resultSet.getBytes("detail_cipher"));
    }

    private record GroupKey(long orderId, long warehouseId) {
    }

    private record SqlFilter(String sql, List<Object> arguments) {
    }

    private record Header(
            long orderId,
            String orderNo,
            String status,
            java.time.Instant paidAt,
            java.time.Instant createdAt,
            int version,
            long warehouseId,
            String warehouseCode,
            String warehouseName,
            byte[] receiverCipher,
            byte[] phoneCipher,
            String provinceCode,
            String cityCode,
            String districtCode,
            byte[] detailCipher) {

        private Header {
            receiverCipher = receiverCipher.clone();
            phoneCipher = phoneCipher.clone();
            detailCipher = detailCipher.clone();
        }

        @Override
        public byte[] receiverCipher() {
            return receiverCipher.clone();
        }

        @Override
        public byte[] phoneCipher() {
            return phoneCipher.clone();
        }

        @Override
        public byte[] detailCipher() {
            return detailCipher.clone();
        }
    }
}
