package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.ProductSearchVersionRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class JdbcProductSearchVersionRepository implements ProductSearchVersionRepository {
    private final JdbcTemplate jdbc;

    public JdbcProductSearchVersionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean acknowledge(long productId, long appliedVersion) {
        var versions = jdbc.query("SELECT version FROM mall_product WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), productId);
        if (versions.isEmpty() || appliedVersion > versions.getFirst()) { return false; }
        // Updating the projection must not change the business version or updated_at.
        return jdbc.update("""
                UPDATE mall_product SET search_version = GREATEST(search_version, ?), updated_at = updated_at
                WHERE id = ? AND version >= ?
                """, appliedVersion, productId, appliedVersion) == 1;
    }
}
