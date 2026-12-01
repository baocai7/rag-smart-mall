// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入属性持久化访问端口。
import com.example.smartmall.catalog.domain.AttributeRepository;
// 引入管理端属性的编码、名称、类型、单位与选项定义。
import com.example.smartmall.catalog.domain.ManagedAttribute;
// 引入有序列表。
import java.util.List;
// 引入显式表达可能不存在的结果。
import java.util.Optional;
// 引入参数化 JDBC 查询和写入。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 读写属性定义，支持管理端列表、按 ID 回查与属性编码唯一性检查。
public class JdbcAttributeRepository implements AttributeRepository {

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;

    // 注入属性处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcAttributeRepository(JdbcTemplate jdbcTemplate) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口约定的目录操作。
    @Override
    // 读取管理端需要的完整目录记录，保留启停与版本等管理信息。
    public List<ManagedAttribute> findAllManaged() {
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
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

    // 实现接口约定的目录操作。
    @Override
    // 按 ID 回查未删除的目录记录。
    public Optional<ManagedAttribute> findManagedById(long id) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<ManagedAttribute> rows = jdbcTemplate.query("""
                SELECT id, attribute_code, name, value_type, unit, option_json, status
                FROM mall_attribute
                WHERE id = ?
                """, (resultSet, rowNumber) -> toManagedAttribute(resultSet), id);
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查业务编码是否与其他有效记录重复。
    public boolean existsCode(String code) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_attribute WHERE attribute_code = ?
                """, Integer.class, code);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 把属性字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    public void insert(long id, String code, String name, String valueType,
            // 数值属性单位。
            String unit, String optionJson) {
        // 按目标标识与版本更新属性数据库记录。
        jdbcTemplate.update("""
                INSERT INTO mall_attribute
                  (id, attribute_code, name, value_type, unit, option_json, status)
                VALUES (?, ?, ?, ?, ?, ?, 'ENABLED')
                """, id, code, name, valueType, unit, optionJson);
    }

    // 将属性结果行转换为管理端属性数据。
    private ManagedAttribute toManagedAttribute(java.sql.ResultSet resultSet)
            // 结果列读取失败时保留 JDBC 的 SQLException，交由调用链处理。
            throws java.sql.SQLException {
        // 返回管理端属性的编码、名称、类型、单位与选项定义。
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
