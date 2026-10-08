package com.example.smartmall.mcp.infrastructure;

import com.example.smartmall.mcp.domain.DeliveryEstimateRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDeliveryEstimateRepository implements DeliveryEstimateRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcDeliveryEstimateRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean hasAvailableSkuInRegion(String regionCode, long skuId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_sku s
                JOIN mall_product p ON p.id = s.product_id
                JOIN mall_inventory i ON i.sku_id = s.id
                JOIN mall_warehouse w ON w.id = i.warehouse_id
                WHERE s.id = ?
                  AND s.status = 'ENABLED'
                  AND s.deleted_at IS NULL
                  AND p.status = 'ON_SALE'
                  AND p.deleted_at IS NULL
                  AND w.region_code = ?
                  AND w.status = 'ENABLED'
                  AND i.available_qty > 0
                """, Integer.class, skuId, regionCode);
        return count != null && count > 0;
    }
}
