// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入属性持久化访问端口。
import com.example.smartmall.catalog.domain.ProductIndexAttributeRepository;
// 引入有序列表。
import java.util.List;
// 引入参数化 JDBC 查询和写入。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 读取商品已启用的属性，并将不同类型的属性值规范成搜索索引使用的文本。
public class JdbcProductIndexAttributeRepository implements ProductIndexAttributeRepository {
    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbc;

    // 注入属性处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcProductIndexAttributeRepository(JdbcTemplate jdbc) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbc = jdbc;
    }

    // 实现接口约定的目录操作。
    @Override
    // 读取启用属性并按值类型格式化为索引文本，过滤空值或空白属性。
    public List<Attribute> findEnabled(long productId) {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbc.query("""
                SELECT a.attribute_code, a.name, a.value_type, a.unit,
                       pa.value_text, pa.value_num, pa.value_bool, pa.option_code
                FROM mall_product_attribute pa
                JOIN mall_attribute a ON a.id = pa.attribute_id AND a.status = 'ENABLED'
                WHERE pa.product_id = ?
                ORDER BY pa.sort_order, a.attribute_code, pa.id
                """, (row, number) -> {
            // 按数据库属性类型分别把数值、布尔、选项或文本格式化成索引文本。
            String value = switch (row.getString("value_type")) {
                // 对数值属性使用对应的规范化、显示或排序规则。
                case "NUMBER" -> {
                    // 设置数据库数值属性值：读取数据库列 value_num（数值属性值）。
                    var numeric = row.getBigDecimal("value_num");
                    // 设置数值属性单位：读取数据库列 unit（数值属性单位）。
                    String unit = row.getString("unit");
                    // 数值为空时返回空文本，否则去掉多余末尾零并拼接属性单位。
                    yield numeric == null ? "" : numeric.stripTrailingZeros().toPlainString()
                            + (unit == null || unit.isBlank() ? "" : " " + unit);
                }
                // 对布尔属性使用对应的规范化、显示或排序规则，读取数据库列 value_bool（布尔属性值）。
                case "BOOLEAN" -> row.getBoolean("value_bool") ? "是" : "否";
                // 对选项属性使用对应的规范化、显示或排序规则。
                case "OPTION" -> {
                    // 设置选项的显示文本：读取数据库列 value_text（属性文本值）。
                    String display = row.getString("value_text");
                    // 选项优先使用已有显示文本，缺失时回退到选项编码。
                    yield display == null || display.isBlank() ? row.getString("option_code") : display;
                }
                // 其他属性类型直接使用存储的文本值。
                default -> row.getString("value_text");
            };
            // 返回索引使用的属性编码、名称与文本值。
            return new Attribute(row.getString("attribute_code"), row.getString("name"), value);
        // 绑定商品 ID，并过滤格式化后为 null 或空白的属性，避免向索引写入无意义值。
        }, productId).stream().filter(attribute -> attribute.value() != null && !attribute.value().isBlank()).toList();
    }
}
