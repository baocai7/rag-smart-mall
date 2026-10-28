package com.example.smartmall.search.infrastructure;

import com.example.smartmall.search.domain.ProductIndexDiagnosticRepository;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class JdbcProductIndexDiagnosticRepository implements ProductIndexDiagnosticRepository {
    private final JdbcTemplate jdbc;

    public JdbcProductIndexDiagnosticRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public boolean mayRead(long actor) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                    AND r.role_code IN ('PRODUCT_OPERATOR','PLATFORM_ADMIN'))
                AND (SELECT COUNT(DISTINCT p.permission_code) FROM sys_user_role ur
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id
                  WHERE ur.user_id=? AND p.permission_code IN ('catalog:manage','index-job:manage'))=2
                """, Boolean.class, actor, actor));
    }

    @Override
    public Optional<ProductState> product(long productId) {
        return jdbc.query("SELECT id,version,search_version,status,deleted_at FROM mall_product WHERE id=?",
                (r,n) -> new ProductState(r.getLong(1),r.getLong(2),r.getLong(3),r.getString(4),
                        r.getTimestamp(5)!=null), productId).stream().findFirst();
    }

    @Override
    public LocalDateTime lastIncrementalSuccessAt(long productId) {
        // The existing (product_id,status) index restricts this aggregate to one product's history.
        // Rebuild publication has a different history and is deliberately not called a sync timestamp here.
        Timestamp value = jdbc.queryForObject("""
                SELECT MAX(finished_at) FROM ops_index_job
                WHERE product_id=? AND status='SUCCEEDED' AND job_type IN ('PRODUCT_UPSERT','PRODUCT_DELETE')
                """, Timestamp.class, productId);
        return value == null ? null : value.toLocalDateTime();
    }
}
