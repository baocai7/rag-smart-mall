package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.UserAddressRepository;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcUserAddressRepository implements UserAddressRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcUserAddressRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean lockActiveUser(long userId) {
        return !jdbcTemplate.queryForList("""
                SELECT id FROM sys_user
                WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                FOR UPDATE
                """, Long.class, userId).isEmpty();
    }

    @Override
    public boolean canAccessOwnAddresses(long actorId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    @Override
    public boolean hasActiveAddress(long userId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_user_address
                WHERE user_id = ? AND deleted_at IS NULL
                """, Integer.class, userId);
        return count != null && count > 0;
    }

    @Override
    public List<StoredUserAddress> findActiveByOwner(long userId) {
        return jdbcTemplate.query("""
                SELECT id, user_id, receiver_cipher, phone_cipher, phone_hash,
                       province_code, city_code, district_code, detail_cipher,
                       address_label, is_default
                FROM sys_user_address
                WHERE user_id = ? AND deleted_at IS NULL
                ORDER BY is_default DESC, updated_at DESC, id DESC
                """, (resultSet, rowNumber) -> map(resultSet), userId);
    }

    @Override
    public Optional<StoredUserAddress> lockActiveByOwner(long userId, long addressId) {
        List<StoredUserAddress> rows = jdbcTemplate.query("""
                SELECT id, user_id, receiver_cipher, phone_cipher, phone_hash,
                       province_code, city_code, district_code, detail_cipher,
                       address_label, is_default
                FROM sys_user_address
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> map(resultSet), addressId, userId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public void clearDefault(long userId) {
        jdbcTemplate.update("""
                UPDATE sys_user_address SET is_default = 0
                WHERE user_id = ? AND is_default = 1 AND deleted_at IS NULL
                """, userId);
    }

    @Override
    public void create(StoredUserAddress address) {
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO sys_user_address
                  (id, user_id, receiver_cipher, phone_cipher, phone_hash,
                   province_code, city_code, district_code, detail_cipher,
                   address_label, is_default)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, address.id(), address.userId(), address.receiverCipher(),
                address.phoneCipher(), address.phoneHash(), address.provinceCode(),
                address.cityCode(), address.districtCode(), address.detailCipher(),
                address.addressLabel(), address.defaultAddress() ? 1 : 0), "address");
    }

    @Override
    public void update(
            long userId,
            long addressId,
            byte[] receiverCipher,
            byte[] phoneCipher,
            byte[] phoneHash,
            String provinceCode,
            String cityCode,
            String districtCode,
            byte[] detailCipher,
            String addressLabel) {
        requireSingleRow(jdbcTemplate.update("""
                UPDATE sys_user_address
                SET receiver_cipher = ?, phone_cipher = ?, phone_hash = ?,
                    province_code = ?, city_code = ?, district_code = ?,
                    detail_cipher = ?, address_label = ?
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                """, receiverCipher, phoneCipher, phoneHash, provinceCode, cityCode,
                districtCode, detailCipher, addressLabel, addressId, userId), "address");
    }

    @Override
    public void makeDefault(long userId, long addressId) {
        requireSingleRow(jdbcTemplate.update("""
                UPDATE sys_user_address SET is_default = 1
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                """, addressId, userId), "default address");
    }

    @Override
    public void softDelete(long userId, long addressId) {
        requireSingleRow(jdbcTemplate.update("""
                UPDATE sys_user_address
                SET is_default = 0, deleted_at = CURRENT_TIMESTAMP(3)
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                """, addressId, userId), "deleted address");
    }

    @Override
    public OptionalLong findReplacementDefault(long userId, long excludedAddressId) {
        List<Long> rows = jdbcTemplate.queryForList("""
                SELECT id FROM sys_user_address
                WHERE user_id = ? AND id <> ? AND deleted_at IS NULL
                ORDER BY updated_at DESC, id DESC
                LIMIT 1
                """, Long.class, userId, excludedAddressId);
        return rows.isEmpty() ? OptionalLong.empty() : OptionalLong.of(rows.getFirst());
    }

    private StoredUserAddress map(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new StoredUserAddress(
                resultSet.getLong("id"),
                resultSet.getLong("user_id"),
                resultSet.getBytes("receiver_cipher"),
                resultSet.getBytes("phone_cipher"),
                resultSet.getBytes("phone_hash"),
                resultSet.getString("province_code"),
                resultSet.getString("city_code"),
                resultSet.getString("district_code"),
                resultSet.getBytes("detail_cipher"),
                resultSet.getString("address_label"),
                resultSet.getBoolean("is_default"));
    }

    private void requireSingleRow(int affectedRows, String operation) {
        if (affectedRows != 1) {
            throw new IllegalStateException("Expected one row while writing " + operation);
        }
    }
}
