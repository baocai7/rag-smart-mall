package com.example.smartmall.fulfillment.infrastructure;

import com.example.smartmall.fulfillment.domain.FulfillmentReadRepository;
import com.example.smartmall.fulfillment.domain.InventoryBalance;
import com.example.smartmall.fulfillment.domain.InventoryBalancePage;
import com.example.smartmall.fulfillment.domain.InventoryLedgerEntry;
import com.example.smartmall.fulfillment.domain.InventoryLedgerPage;
import com.example.smartmall.fulfillment.domain.InventorySearchQuery;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.fulfillment.domain.WarehouseSummary;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcFulfillmentReadRepository implements FulfillmentReadRepository {

    private static final String INVENTORY_FROM = """
            FROM mall_inventory i
            JOIN mall_warehouse w ON w.id = i.warehouse_id
            JOIN mall_sku s ON s.id = i.sku_id AND s.deleted_at IS NULL
            JOIN mall_product p ON p.id = s.product_id AND p.deleted_at IS NULL
            WHERE 1 = 1
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcFulfillmentReadRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<WarehouseSummary> findWarehouses(WarehouseAccessScope scope) {
        String scopeSql = scope.allWarehouses() ? "" : """
                WHERE EXISTS (
                  SELECT 1
                  FROM sys_user_warehouse uw
                  WHERE uw.user_id = ? AND uw.warehouse_id = w.id
                )
                """;
        Object[] arguments = scope.allWarehouses()
                ? new Object[0] : new Object[] {scope.userId()};
        return jdbcTemplate.query("""
                SELECT w.id, w.warehouse_code, w.name, w.region_code, w.status
                FROM mall_warehouse w
                """ + scopeSql + " ORDER BY w.name, w.id",
                (resultSet, rowNumber) -> new WarehouseSummary(
                        resultSet.getLong("id"),
                        resultSet.getString("warehouse_code"),
                        resultSet.getString("name"),
                        resultSet.getString("region_code"),
                        resultSet.getString("status")),
                arguments);
    }

    @Override
    public InventoryBalancePage findInventory(
            WarehouseAccessScope scope, InventorySearchQuery query) {
        SqlFilter filter = inventoryFilter(scope, query);
        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) " + INVENTORY_FROM + filter.sql(),
                Long.class,
                filter.arguments().toArray());

        List<Object> arguments = new ArrayList<>(filter.arguments());
        arguments.add(query.size());
        arguments.add((long) (query.page() - 1) * query.size());
        List<InventoryBalance> items = jdbcTemplate.query("""
                SELECT i.id,
                       i.warehouse_id,
                       w.warehouse_code,
                       w.name AS warehouse_name,
                       w.status AS warehouse_status,
                       i.sku_id,
                       s.sku_code,
                       s.status AS sku_status,
                       s.product_id,
                       p.product_no,
                       p.title AS product_title,
                       i.on_hand_qty,
                       i.reserved_qty,
                       i.available_qty,
                       i.version,
                       i.updated_at
                """ + INVENTORY_FROM + filter.sql()
                + " ORDER BY w.name, w.id, s.sku_code, s.id LIMIT ? OFFSET ?",
                (resultSet, rowNumber) -> toInventory(resultSet),
                arguments.toArray());
        return new InventoryBalancePage(
                items, total == null ? 0 : total, query.page(), query.size());
    }

    @Override
    public boolean canReadInventory(WarehouseAccessScope scope, long inventoryId) {
        List<Object> arguments = new ArrayList<>();
        arguments.add(inventoryId);
        String scopeSql = warehouseScopeSql(scope, arguments, "i.warehouse_id");
        Long count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_inventory i
                WHERE i.id = ?
                """ + scopeSql, Long.class, arguments.toArray());
        return count != null && count > 0;
    }

    @Override
    public InventoryLedgerPage findInventoryLedger(
            WarehouseAccessScope scope, long inventoryId, int page, int size) {
        List<Object> countArguments = new ArrayList<>();
        countArguments.add(inventoryId);
        String countScope = warehouseScopeSql(scope, countArguments, "i.warehouse_id");
        Long total = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_inventory_log l
                JOIN mall_inventory i
                  ON i.warehouse_id = l.warehouse_id AND i.sku_id = l.sku_id
                WHERE i.id = ?
                """ + countScope, Long.class, countArguments.toArray());

        List<Object> listArguments = new ArrayList<>();
        listArguments.add(inventoryId);
        String listScope = warehouseScopeSql(scope, listArguments, "i.warehouse_id");
        listArguments.add(size);
        listArguments.add((long) (page - 1) * size);
        List<InventoryLedgerEntry> items = jdbcTemplate.query("""
                SELECT l.id,
                       l.order_id,
                       l.biz_type,
                       l.delta_on_hand,
                       l.delta_reserved,
                       l.before_on_hand,
                       l.after_on_hand,
                       l.before_reserved,
                       l.after_reserved,
                       l.reason,
                       l.actor_user_id,
                       l.trace_id,
                       l.created_at
                FROM mall_inventory_log l
                JOIN mall_inventory i
                  ON i.warehouse_id = l.warehouse_id AND i.sku_id = l.sku_id
                WHERE i.id = ?
                """ + listScope + " ORDER BY l.created_at DESC, l.id DESC LIMIT ? OFFSET ?",
                (resultSet, rowNumber) -> toLedgerEntry(resultSet),
                listArguments.toArray());
        return new InventoryLedgerPage(
                inventoryId, items, total == null ? 0 : total, page, size);
    }

    private SqlFilter inventoryFilter(
            WarehouseAccessScope scope, InventorySearchQuery query) {
        StringBuilder sql = new StringBuilder();
        List<Object> arguments = new ArrayList<>();
        sql.append(warehouseScopeSql(scope, arguments, "i.warehouse_id"));
        if (query.warehouseId() != null) {
            sql.append("AND i.warehouse_id = ?\n");
            arguments.add(query.warehouseId());
        }
        if (query.skuId() != null) {
            sql.append("AND i.sku_id = ?\n");
            arguments.add(query.skuId());
        }
        if (query.keyword() != null) {
            sql.append("""
                    AND LOCATE(LOWER(?), LOWER(CONCAT_WS(' ',
                      w.warehouse_code, w.name, s.sku_code, p.product_no, p.title,
                      CAST(i.id AS CHAR), CAST(s.id AS CHAR)))) > 0
                    """);
            arguments.add(query.keyword());
        }
        return new SqlFilter(sql.toString(), List.copyOf(arguments));
    }

    private String warehouseScopeSql(
            WarehouseAccessScope scope, List<Object> arguments, String warehouseColumn) {
        if (scope.allWarehouses()) {
            return "";
        }
        arguments.add(scope.userId());
        return """
                AND EXISTS (
                  SELECT 1
                  FROM sys_user_warehouse uw
                  WHERE uw.user_id = ? AND uw.warehouse_id = %s
                )
                """.formatted(warehouseColumn);
    }

    private InventoryBalance toInventory(ResultSet resultSet) throws SQLException {
        return new InventoryBalance(
                resultSet.getLong("id"),
                resultSet.getLong("warehouse_id"),
                resultSet.getString("warehouse_code"),
                resultSet.getString("warehouse_name"),
                resultSet.getString("warehouse_status"),
                resultSet.getLong("sku_id"),
                resultSet.getString("sku_code"),
                resultSet.getString("sku_status"),
                resultSet.getLong("product_id"),
                resultSet.getString("product_no"),
                resultSet.getString("product_title"),
                resultSet.getInt("on_hand_qty"),
                resultSet.getInt("reserved_qty"),
                resultSet.getInt("available_qty"),
                resultSet.getInt("version"),
                resultSet.getTimestamp("updated_at").toLocalDateTime());
    }

    private InventoryLedgerEntry toLedgerEntry(ResultSet resultSet) throws SQLException {
        long orderId = resultSet.getLong("order_id");
        Long nullableOrderId = resultSet.wasNull() ? null : orderId;
        long actorUserId = resultSet.getLong("actor_user_id");
        Long nullableActorUserId = resultSet.wasNull() ? null : actorUserId;
        return new InventoryLedgerEntry(
                resultSet.getLong("id"),
                nullableOrderId,
                resultSet.getString("biz_type"),
                resultSet.getInt("delta_on_hand"),
                resultSet.getInt("delta_reserved"),
                resultSet.getInt("before_on_hand"),
                resultSet.getInt("after_on_hand"),
                resultSet.getInt("before_reserved"),
                resultSet.getInt("after_reserved"),
                resultSet.getString("reason"),
                nullableActorUserId,
                resultSet.getString("trace_id"),
                resultSet.getTimestamp("created_at").toLocalDateTime());
    }

    private record SqlFilter(String sql, List<Object> arguments) {
    }
}
