package com.example.smartmall.performance;

import java.util.List;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.JdbcTemplate;

/** The same deterministic synthetic facts for JDBC and actual HTTP baseline runs. */
final class CorePerformanceDataset {
    static final int PRODUCTS = 10_000;
    static final int SKUS_PER_PRODUCT = 3;
    static final int ORDERS = 1_000;
    static final long OWNER = 910_001L;
    static final long CATEGORY = 910_002L;
    static final long WAREHOUSE = 910_003L;
    static final long ATTRIBUTE = 910_004L;
    static final long CART = 6_000_000L;

    private CorePerformanceDataset() { }

    static void seed(JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, 'perf_synthetic', 'unused', 'Synthetic', 'ACTIVE')", OWNER);
        jdbc.update("INSERT INTO mall_category (id, category_code, name, level, path, status) VALUES (?, 'PERF_SYNTHETIC', 'Synthetic', 1, '/', 'ENABLED')", CATEGORY);
        jdbc.update("INSERT INTO mall_attribute (id, attribute_code, name, value_type, status) VALUES (?, 'PERF_SPEC', 'Synthetic spec', 'TEXT', 'ENABLED')", ATTRIBUTE);
        jdbc.update("INSERT INTO mall_warehouse (id, warehouse_code, name, status) VALUES (?, 'PERF_WAREHOUSE', 'Synthetic', 'ENABLED')", WAREHOUSE);
        var ids = IntStream.range(0, PRODUCTS).boxed().toList();
        jdbc.batchUpdate("""
                INSERT INTO mall_product (id, product_no, category_id, title, selling_points, status, created_by, updated_by)
                VALUES (?, ?, ?, ?, JSON_ARRAY('synthetic'), 'ON_SALE', ?, ?)
                """, ids, 500, (ps, i) -> {
                    ps.setLong(1, 1_000_000L + i); ps.setString(2, "PERF-P-" + i); ps.setLong(3, CATEGORY);
                    ps.setString(4, "Synthetic product " + i); ps.setLong(5, OWNER); ps.setLong(6, OWNER);
                });
        var skuIds = IntStream.range(0, PRODUCTS * SKUS_PER_PRODUCT).boxed().toList();
        jdbc.batchUpdate("""
                INSERT INTO mall_sku (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES (?, ?, ?, JSON_OBJECT('spec', ?), UNHEX(SHA2(?, 256)), ?, 'ENABLED', ?)
                """, skuIds, 500, (ps, i) -> {
                    ps.setLong(1, 2_000_000L + i); ps.setLong(2, 1_000_000L + i / SKUS_PER_PRODUCT);
                    ps.setString(3, "PERF-S-" + i); ps.setString(4, "Variant " + i % SKUS_PER_PRODUCT);
                    ps.setString(5, "synthetic-hash-" + i); ps.setInt(6, 100 + i % SKUS_PER_PRODUCT); ps.setInt(7, i % SKUS_PER_PRODUCT);
                });
        jdbc.batchUpdate("INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty) VALUES (?, ?, ?, 100, 0)",
                skuIds, 500, (ps, i) -> { ps.setLong(1, 3_000_000L + i); ps.setLong(2, WAREHOUSE); ps.setLong(3, 2_000_000L + i); });
        jdbc.batchUpdate("INSERT INTO mall_sku_spec (sku_id, attribute_id, value_text) VALUES (?, ?, 'Synthetic')",
                skuIds, 500, (ps, i) -> { ps.setLong(1, 2_000_000L + i); ps.setLong(2, ATTRIBUTE); });
        jdbc.batchUpdate("""
                INSERT INTO sys_file_object (id, bucket, object_key, original_name, content_type, size_bytes, sha256, biz_type, status, created_by)
                VALUES (?, 'perf-synthetic', ?, 'synthetic.png', 'image/png', 1, UNHEX(SHA2('synthetic', 256)), 'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, ids, 500, (ps, i) -> { ps.setLong(1, 4_000_000L + i); ps.setString(2, "perf/" + i + ".png"); ps.setLong(3, OWNER); });
        jdbc.batchUpdate("INSERT INTO mall_product_media (id, product_id, file_id, media_type, is_main) VALUES (?, ?, ?, 'IMAGE', 1)",
                ids, 500, (ps, i) -> { ps.setLong(1, 5_000_000L + i); ps.setLong(2, 1_000_000L + i); ps.setLong(3, 4_000_000L + i); });
        jdbc.update("INSERT INTO mall_cart (id, user_id, status) VALUES (?, ?, 'ACTIVE')", CART, OWNER);
        jdbc.batchUpdate("INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected) VALUES (?, ?, ?, 1, 1)",
                ids.subList(0, 100), 100, (ps, i) -> { ps.setLong(1, 6_100_000L + i); ps.setLong(2, CART); ps.setLong(3, 2_000_000L + i); });
        var orderIds = IntStream.range(0, ORDERS).boxed().toList();
        jdbc.batchUpdate("""
                INSERT INTO mall_order (id, order_no, user_id, status, subtotal, payable_amount, idempotency_key, request_hash, preview_token_hash)
                VALUES (?, ?, ?, 'PENDING_PAYMENT', 300, 300, ?, UNHEX(SHA2('synthetic', 256)), UNHEX(SHA2('synthetic-preview', 256)))
                """, orderIds, 500, (ps, i) -> {
                    ps.setLong(1, 7_000_000L + i); ps.setString(2, "PERF-O-" + i); ps.setLong(3, OWNER); ps.setString(4, "perf-order-" + i);
                });
        jdbc.batchUpdate("""
                INSERT INTO mall_order_item (id, order_id, product_id, sku_id, product_no_snapshot, sku_code_snapshot,
                  title_snapshot, spec_snapshot, image_object_key_snapshot, unit_price, quantity, line_amount)
                VALUES (?, ?, ?, ?, ?, ?, 'Synthetic order item', JSON_OBJECT('spec', 'synthetic'), ?, 100, 1, 100)
                """, IntStream.range(0, ORDERS * 3).boxed().toList(), 500, (ps, i) -> {
                    int product = i % PRODUCTS;
                    ps.setLong(1, 8_000_000L + i); ps.setLong(2, 7_000_000L + i / 3);
                    ps.setLong(3, 1_000_000L + product); ps.setLong(4, 2_000_000L + product * SKUS_PER_PRODUCT);
                    ps.setString(5, "PERF-P-" + product); ps.setString(6, "PERF-S-" + product * SKUS_PER_PRODUCT);
                    ps.setString(7, "perf/" + product + ".png");
                });
        for (String table : List.of("sys_user", "mall_category", "mall_attribute", "mall_warehouse", "mall_product",
                "mall_sku", "mall_sku_spec", "mall_inventory", "mall_product_media", "sys_file_object",
                "mall_cart", "mall_cart_item", "mall_order", "mall_order_item")) {
            jdbc.execute("ANALYZE TABLE " + table);
        }
    }

}
