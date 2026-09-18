-- Read-only checks to run before V3/V4 or any uniqueness/index migration.
-- Gate queries (duplicate, missing hash, and exchange rollback checks) should
-- return zero rows/counts; inventory queries are expected to return metadata.

-- Confirm the target server and schema.
SELECT VERSION() AS mysql_version, DATABASE() AS database_name;

-- Existing schema objects and constraints.
SELECT TABLE_NAME
FROM information_schema.TABLES
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME IN ('mall_search_log', 'mall_after_sale', 'mall_order',
                     'mall_cart', 'mall_cart_item', 'sys_user_address');

SELECT TABLE_NAME, CONSTRAINT_NAME, CHECK_CLAUSE
FROM information_schema.CHECK_CONSTRAINTS
WHERE CONSTRAINT_SCHEMA = DATABASE()
  AND CONSTRAINT_NAME IN ('ck_mall_after_sale_type');

-- The canonical schema already protects these invariants with generated guards.
SELECT TABLE_NAME, INDEX_NAME, COLUMN_NAME, ORDINAL_POSITION
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = DATABASE()
  AND INDEX_NAME IN ('uk_sys_user_address_default', 'uk_mall_cart_active_user',
                     'uk_mall_cart_item_sku', 'uk_mall_order_user_idempotency')
ORDER BY TABLE_NAME, INDEX_NAME, ORDINAL_POSITION;

-- DB-09 data safety checks.
SELECT user_id, idempotency_key, COUNT(*) AS duplicate_count
FROM mall_order
GROUP BY user_id, idempotency_key
HAVING COUNT(*) > 1;

SELECT COUNT(*) AS missing_request_hash
FROM mall_order
WHERE request_hash IS NULL;

-- DB-02 rollback gate: must be zero before removing EXCHANGE.
SELECT COUNT(*) AS exchange_rows
FROM mall_after_sale
WHERE type = 'EXCHANGE';

-- Conditional DB-12 decision input. Capture the actual plan before adding an index.
EXPLAIN
SELECT s.id, s.product_id, s.sale_price, s.status
FROM mall_sku s
WHERE s.status = 'ENABLED'
ORDER BY s.sale_price, s.id
LIMIT 20;
