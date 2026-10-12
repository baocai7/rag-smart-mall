package com.example.smartmall.catalog.infrastructure;

import com.example.smartmall.catalog.domain.ProductIndexAttributeRepository;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProductIndexAttributeRepository implements ProductIndexAttributeRepository {
    private final JdbcTemplate jdbc;

    public JdbcProductIndexAttributeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Attribute> findEnabled(long productId) {
        return jdbc.query("""
                SELECT a.attribute_code, a.name, a.value_type, a.unit,
                       pa.value_text, pa.value_num, pa.value_bool, pa.option_code
                FROM mall_product_attribute pa
                JOIN mall_attribute a ON a.id = pa.attribute_id AND a.status = 'ENABLED'
                WHERE pa.product_id = ?
                ORDER BY pa.sort_order, a.attribute_code, pa.id
                """, (row, number) -> {
            String value = switch (row.getString("value_type")) {
                case "NUMBER" -> {
                    var numeric = row.getBigDecimal("value_num");
                    String unit = row.getString("unit");
                    yield numeric == null ? "" : numeric.stripTrailingZeros().toPlainString()
                            + (unit == null || unit.isBlank() ? "" : " " + unit);
                }
                case "BOOLEAN" -> row.getBoolean("value_bool") ? "是" : "否";
                case "OPTION" -> {
                    String display = row.getString("value_text");
                    yield display == null || display.isBlank() ? row.getString("option_code") : display;
                }
                default -> row.getString("value_text");
            };
            return new Attribute(row.getString("attribute_code"), row.getString("name"), value);
        }, productId).stream().filter(attribute -> attribute.value() != null && !attribute.value().isBlank()).toList();
    }
}
