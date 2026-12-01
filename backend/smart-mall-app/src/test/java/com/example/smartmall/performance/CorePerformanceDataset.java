// 声明 com.example.smartmall.performance 包，归属本机性能与资源边界测试。
package com.example.smartmall.performance;

// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 IntStream，用于集合、空值包装或通用工具。
import java.util.stream.IntStream;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;

/** The same deterministic synthetic facts for JDBC and actual HTTP baseline runs. */
// 构造性能基线所需的合成商品、用户、订单等数据，供本机集成测试使用。
final class CorePerformanceDataset {
    // 定义 PRODUCTS 常量，供当前实现统一引用；具体取值见初始化表达式。
    static final int PRODUCTS = 10_000;
    // 定义 SKUS_PER_PRODUCT 常量，供当前实现统一引用；具体取值见初始化表达式。
    static final int SKUS_PER_PRODUCT = 3;
    // 定义 ORDERS 常量，供当前实现统一引用；具体取值见初始化表达式。
    static final int ORDERS = 1_000;
    // 定义 OWNER 常量，供当前实现统一引用；具体取值见初始化表达式。
    static final long OWNER = 910_001L;
    // 定义 CATEGORY 常量，供当前实现统一引用；具体取值见初始化表达式。
    static final long CATEGORY = 910_002L;
    // 定义 WAREHOUSE 常量，供当前实现统一引用；具体取值见初始化表达式。
    static final long WAREHOUSE = 910_003L;
    // 定义 ATTRIBUTE 常量，供当前实现统一引用；具体取值见初始化表达式。
    static final long ATTRIBUTE = 910_004L;
    // 定义 CART 常量，供当前实现统一引用；具体取值见初始化表达式。
    static final long CART = 6_000_000L;

    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private CorePerformanceDataset() { }

    // 向测试数据库写入本机基线所需的合成数据，具体内容见各条写入语句。
    static void seed(JdbcTemplate jdbc) {
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, 'perf_synthetic', 'unused', 'Synthetic', 'ACTIVE')", OWNER);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO mall_category (id, category_code, name, level, path, status) VALUES (?, 'PERF_SYNTHETIC', 'Synthetic', 1, '/', 'ENABLED')", CATEGORY);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO mall_attribute (id, attribute_code, name, value_type, status) VALUES (?, 'PERF_SPEC', 'Synthetic spec', 'TEXT', 'ENABLED')", ATTRIBUTE);
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO mall_warehouse (id, warehouse_code, name, status) VALUES (?, 'PERF_WAREHOUSE', 'Synthetic', 'ENABLED')", WAREHOUSE);
        // 计算ids（var）：`IntStream.range(0, PRODUCTS).boxed().toList()`。
        var ids = IntStream.range(0, PRODUCTS).boxed().toList();
        // 通过 `jdbc.batchUpdate("""` 完成当前依赖调用或数据转换。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：mall_product。
        // INSERT：写入测试或初始化所需的记录，详细表达式见字符串。
        jdbc.batchUpdate("""
                INSERT INTO mall_product (id, product_no, category_id, title, selling_points, status, created_by, updated_by)
                VALUES (?, ?, ?, ?, JSON_ARRAY('synthetic'), 'ON_SALE', ?, ?)
                """, ids, 500, (ps, i) -> {
                    // 通过 `ps.setLong(1, 1_000_000L + i); ps.setString(2, "PERF-P-" + i); ps.setLong(3, CATEGORY)` 完成当前依赖调用或数据转换。
                    ps.setLong(1, 1_000_000L + i); ps.setString(2, "PERF-P-" + i); ps.setLong(3, CATEGORY);
                    // 通过 `ps.setString(4, "Synthetic product " + i); ps.setLong(5, OWNER); ps.setLong(6, OWNER)` 完成当前依赖调用或数据转换。
                    ps.setString(4, "Synthetic product " + i); ps.setLong(5, OWNER); ps.setLong(6, OWNER);
                });
        // 计算skuIds（var）：`IntStream.range(0, PRODUCTS * SKUS_PER_PRODUCT).boxed().toList()`。
        var skuIds = IntStream.range(0, PRODUCTS * SKUS_PER_PRODUCT).boxed().toList();
        // 通过 `jdbc.batchUpdate("""` 完成当前依赖调用或数据转换。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：mall_sku。
        // INSERT：写入测试或初始化所需的记录，详细表达式见字符串。
        jdbc.batchUpdate("""
                INSERT INTO mall_sku (id, product_id, sku_code, spec_json, spec_hash, sale_price, status, sort_order)
                VALUES (?, ?, ?, JSON_OBJECT('spec', ?), UNHEX(SHA2(?, 256)), ?, 'ENABLED', ?)
                """, skuIds, 500, (ps, i) -> {
                    // 通过 `ps.setLong(1, 2_000_000L + i); ps.setLong(2, 1_000_000L + i / SKUS_PER_PRODUCT)` 完成当前依赖调用或数据转换。
                    ps.setLong(1, 2_000_000L + i); ps.setLong(2, 1_000_000L + i / SKUS_PER_PRODUCT);
                    // 通过 `ps.setString(3, "PERF-S-" + i); ps.setString(4, "Variant " + i % SKUS_PER_PRODUCT)` 完成当前依赖调用或数据转换。
                    ps.setString(3, "PERF-S-" + i); ps.setString(4, "Variant " + i % SKUS_PER_PRODUCT);
                    // 通过 `ps.setString(5, "synthetic-hash-" + i); ps.setInt(6, 100 + i % SKUS_PER_PRODUCT); ps.setInt(7, i % SKUS_PER_PRODUCT)` 完成当前依赖调用或数据转换。
                    ps.setString(5, "synthetic-hash-" + i); ps.setInt(6, 100 + i % SKUS_PER_PRODUCT); ps.setInt(7, i % SKUS_PER_PRODUCT);
                });
        // 通过 `jdbc.batchUpdate("INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty) VALUES (?, ?, ?, 100, 0)",` 完成当前依赖调用或数据转换。
        jdbc.batchUpdate("INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty) VALUES (?, ?, ?, 100, 0)",
                // 通过 `skuIds, 500, (ps, i) -> { ps.setLong(1, 3_000_000L + i); ps.setLong(2, WAREHOUSE); ps.setLong(3, 2_000_000L + i); })` 完成当前依赖调用或数据转换。
                skuIds, 500, (ps, i) -> { ps.setLong(1, 3_000_000L + i); ps.setLong(2, WAREHOUSE); ps.setLong(3, 2_000_000L + i); });
        // 通过 `jdbc.batchUpdate("INSERT INTO mall_sku_spec (sku_id, attribute_id, value_text) VALUES (?, ?, 'Synthetic')",` 完成当前依赖调用或数据转换。
        jdbc.batchUpdate("INSERT INTO mall_sku_spec (sku_id, attribute_id, value_text) VALUES (?, ?, 'Synthetic')",
                // 通过 `skuIds, 500, (ps, i) -> { ps.setLong(1, 2_000_000L + i); ps.setLong(2, ATTRIBUTE); })` 完成当前依赖调用或数据转换。
                skuIds, 500, (ps, i) -> { ps.setLong(1, 2_000_000L + i); ps.setLong(2, ATTRIBUTE); });
        // 通过 `jdbc.batchUpdate("""` 完成当前依赖调用或数据转换。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：sys_file_object。
        // INSERT：写入测试或初始化所需的记录，详细表达式见字符串。
        jdbc.batchUpdate("""
                INSERT INTO sys_file_object (id, bucket, object_key, original_name, content_type, size_bytes, sha256, biz_type, status, created_by)
                VALUES (?, 'perf-synthetic', ?, 'synthetic.png', 'image/png', 1, UNHEX(SHA2('synthetic', 256)), 'PRODUCT_MEDIA', 'ACTIVE', ?)
                """, ids, 500, (ps, i) -> { ps.setLong(1, 4_000_000L + i); ps.setString(2, "perf/" + i + ".png"); ps.setLong(3, OWNER); });
        // 通过 `jdbc.batchUpdate("INSERT INTO mall_product_media (id, product_id, file_id, media_type, is_main) VALUES (?, ?, ?, 'IMAGE', 1)",` 完成当前依赖调用或数据转换。
        jdbc.batchUpdate("INSERT INTO mall_product_media (id, product_id, file_id, media_type, is_main) VALUES (?, ?, ?, 'IMAGE', 1)",
                // 通过 `ids, 500, (ps, i) -> { ps.setLong(1, 5_000_000L + i); ps.setLong(2, 1_000_000L + i); ps.setLong(3, 4_000_000L + i); })` 完成当前依赖调用或数据转换。
                ids, 500, (ps, i) -> { ps.setLong(1, 5_000_000L + i); ps.setLong(2, 1_000_000L + i); ps.setLong(3, 4_000_000L + i); });
        // 执行当前测试或初始化所需的数据库写入，参数值通过模板绑定。
        jdbc.update("INSERT INTO mall_cart (id, user_id, status) VALUES (?, ?, 'ACTIVE')", CART, OWNER);
        // 通过 `jdbc.batchUpdate("INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected) VALUES (?, ?, ?, 1, 1)",` 完成当前依赖调用或数据转换。
        jdbc.batchUpdate("INSERT INTO mall_cart_item (id, cart_id, sku_id, quantity, selected) VALUES (?, ?, ?, 1, 1)",
                // 通过 `ids.subList(0, 100), 100, (ps, i) -> { ps.setLong(1, 6_100_000L + i); ps.setLong(2, CART); ps.setLong(3, 2_000_000L + i); })` 完成当前依赖调用或数据转换。
                ids.subList(0, 100), 100, (ps, i) -> { ps.setLong(1, 6_100_000L + i); ps.setLong(2, CART); ps.setLong(3, 2_000_000L + i); });
        // 计算orderIds（var）：`IntStream.range(0, ORDERS).boxed().toList()`。
        var orderIds = IntStream.range(0, ORDERS).boxed().toList();
        // 通过 `jdbc.batchUpdate("""` 完成当前依赖调用或数据转换。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：mall_order。
        // INSERT：写入测试或初始化所需的记录，详细表达式见字符串。
        jdbc.batchUpdate("""
                INSERT INTO mall_order (id, order_no, user_id, status, subtotal, payable_amount, idempotency_key, request_hash, preview_token_hash)
                VALUES (?, ?, ?, 'PENDING_PAYMENT', 300, 300, ?, UNHEX(SHA2('synthetic', 256)), UNHEX(SHA2('synthetic-preview', 256)))
                """, orderIds, 500, (ps, i) -> {
                    // 通过 `ps.setLong(1, 7_000_000L + i); ps.setString(2, "PERF-O-" + i); ps.setLong(3, OWNER); ps.setString(4, "perf-order-" + i)` 完成当前依赖调用或数据转换。
                    ps.setLong(1, 7_000_000L + i); ps.setString(2, "PERF-O-" + i); ps.setLong(3, OWNER); ps.setString(4, "perf-order-" + i);
                });
        // 通过 `jdbc.batchUpdate("""` 完成当前依赖调用或数据转换。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：mall_order_item。
        // INSERT：写入测试或初始化所需的记录，详细表达式见字符串。
        jdbc.batchUpdate("""
                INSERT INTO mall_order_item (id, order_id, product_id, sku_id, product_no_snapshot, sku_code_snapshot,
                  title_snapshot, spec_snapshot, image_object_key_snapshot, unit_price, quantity, line_amount)
                VALUES (?, ?, ?, ?, ?, ?, 'Synthetic order item', JSON_OBJECT('spec', 'synthetic'), ?, 100, 1, 100)
                """, IntStream.range(0, ORDERS * 3).boxed().toList(), 500, (ps, i) -> {
                    // 计算product（int）：`i % PRODUCTS`。
                    int product = i % PRODUCTS;
                    // 通过 `ps.setLong(1, 8_000_000L + i); ps.setLong(2, 7_000_000L + i / 3)` 完成当前依赖调用或数据转换。
                    ps.setLong(1, 8_000_000L + i); ps.setLong(2, 7_000_000L + i / 3);
                    // 通过 `ps.setLong(3, 1_000_000L + product); ps.setLong(4, 2_000_000L + product * SKUS_PER_PRODUCT)` 完成当前依赖调用或数据转换。
                    ps.setLong(3, 1_000_000L + product); ps.setLong(4, 2_000_000L + product * SKUS_PER_PRODUCT);
                    // 通过 `ps.setString(5, "PERF-P-" + product); ps.setString(6, "PERF-S-" + product * SKUS_PER_PRODUCT)` 完成当前依赖调用或数据转换。
                    ps.setString(5, "PERF-P-" + product); ps.setString(6, "PERF-S-" + product * SKUS_PER_PRODUCT);
                    // 通过 `ps.setString(7, "perf/" + product + ".png")` 完成当前依赖调用或数据转换。
                    ps.setString(7, "perf/" + product + ".png");
                });
        // 逐个处理 `List.of("sys_user", "mall_category", "mall_attribute", "mall_warehouse", "mall_product", "mall_sku", "mall_sk…` 中的 表名。
        for (String table : List.of("sys_user", "mall_category", "mall_attribute", "mall_warehouse", "mall_product",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "mall_sku", "mall_sku_spec", "mall_inventory", "mall_product_media", "sys_file_object",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "mall_cart", "mall_cart_item", "mall_order", "mall_order_item")) {
            // 通过 `jdbc.execute("ANALYZE TABLE " + table)` 完成当前依赖调用或数据转换。
            jdbc.execute("ANALYZE TABLE " + table);
        }
    }

}
