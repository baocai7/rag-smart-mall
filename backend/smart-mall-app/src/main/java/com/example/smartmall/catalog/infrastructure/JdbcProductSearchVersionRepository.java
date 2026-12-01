// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductSearchVersionRepository;
// 引入参数化 JDBC 查询和写入。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;
// 引入事务传播方式。
import org.springframework.transaction.annotation.Propagation;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 必须加入调用方已有事务，确保搜索版本确认与索引任务确认一起提交；没有事务则拒绝执行。
@Transactional(propagation = Propagation.MANDATORY)
// 锁定商品版本后确认搜索已应用版本，拒绝超前版本，并让搜索版本保持单调不回退。
public class JdbcProductSearchVersionRepository implements ProductSearchVersionRepository {
    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbc;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcProductSearchVersionRepository(JdbcTemplate jdbc) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbc = jdbc;
    }

    // 实现接口约定的目录操作。
    @Override
    // 确认搜索索引已应用的版本，拒绝超前确认并保证已确认版本不会回退。
    public boolean acknowledge(long productId, long appliedVersion) {
        // 设置行锁读取的商品当前版本：执行参数化 SQL，并把结果行映射为目录数据。
        var versions = jdbc.query("SELECT version FROM mall_product WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), productId);
        // 商品不存在或确认版本超前于商品版本，拒绝搜索版本确认。
        if (versions.isEmpty() || appliedVersion > versions.getFirst()) { return false; }
        // Updating the projection must not change the business version or updated_at.
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbc.update("""
                UPDATE mall_product SET search_version = GREATEST(search_version, ?), updated_at = updated_at
                WHERE id = ? AND version >= ?
                """, appliedVersion, productId, appliedVersion) == 1;
    }
}
