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
    @Override public java.util.List<Long> scanAfter(long afterId,int limit){
        return jdbc.query("SELECT id FROM mall_product WHERE id>? ORDER BY id LIMIT ?",(r,n)->r.getLong(1),afterId,limit);
    }
    @Override public Counts counts(){
        return jdbc.query("SELECT COUNT(*) AS products,COALESCE(SUM(status='ON_SALE' AND deleted_at IS NULL),0) AS on_sale FROM mall_product",r->{r.next();return new Counts(r.getLong("products"),r.getLong("on_sale"));});
    }

}
