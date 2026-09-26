package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.AttributeRepository;
import com.example.smartmall.catalog.domain.ManagedAttribute;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAttributeRepository implements AttributeRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcAttributeRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<ManagedAttribute> findAllManaged() {
        return jdbcTemplate.query("""
                SELECT id, attribute_code, name, value_type, unit, option_json, status
                FROM mall_attribute
                ORDER BY attribute_code, id
                """, (resultSet, rowNumber) -> new ManagedAttribute(
                resultSet.getLong("id"),
                resultSet.getString("attribute_code"),
                resultSet.getString("name"),
                resultSet.getString("value_type"),
                resultSet.getString("unit"),
                resultSet.getString("option_json"),
                "ENABLED".equals(resultSet.getString("status"))));
    }

    @Override
    public Optional<ManagedAttribute> findManagedById(long id) {
        List<ManagedAttribute> rows = jdbcTemplate.query("""
                SELECT id, attribute_code, name, value_type, unit, option_json, status
                FROM mall_attribute
                WHERE id = ?
                """, (resultSet, rowNumber) -> toManagedAttribute(resultSet), id);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    @Override
    public boolean existsCode(String code) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_attribute WHERE attribute_code = ?
                """, Integer.class, code);
        return count != null && count > 0;
    }

    @Override
    public void insert(long id, String code, String name, String valueType,
            String unit, String optionJson) {
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, unit, option_json, status)
                VALUES (?, ?, ?, ?, ?, ?, 'ENABLED')
                """, id, code, name, valueType, unit, optionJson);
    }

    private ManagedAttribute toManagedAttribute(java.sql.ResultSet resultSet)
            throws java.sql.SQLException {
        return new ManagedAttribute(
                resultSet.getLong("id"),
                resultSet.getString("attribute_code"),
                resultSet.getString("name"),
                resultSet.getString("value_type"),
                resultSet.getString("unit"),
                resultSet.getString("option_json"),
                "ENABLED".equals(resultSet.getString("status")));
    }
}
