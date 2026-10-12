package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.ProductProjectionStateRepository;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProductProjectionStateRepository implements ProductProjectionStateRepository {
    private final JdbcTemplate jdbc;

    public JdbcProductProjectionStateRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<State> find(long productId) {
        var rows = jdbc.query("SELECT id, version, status, deleted_at FROM mall_product WHERE id = ?",
                (rs, row) -> new State(rs.getLong("id"), rs.getLong("version"), rs.getString("status"),
                        rs.getTimestamp("deleted_at") != null), productId);
        return rows.stream().findFirst();
    }
}
