// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入字典类型及条目数据。
import com.example.smartmall.catalog.domain.DictionaryDefinition;
// 引入字典条目编码、显示名称及排序值。
import com.example.smartmall.catalog.domain.DictionaryDefinition.DictionaryItem;
// 引入字典持久化访问端口。
import com.example.smartmall.catalog.domain.DictionaryRepository;
// 引入有序列表。
import java.util.List;
// 引入显式表达可能不存在的结果。
import java.util.Optional;
// 引入参数化 JDBC 查询和写入。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 读取启用的字典类型及其启用条目，按排序值、条目编码和 ID 组装稳定的条目顺序。
public class JdbcDictionaryRepository implements DictionaryRepository {

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;

    // 注入字典处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcDictionaryRepository(JdbcTemplate jdbcTemplate) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口约定的目录操作。
    @Override
    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true)
    // 按类型编码读取启用字典类型和启用条目。
    public Optional<DictionaryDefinition> findEnabledByTypeCode(String typeCode) {
        // 设置数据库中的字典类型行：执行参数化 SQL，并把结果行映射为目录数据。
        List<DictionaryTypeRow> types = jdbcTemplate.query("""
                SELECT id, type_code, type_name, description
                FROM sys_dict_type
                WHERE type_code = ? AND enabled = 1
                """, (resultSet, rowNumber) -> new DictionaryTypeRow(
                resultSet.getLong("id"),
                resultSet.getString("type_code"),
                resultSet.getString("type_name"),
                resultSet.getString("description")), typeCode);
        // 没有找到启用的字典类型，返回空结果。
        if (types.isEmpty()) {
            // 返回未找到可用数据的空 Optional。
            return Optional.empty();
        }

        // 设置媒体或属性类型：取得已经完成数量校验的首条结果。
        DictionaryTypeRow type = types.getFirst();
        // 设置当前页数据：执行参数化 SQL，并把结果行映射为目录数据。
        List<DictionaryItem> items = jdbcTemplate.query("""
                SELECT item_code, item_name, sort_order
                FROM sys_dict_item
                WHERE dict_type_id = ? AND enabled = 1
                ORDER BY sort_order, item_code, id
                """, (resultSet, rowNumber) -> new DictionaryItem(
                resultSet.getString("item_code"),
                resultSet.getString("item_name"),
                resultSet.getInt("sort_order")), type.id());
        // 按类型编码读取启用字典类型和启用条目。
        return Optional.of(new DictionaryDefinition(
                type.typeCode(), type.typeName(), type.description(), items));
    }

    // 定义字典类型的 ID、编码、名称与描述。
    private record DictionaryTypeRow(long id, String typeCode, String typeName, String description) {
    }
}
