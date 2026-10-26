package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.DictionaryDefinition;
import com.example.smartmall.catalog.domain.DictionaryDefinition.DictionaryItem;
import com.example.smartmall.catalog.domain.DictionaryRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcDictionaryRepository implements DictionaryRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcDictionaryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DictionaryDefinition> findEnabledByTypeCode(String typeCode) {
        List<DictionaryTypeRow> types = jdbcTemplate.query("""
                SELECT id, type_code, type_name, description
                FROM sys_dict_type
                WHERE type_code = ? AND enabled = 1
                """, (resultSet, rowNumber) -> new DictionaryTypeRow(
                resultSet.getLong("id"),
                resultSet.getString("type_code"),
                resultSet.getString("type_name"),
                resultSet.getString("description")), typeCode);
        if (types.isEmpty()) {
            return Optional.empty();
        }

        DictionaryTypeRow type = types.getFirst();
        List<DictionaryItem> items = jdbcTemplate.query("""
                SELECT item_code, item_name, sort_order
                FROM sys_dict_item
                WHERE dict_type_id = ? AND enabled = 1
                ORDER BY sort_order, item_code, id
                """, (resultSet, rowNumber) -> new DictionaryItem(
                resultSet.getString("item_code"),
                resultSet.getString("item_name"),
                resultSet.getInt("sort_order")), type.id());
        return Optional.of(new DictionaryDefinition(
                type.typeCode(), type.typeName(), type.description(), items));
    }

    private record DictionaryTypeRow(long id, String typeCode, String typeName, String description) {
    }
}
