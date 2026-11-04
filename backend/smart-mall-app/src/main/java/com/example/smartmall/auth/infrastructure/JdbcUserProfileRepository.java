package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.UserProfileRepository;
import com.example.smartmall.auth.domain.UserProfileRepository.StoredUserProfile;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcUserProfileRepository implements UserProfileRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcUserProfileRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean canAccessOwnProfile(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public Optional<StoredUserProfile> findActiveById(long userId) {
        List<StoredUserProfile> rows = jdbcTemplate.query("""
                SELECT id, username, mobile_cipher, nickname, status, version
                FROM sys_user
                WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                """, (resultSet, rowNumber) -> new StoredUserProfile(
                resultSet.getLong("id"),
                resultSet.getString("username"),
                resultSet.getBytes("mobile_cipher"),
                resultSet.getString("nickname"),
                resultSet.getString("status"),
                resultSet.getLong("version")), userId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public boolean updateNickname(long userId, String nickname, long expectedVersion) {
        return jdbcTemplate.update("""
                UPDATE sys_user
                SET nickname = ?, version = version + 1
                WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL AND version = ?
                """, nickname, userId, expectedVersion) == 1;
    }
}
