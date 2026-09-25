package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.AttributeRepository;
import com.example.smartmall.catalog.domain.ManagedAttribute;
import java.util.List;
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
}
