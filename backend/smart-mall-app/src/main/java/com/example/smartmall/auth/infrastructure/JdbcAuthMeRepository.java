package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.AuthMeRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAuthMeRepository implements AuthMeRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcAuthMeRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean canReadCatalog(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='catalog:read'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public Optional<AuthMeRecord> findActiveMe(long actorId) {
        List<AuthMeRecord> rows = jdbcTemplate.query("""
                SELECT id, username
                FROM sys_user
                WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                """, (resultSet, rowNumber) -> new AuthMeRecord(
                resultSet.getLong("id"),
                resultSet.getString("username")), actorId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }
}
