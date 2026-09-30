package com.example.smartmall.trade.infrastructure;

import com.example.smartmall.trade.domain.CheckoutAddressRevision;
import com.example.smartmall.trade.domain.CheckoutRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCheckoutRepository implements CheckoutRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcCheckoutRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<CheckoutAddressRevision> findOwnedAddressRevision(
            long userId,
            long addressId) {
        List<CheckoutAddressRevision> rows = jdbcTemplate.query("""
                SELECT id, updated_at, receiver_cipher, phone_cipher, phone_hash,
                       province_code, city_code, district_code, detail_cipher
                FROM sys_user_address
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                """, (resultSet, rowNumber) -> new CheckoutAddressRevision(
                resultSet.getLong("id"),
                resultSet.getTimestamp("updated_at").toInstant(),
                resultSet.getBytes("receiver_cipher"),
                resultSet.getBytes("phone_cipher"),
                resultSet.getBytes("phone_hash"),
                resultSet.getString("province_code"),
                resultSet.getString("city_code"),
                resultSet.getString("district_code"),
                resultSet.getBytes("detail_cipher")), addressId, userId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }
}
