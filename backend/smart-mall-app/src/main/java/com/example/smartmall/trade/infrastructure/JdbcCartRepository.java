package com.example.smartmall.trade.infrastructure;

import com.example.smartmall.trade.domain.CartItemValidity;
import com.example.smartmall.trade.domain.CartLine;
import com.example.smartmall.trade.domain.CartRepository;
import com.example.smartmall.trade.domain.CartSkuAvailability;
import com.example.smartmall.trade.domain.CartSnapshot;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCartRepository implements CartRepository {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcCartRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean canAccessOwnCart(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='cart:manage-own'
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
    public OptionalLong findActiveCartId(long userId) {
        List<Long> rows = jdbcTemplate.queryForList("""
                SELECT id FROM mall_cart
                WHERE user_id = ? AND status = 'ACTIVE'
                """, Long.class, userId);
        return rows.isEmpty() ? OptionalLong.empty() : OptionalLong.of(rows.getFirst());
    }

    @Override
    public void createActiveCart(long cartId, long userId) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_cart (id, user_id, status)
                VALUES (?, ?, 'ACTIVE')
                """, cartId, userId), "active cart");
    }

    @Override
    public Optional<CartSkuAvailability> findSkuAvailability(long skuId) {
        List<CartSkuAvailability> rows = jdbcTemplate.query("""
                SELECT s.id,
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
                       ), 0) AS available_quantity
                FROM mall_sku s
                JOIN mall_product p ON p.id = s.product_id
                JOIN mall_category c ON c.id = p.category_id
                WHERE s.id = ?
                """, (resultSet, rowNumber) -> new CartSkuAvailability(
                resultSet.getLong("id"),
                resultSet.getBigDecimal("sale_price"),
                resultSet.getLong("available_quantity"),
                isProductSellable(resultSet),
                isSkuEnabled(resultSet)), skuId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public OptionalInt lockItemQuantity(long cartId, long skuId) {
        List<Integer> rows = jdbcTemplate.queryForList("""
                SELECT quantity FROM mall_cart_item
                WHERE cart_id = ? AND sku_id = ?
                FOR UPDATE
                """, Integer.class, cartId, skuId);
        return rows.isEmpty() ? OptionalInt.empty() : OptionalInt.of(rows.getFirst());
    }

    @Override
    public void createItem(long itemId, long cartId, long skuId, int quantity) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_cart_item
                  (id, cart_id, sku_id, quantity, selected)
                VALUES (?, ?, ?, ?, 1)
                """, itemId, cartId, skuId, quantity), "cart item");
    }

    @Override
    public void updateItemQuantity(long cartId, long skuId, int quantity) {
        requireSingleRow(jdbcTemplate.update("""
                UPDATE mall_cart_item
                SET quantity = ?, version = version + 1
                WHERE cart_id = ? AND sku_id = ?
                """, quantity, cartId, skuId), "cart item quantity");
    }

    @Override
    public void updateItemSelection(long cartId, long skuId, boolean selected) {
        requireSingleRow(jdbcTemplate.update("""
                UPDATE mall_cart_item
                SET selected = ?, version = version + 1
                WHERE cart_id = ? AND sku_id = ?
                """, selected, cartId, skuId), "cart item selection");
    }

    @Override
    public void deleteItem(long cartId, long skuId) {
        requireSingleRow(jdbcTemplate.update("""
                DELETE FROM mall_cart_item
                WHERE cart_id = ? AND sku_id = ?
                """, cartId, skuId), "cart item deletion");
    }

    @Override
    public CartSnapshot findActiveCart(long userId) {
        OptionalLong cartId = findActiveCartId(userId);
        if (cartId.isEmpty()) {
            return CartSnapshot.empty();
        }
        List<CartLine> lines = jdbcTemplate.query("""
                SELECT s.product_id,
                       ci.sku_id,
                       p.title,
                       s.sku_code,
                       s.sale_price,
                       ci.quantity,
                       ci.selected,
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
                       CASE WHEN p.status = 'ON_SALE' AND p.deleted_at IS NULL THEN (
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
                       ) END AS cover_file_id,
                       COALESCE((
                         SELECT JSON_OBJECTAGG(a.name, ss.value_text)
                         FROM mall_sku_spec ss
                         JOIN mall_attribute a ON a.id = ss.attribute_id
                         WHERE ss.sku_id = s.id
                       ), JSON_OBJECT()) AS specs_json
                FROM mall_cart_item ci
                JOIN mall_sku s ON s.id = ci.sku_id
                JOIN mall_product p ON p.id = s.product_id
                JOIN mall_category c ON c.id = p.category_id
                WHERE ci.cart_id = ?
                ORDER BY ci.updated_at DESC, ci.id DESC
                """, (resultSet, rowNumber) -> toLine(resultSet), cartId.getAsLong());
        return new CartSnapshot(lines);
    }

    private CartLine toLine(ResultSet resultSet) throws SQLException {
        long availableQuantity = resultSet.getLong("available_quantity");
        int quantity = resultSet.getInt("quantity");
        long coverFileId = resultSet.getLong("cover_file_id");
        Long nullableCoverFileId = resultSet.wasNull() ? null : coverFileId;
        return new CartLine(
                resultSet.getLong("product_id"),
                resultSet.getLong("sku_id"),
                resultSet.getString("title"),
                resultSet.getString("sku_code"),
                parseSpecs(resultSet.getString("specs_json")),
                nullableCoverFileId,
                quantity,
                resultSet.getBoolean("selected"),
                resultSet.getBigDecimal("sale_price"),
                availableQuantity,
                validity(resultSet, quantity, availableQuantity));
    }

    private CartItemValidity validity(
            ResultSet resultSet,
            int quantity,
            long availableQuantity) throws SQLException {
        if (!isProductSellable(resultSet)) {
            return CartItemValidity.PRODUCT_OFF_SALE;
        }
        if (!isSkuEnabled(resultSet)) {
            return CartItemValidity.SKU_DISABLED;
        }
        if (availableQuantity == 0) {
            return CartItemValidity.OUT_OF_STOCK;
        }
        if (availableQuantity < quantity) {
            return CartItemValidity.INSUFFICIENT_STOCK;
        }
        return CartItemValidity.VALID;
    }

    private boolean isProductSellable(ResultSet resultSet) throws SQLException {
        return "ON_SALE".equals(resultSet.getString("product_status"))
                && resultSet.getTimestamp("product_deleted_at") == null
                && "ENABLED".equals(resultSet.getString("category_status"))
                && resultSet.getTimestamp("category_deleted_at") == null;
    }

    private boolean isSkuEnabled(ResultSet resultSet) throws SQLException {
        return "ENABLED".equals(resultSet.getString("sku_status"))
                && resultSet.getTimestamp("sku_deleted_at") == null;
    }

    private Map<String, String> parseSpecs(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            if (!node.isObject()) {
                return Map.of();
            }
            Map<String, String> result = new LinkedHashMap<>();
            node.fields().forEachRemaining(entry ->
                    result.put(entry.getKey(), entry.getValue().asText("")));
            return result;
        } catch (Exception exception) {
            throw new IllegalStateException("Stored SKU specs are invalid JSON.", exception);
        }
    }

    private void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException("Expected one row while writing " + operation);
        }
    }
}
