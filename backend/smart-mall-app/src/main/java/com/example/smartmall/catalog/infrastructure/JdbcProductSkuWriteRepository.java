package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.ProductSkuWriteRepository;
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuAttributeDefinition;
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuRecord;
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuSpecValue;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProductSkuWriteRepository implements ProductSkuWriteRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcProductSkuWriteRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<SkuRecord> findForUpdate(long productId, long skuId) {
        List<SkuRecord> rows = jdbcTemplate.query("""
                SELECT id, product_id, sku_code, barcode, status, version
                FROM mall_sku
                WHERE id = ? AND product_id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> new SkuRecord(
                resultSet.getLong("id"),
                resultSet.getLong("product_id"),
                resultSet.getString("sku_code"),
                resultSet.getString("barcode"),
                resultSet.getString("status"),
                resultSet.getLong("version")), skuId, productId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public List<SkuAttributeDefinition> findSkuAttributeDefinitions(long categoryId) {
        return jdbcTemplate.query("""
                SELECT a.id, a.value_type, a.option_json,
                       ca.required_flag, ca.sort_order
                FROM mall_category_attribute ca
                JOIN mall_attribute a ON a.id = ca.attribute_id
                WHERE ca.category_id = ? AND ca.sku_flag = 1
                ORDER BY ca.sort_order, a.attribute_code, a.id
                """, (resultSet, rowNumber) -> new SkuAttributeDefinition(
                resultSet.getLong("id"),
                resultSet.getString("value_type"),
                resultSet.getString("option_json"),
                resultSet.getBoolean("required_flag"),
                resultSet.getInt("sort_order")), categoryId);
    }

    @Override
    public boolean existsSkuCode(String skuCode, long excludedId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_sku
                WHERE sku_code = ? AND id <> ?
                """, Integer.class, skuCode, excludedId);
        return count != null && count > 0;
    }

    @Override
    public boolean existsBarcode(String barcode, long excludedId) {
        if (barcode == null) {
            return false;
        }
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_sku
                WHERE barcode = ? AND id <> ?
                """, Integer.class, barcode, excludedId);
        return count != null && count > 0;
    }

    @Override
    public boolean existsSpecHash(long productId, byte[] specHash, long excludedId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_sku
                WHERE product_id = ? AND spec_hash = ? AND id <> ?
                """, Integer.class, productId, specHash, excludedId);
        return count != null && count > 0;
    }

    @Override
    public boolean hasOrderReference(long skuId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order_item WHERE sku_id = ?",
                Integer.class,
                skuId);
        return count != null && count > 0;
    }

    @Override
    public void insert(long id, long productId, String skuCode, String barcode, String specJson,
            byte[] specHash, BigDecimal salePrice, BigDecimal marketPrice, int weightGrams,
            String status, int sortOrder) {
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, barcode, spec_json, spec_hash,
                   sale_price, market_price, weight_grams, status, sort_order, version)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                """, id, productId, skuCode, barcode, specJson, specHash, salePrice,
                marketPrice, weightGrams, status, sortOrder);
    }

    @Override
    public void insertSpecs(long skuId, List<SkuSpecValue> specs) {
        jdbcTemplate.batchUpdate("""
                INSERT INTO mall_sku_spec
                  (sku_id, attribute_id, option_code, value_text, sort_order)
                VALUES (?, ?, ?, ?, ?)
                """, specs, specs.size(), (statement, spec) -> {
            statement.setLong(1, skuId);
            statement.setLong(2, spec.attributeId());
            statement.setString(3, spec.optionCode());
            statement.setString(4, spec.valueText());
            statement.setInt(5, spec.sortOrder());
        });
    }

    @Override
    public boolean update(long id, long productId, String skuCode, String barcode, String specJson,
            byte[] specHash, BigDecimal salePrice, BigDecimal marketPrice, int weightGrams,
            String status, int sortOrder, long expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE mall_sku
                SET sku_code = ?, barcode = ?, spec_json = ?, spec_hash = ?,
                    sale_price = ?, market_price = ?, weight_grams = ?, status = ?,
                    sort_order = ?, version = version + 1
                WHERE id = ? AND product_id = ? AND deleted_at IS NULL AND version = ?
                """, skuCode, barcode, specJson, specHash, salePrice, marketPrice,
                weightGrams, status, sortOrder, id, productId, expectedVersion) == 1;
    }

    @Override
    public void deleteSpecs(long skuId) {
        jdbcTemplate.update("DELETE FROM mall_sku_spec WHERE sku_id = ?", skuId);
    }

    @Override
    public boolean softDelete(long id, long productId, long expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE mall_sku
                SET status = 'DISABLED', deleted_at = CURRENT_TIMESTAMP(3),
                    version = version + 1
                WHERE id = ? AND product_id = ? AND deleted_at IS NULL AND version = ?
                """, id, productId, expectedVersion) == 1;
    }
}
