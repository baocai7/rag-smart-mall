package com.example.smartmall.trade.infrastructure;

import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
import com.example.smartmall.trade.domain.OrderAddressCiphers;
import com.example.smartmall.trade.domain.OrderPage;
import com.example.smartmall.trade.domain.OrderRepository;
import com.example.smartmall.trade.domain.OrderStatus;
import com.example.smartmall.trade.domain.OrderSummary;
import com.example.smartmall.trade.domain.PlacedOrder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcOrderRepository implements OrderRepository {

    private static final String PENDING_PAYMENT = "PENDING_PAYMENT";
    private static final String PENDING_PAYMENT_LABEL = "订单已创建，待支付";
    private static final int SKU_FACT_BATCH_SIZE = 500;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcOrderRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<PlacedOrder> findByUserAndIdempotencyKey(long userId, String idempotencyKey) {
        List<Long> orderIds = jdbcTemplate.queryForList("""
                SELECT id FROM mall_order
                WHERE user_id = ? AND idempotency_key = ?
                """, Long.class, userId, idempotencyKey);
        if (orderIds.isEmpty()) {
            return Optional.empty();
        }
        return loadOrder(orderIds.getFirst());
    }

    @Override
    public OrderPage findOwnedPage(long userId, OrderStatus status, int page, int size) {
        String statusClause = status == null ? "" : " AND status = ?";
        List<Object> filterArguments = new ArrayList<>();
        filterArguments.add(userId);
        if (status != null) {
            filterArguments.add(status.name());
        }
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE user_id = ?" + statusClause,
                Long.class,
                filterArguments.toArray());

        List<Object> pageArguments = new ArrayList<>(filterArguments);
        pageArguments.add(size);
        pageArguments.add((long) page * size);
        List<OrderSummaryRow> rows = jdbcTemplate.query("""
                SELECT id, order_no, status, created_at, updated_at,
                       subtotal, shipping_fee, payable_amount
                FROM mall_order
                WHERE user_id = ?%s
                ORDER BY created_at DESC, id DESC
                LIMIT ? OFFSET ?
                """.formatted(statusClause),
                (resultSet, rowNumber) -> new OrderSummaryRow(
                        resultSet.getLong("id"),
                        resultSet.getString("order_no"),
                        resultSet.getString("status"),
                        resultSet.getTimestamp("created_at").toInstant(),
                        resultSet.getTimestamp("updated_at").toInstant(),
                        resultSet.getBigDecimal("subtotal"),
                        resultSet.getBigDecimal("shipping_fee"),
                        resultSet.getBigDecimal("payable_amount")),
                pageArguments.toArray());

        Map<Long, List<PlacedOrder.Item>> itemsByOrder = loadItemsForOrders(
                rows.stream().map(OrderSummaryRow::id).toList());
        List<OrderSummary> items = rows.stream()
                .map(row -> new OrderSummary(
                        row.id(), row.orderNo(), row.status(), row.createdAt(), row.updatedAt(),
                        row.goodsAmount(), row.freightAmount(), row.payAmount(),
                        itemsByOrder.getOrDefault(row.id(), List.of())))
                .toList();
        long totalElements = total == null ? 0 : total;
        int totalPages = totalElements == 0 ? 0 : (int) ((totalElements + size - 1) / size);
        return new OrderPage(items, page, size, totalElements, totalPages);
    }

    @Override
    public Optional<PlacedOrder> findOwnedById(long userId, long orderId) {
        List<Long> orderIds = jdbcTemplate.queryForList("""
                SELECT id FROM mall_order
                WHERE id = ? AND user_id = ?
                """, Long.class, orderId, userId);
        if (orderIds.isEmpty()) {
            return Optional.empty();
        }
        return loadOrder(orderIds.getFirst());
    }

    @Override
    public boolean canCreateOwnOrder(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:create'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public boolean canReadOwnOrder(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:read-own'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public boolean lockActiveUser(long userId) {
        return !jdbcTemplate.queryForList("""
                SELECT id FROM sys_user
                WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                FOR UPDATE
                """, Long.class, userId).isEmpty();
    }

    @Override
    public Optional<CheckoutAddressRevision> lockOwnedAddress(long userId, long addressId) {
        List<CheckoutAddressRevision> rows = jdbcTemplate.query("""
                SELECT id, updated_at, receiver_cipher, phone_cipher, phone_hash,
                       province_code, city_code, district_code, detail_cipher
                FROM sys_user_address
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> new CheckoutAddressRevision(
                resultSet.getLong("id"),
                resultSet.getTimestamp("updated_at").toInstant(),
                resultSet.getBytes("receiver_cipher"),
                resultSet.getBytes("phone_cipher"),
                resultSet.getBytes("phone_hash"),
                resultSet.getString("province_code"),
                resultSet.getString("city_code"),
                resultSet.getString("district_code"),
                resultSet.getBytes("detail_cipher")), addressId, userId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public List<SkuSellableFacts> findSkuSellableFacts(List<Long> skuIds) {
        List<Long> distinctIds = skuIds.stream().distinct().sorted().toList();
        List<SkuSellableFacts> facts = new ArrayList<>();
        for (int start = 0; start < distinctIds.size(); start += SKU_FACT_BATCH_SIZE) {
            facts.addAll(findSkuFactsBatch(distinctIds.subList(
                    start, Math.min(start + SKU_FACT_BATCH_SIZE, distinctIds.size()))));
        }
        return facts;
    }

    private List<SkuSellableFacts> findSkuFactsBatch(List<Long> skuIds) {
        String placeholders = skuIds.stream().map(ignored -> "?").collect(Collectors.joining(", "));
        return jdbcTemplate.query("""
                SELECT s.id AS sku_id,
                       s.product_id,
                       p.product_no,
                       s.sku_code,
                       p.title,
                       CAST(s.spec_json AS CHAR) AS spec_json,
                       s.sale_price,
                       s.status AS sku_status,
                       s.deleted_at AS sku_deleted_at,
                       p.status AS product_status,
                       p.deleted_at AS product_deleted_at,
                       c.status AS category_status,
                       c.deleted_at AS category_deleted_at,
                       COALESCE((
                         SELECT SUM(i.available_qty)
                         FROM mall_inventory i
                         JOIN mall_warehouse w
                           ON w.id = i.warehouse_id AND w.status = 'ENABLED'
                         WHERE i.sku_id = s.id
                       ), 0) AS available_quantity,
                       (
                         SELECT f.object_key
                         FROM mall_product_media pm
                         JOIN sys_file_object f ON f.id = pm.file_id
                         WHERE pm.product_id = p.id
                           AND pm.media_type = 'IMAGE'
                           AND f.biz_type = 'PRODUCT_MEDIA'
                           AND f.status = 'ACTIVE'
                           AND f.deleted_at IS NULL
                         ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                         LIMIT 1
                       ) AS image_object_key,
                       (
                         SELECT pm.file_id
                         FROM mall_product_media pm
                         JOIN sys_file_object f ON f.id = pm.file_id
                         WHERE pm.product_id = p.id
                           AND pm.media_type = 'IMAGE'
                           AND f.biz_type = 'PRODUCT_MEDIA'
                           AND f.status = 'ACTIVE'
                           AND f.deleted_at IS NULL
                         ORDER BY pm.is_main DESC, pm.sort_order, pm.id
                         LIMIT 1
                       ) AS cover_file_id
                FROM mall_sku s
                JOIN mall_product p ON p.id = s.product_id
                JOIN mall_category c ON c.id = p.category_id
                WHERE s.id IN (%s)
                """.formatted(placeholders), (resultSet, rowNumber) -> {
            long coverFileId = resultSet.getLong("cover_file_id");
            Long nullableCover = resultSet.wasNull() ? null : coverFileId;
            boolean productOnSale = "ON_SALE".equals(resultSet.getString("product_status"))
                    && resultSet.getTimestamp("product_deleted_at") == null
                    && "ENABLED".equals(resultSet.getString("category_status"))
                    && resultSet.getTimestamp("category_deleted_at") == null;
            boolean skuEnabled = "ENABLED".equals(resultSet.getString("sku_status"))
                    && resultSet.getTimestamp("sku_deleted_at") == null;
            return new SkuSellableFacts(
                    resultSet.getLong("product_id"),
                    resultSet.getLong("sku_id"),
                    resultSet.getString("product_no"),
                    resultSet.getString("sku_code"),
                    resultSet.getString("title"),
                    resultSet.getString("spec_json"),
                    resultSet.getString("image_object_key"),
                    nullableCover,
                    resultSet.getBigDecimal("sale_price"),
                    productOnSale,
                    skuEnabled,
                    resultSet.getLong("available_quantity"));
        }, skuIds.toArray());
    }

    @Override
    public List<InventoryRow> lockInventoryRows(List<Long> skuIds) {
        if (skuIds.isEmpty()) {
            return List.of();
        }
        String placeholders = skuIds.stream().map(ignored -> "?").collect(Collectors.joining(", "));
        List<Object> args = new ArrayList<>(skuIds);
        return jdbcTemplate.query("""
                SELECT i.id, i.warehouse_id, i.sku_id, i.on_hand_qty, i.reserved_qty, i.available_qty
                FROM mall_inventory i
                JOIN mall_warehouse w ON w.id = i.warehouse_id AND w.status = 'ENABLED'
                WHERE i.sku_id IN (%s)
                ORDER BY i.warehouse_id, i.sku_id
                FOR UPDATE
                """.formatted(placeholders), args.toArray(), (resultSet, rowNumber) -> new InventoryRow(
                resultSet.getLong("id"),
                resultSet.getLong("warehouse_id"),
                resultSet.getLong("sku_id"),
                resultSet.getInt("on_hand_qty"),
                resultSet.getInt("reserved_qty"),
                resultSet.getInt("available_qty")));
    }

    @Override
    public void reserveInventory(long inventoryId, int deltaReserved) {
        requireSingleRow(jdbcTemplate.update("""
                UPDATE mall_inventory
                SET reserved_qty = reserved_qty + ?,
                    version = version + 1
                WHERE id = ?
                  AND available_qty >= ?
                """, deltaReserved, inventoryId, deltaReserved), "inventory reserve");
    }

    @Override
    public void insertInventoryLog(InventoryReserveLog log) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'RESERVE', ?, 0, ?, ?, ?, ?, ?, ?, ?, ?)
                """, log.id(), log.warehouseId(), log.skuId(), log.orderId(), log.idempotencyKey(),
                log.deltaReserved(), log.beforeOnHand(), log.afterOnHand(),
                log.beforeReserved(), log.afterReserved(), log.reason(),
                log.actorUserId(), log.traceId()), "inventory log");
    }

    @Override
    public void insertOrder(NewOrder order) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash, source, remark)
                VALUES (?, ?, ?, 'PENDING_PAYMENT', ?, 0.00, ?, ?, 0.00, ?, ?, ?, 'WEB', ?)
                """, order.id(), order.orderNo(), order.userId(), order.subtotal(),
                order.shippingFee(), order.payableAmount(), order.idempotencyKey(),
                order.requestHash(), order.previewTokenHash(), order.remark()), "order");
    }

    @Override
    public void insertOrderItem(NewOrderItem item) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order_item
                  (id, order_id, product_id, sku_id, product_no_snapshot, sku_code_snapshot,
                   title_snapshot, spec_snapshot, image_object_key_snapshot, unit_price,
                   quantity, discount_amount, line_amount)
                VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS JSON), ?, ?, ?, 0.00, ?)
                """, item.id(), item.orderId(), item.productId(), item.skuId(),
                item.productNoSnapshot(), item.skuCodeSnapshot(), item.titleSnapshot(),
                item.specSnapshotJson(), item.imageObjectKeySnapshot(), item.unitPrice(),
                item.quantity(), item.lineAmount()), "order item");
    }

    @Override
    public void insertOrderAddress(NewOrderAddress address) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order_address
                  (id, order_id, receiver_cipher, phone_cipher, phone_hash,
                   province_code, city_code, district_code, detail_cipher, snapshot_hash)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, address.id(), address.orderId(), address.receiverCipher(),
                address.phoneCipher(), address.phoneHash(), address.provinceCode(),
                address.cityCode(), address.districtCode(), address.detailCipher(),
                address.snapshotHash()), "order address");
    }

    @Override
    public void insertStatusLog(NewOrderStatusLog statusLog) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order_status_log
                  (id, order_id, from_status, to_status, actor_user_id, actor_type,
                   accepted, reason, trace_id)
                VALUES (?, ?, NULL, ?, ?, ?, 1, ?, ?)
                """, statusLog.id(), statusLog.orderId(), statusLog.toStatus(),
                statusLog.actorUserId(), statusLog.actorType(), statusLog.reason(),
                statusLog.traceId()), "order status log");
    }

    @Override
    public void insertOrderCreatedEvent(OrderCreatedEvent event) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO ops_outbox_event
                  (id, event_id, aggregate_type, aggregate_id, aggregate_version,
                   event_type, payload_json)
                VALUES (?, ?, 'ORDER', ?, 0, 'ORDER_CREATED', CAST(? AS JSON))
                """, event.id(), event.eventId(), event.orderId(), event.payloadJson()),
                "order created outbox event");
    }

    @Override
    public void deleteSelectedCartLines(long userId, List<Long> skuIds) {
        if (skuIds.isEmpty()) {
            return;
        }
        Optional<Long> cartId = jdbcTemplate.query("""
                SELECT id FROM mall_cart
                WHERE user_id = ? AND status = 'ACTIVE'
                """, (ResultSet resultSet) -> resultSet.next()
                ? Optional.of(resultSet.getLong(1))
                : Optional.empty(), userId);
        if (cartId.isEmpty()) {
            return;
        }
        String placeholders = skuIds.stream().map(ignored -> "?").collect(Collectors.joining(", "));
        List<Object> args = new ArrayList<>();
        args.add(cartId.get());
        args.addAll(skuIds);
        jdbcTemplate.update("""
                DELETE FROM mall_cart_item
                WHERE cart_id = ? AND sku_id IN (%s) AND selected = 1
                """.formatted(placeholders), args.toArray());
    }

    private Optional<PlacedOrder> loadOrder(long orderId) {
        List<PlacedOrder> headers = jdbcTemplate.query("""
                SELECT id, order_no, user_id, status, created_at, updated_at, remark,
                       subtotal, shipping_fee, payable_amount, idempotency_key, request_hash
                FROM mall_order
                WHERE id = ?
                """, (resultSet, rowNumber) -> mapHeader(resultSet), orderId);
        if (headers.isEmpty()) {
            return Optional.empty();
        }
        PlacedOrder header = headers.getFirst();
        OrderAddressCiphers address = loadAddress(orderId);
        List<PlacedOrder.Item> items = loadItems(orderId);
        List<PlacedOrder.StatusEvent> timeline = loadTimeline(orderId);
        return Optional.of(new PlacedOrder(
                header.id(),
                header.orderNo(),
                header.userId(),
                header.status(),
                header.createdAt(),
                header.updatedAt(),
                header.remark(),
                header.goodsAmount(),
                header.freightAmount(),
                header.payAmount(),
                header.idempotencyKey(),
                header.requestHash(),
                address,
                items,
                timeline));
    }

    private PlacedOrder mapHeader(ResultSet resultSet) throws SQLException {
        return new PlacedOrder(
                resultSet.getLong("id"),
                resultSet.getString("order_no"),
                resultSet.getLong("user_id"),
                resultSet.getString("status"),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getTimestamp("updated_at").toInstant(),
                resultSet.getString("remark"),
                resultSet.getBigDecimal("subtotal"),
                resultSet.getBigDecimal("shipping_fee"),
                resultSet.getBigDecimal("payable_amount"),
                resultSet.getString("idempotency_key"),
                resultSet.getBytes("request_hash"),
                new OrderAddressCiphers(
                        new byte[0], new byte[0], new byte[0], "", "", "", new byte[0], new byte[0]),
                List.of(),
                List.of());
    }

    private OrderAddressCiphers loadAddress(long orderId) {
        List<OrderAddressCiphers> rows = jdbcTemplate.query("""
                SELECT receiver_cipher, phone_cipher, phone_hash, province_code, city_code,
                       district_code, detail_cipher, snapshot_hash
                FROM mall_order_address
                WHERE order_id = ?
                """, (resultSet, rowNumber) -> new OrderAddressCiphers(
                resultSet.getBytes("receiver_cipher"),
                resultSet.getBytes("phone_cipher"),
                resultSet.getBytes("phone_hash"),
                resultSet.getString("province_code"),
                resultSet.getString("city_code"),
                resultSet.getString("district_code"),
                resultSet.getBytes("detail_cipher"),
                resultSet.getBytes("snapshot_hash")), orderId);
        if (rows.isEmpty()) {
            throw new IllegalStateException("Order address snapshot is missing for order " + orderId);
        }
        return rows.getFirst();
    }

    private List<PlacedOrder.Item> loadItems(long orderId) {
        return loadItemsForOrders(List.of(orderId)).getOrDefault(orderId, List.of());
    }

    private Map<Long, List<PlacedOrder.Item>> loadItemsForOrders(List<Long> orderIds) {
        if (orderIds.isEmpty()) {
            return Map.of();
        }
        String placeholders = orderIds.stream().map(ignored -> "?").collect(Collectors.joining(", "));
        Map<Long, List<PlacedOrder.Item>> itemsByOrder = new HashMap<>();
        jdbcTemplate.query("""
                SELECT order_id, product_id, sku_id, title_snapshot, image_object_key_snapshot,
                       CAST(spec_snapshot AS CHAR) AS spec_snapshot, unit_price, quantity, line_amount,
                       (
                         SELECT f.id
                         FROM sys_file_object f
                         WHERE f.object_key = oi.image_object_key_snapshot
                           AND f.deleted_at IS NULL
                         ORDER BY f.id
                         LIMIT 1
                       ) AS cover_file_id
                FROM mall_order_item oi
                WHERE order_id IN (%s)
                ORDER BY order_id, id
                """.formatted(placeholders),
                resultSet -> {
            long coverFileId = resultSet.getLong("cover_file_id");
            String cover = resultSet.wasNull()
                    ? ""
                    : ApiPaths.BASE + "/files/" + Long.toUnsignedString(coverFileId) + "/content";
            PlacedOrder.Item item = new PlacedOrder.Item(
                    resultSet.getLong("product_id"),
                    resultSet.getLong("sku_id"),
                    resultSet.getString("title_snapshot"),
                    cover,
                    specsText(resultSet.getString("spec_snapshot")),
                    resultSet.getBigDecimal("unit_price"),
                    resultSet.getInt("quantity"),
                    resultSet.getBigDecimal("line_amount"));
            itemsByOrder.computeIfAbsent(resultSet.getLong("order_id"), ignored -> new ArrayList<>())
                    .add(item);
        }, orderIds.toArray());
        return itemsByOrder;
    }

    private record OrderSummaryRow(
            long id,
            String orderNo,
            String status,
            java.time.Instant createdAt,
            java.time.Instant updatedAt,
            BigDecimal goodsAmount,
            BigDecimal freightAmount,
            BigDecimal payAmount) {
    }

    private List<PlacedOrder.StatusEvent> loadTimeline(long orderId) {
        return jdbcTemplate.query("""
                SELECT to_status, actor_type, created_at
                FROM mall_order_status_log
                WHERE order_id = ? AND accepted = 1
                ORDER BY created_at, id
                """, (resultSet, rowNumber) -> {
            String status = resultSet.getString("to_status");
            return new PlacedOrder.StatusEvent(
                    status,
                    timelineLabel(status),
                    resultSet.getTimestamp("created_at").toInstant(),
                    resultSet.getString("actor_type"));
        }, orderId);
    }

    private String specsText(String specJson) {
        if (specJson == null || specJson.isBlank()) {
            return "";
        }
        try {
            JsonNode node = objectMapper.readTree(specJson);
            if (!node.isObject()) {
                return "";
            }
            Map<String, String> specs = new LinkedHashMap<>();
            node.fields().forEachRemaining(entry ->
                    specs.put(entry.getKey(), entry.getValue().asText("")));
            return specs.entrySet().stream()
                    .map(entry -> entry.getKey() + ": " + entry.getValue())
                    .collect(Collectors.joining(" / "));
        } catch (Exception exception) {
            throw new IllegalStateException("Stored order item specs are invalid JSON.", exception);
        }
    }

    private static String timelineLabel(String status) {
        if (PENDING_PAYMENT.equals(status)) {
            return PENDING_PAYMENT_LABEL;
        }
        return status;
    }

    private void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException("Expected one row while writing " + operation);
        }
    }
}
