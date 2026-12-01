// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductProjectionStateRepository;
// 引入显式表达可能不存在的结果。
import java.util.Optional;
// 引入参数化 JDBC 查询和写入。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 读取商品版本、状态与删除标记，并按 ID 游标扫描和统计商品投影，用于索引重建与发布校验。
public class JdbcProductProjectionStateRepository implements ProductProjectionStateRepository {
    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbc;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcProductProjectionStateRepository(JdbcTemplate jdbc) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbc = jdbc;
    }

    // 实现接口约定的目录操作。
    @Override
    // 按标识读取当前数据，未找到时返回 Optional.empty。
    public Optional<State> find(long productId) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        var rows = jdbc.query("SELECT id, version, status, deleted_at FROM mall_product WHERE id = ?",
                (rs, row) -> new State(rs.getLong("id"), rs.getLong("version"), rs.getString("status"),
                        rs.getTimestamp("deleted_at") != null), productId);
        // 按标识读取当前数据，未找到时返回 Optional.empty。
        return rows.stream().findFirst();
    }
    // 按 ID 递增扫描游标后的商品 ID，包含用于处理删除状态的投影记录。
    @Override public java.util.List<Long> scanAfter(long afterId,int limit){
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbc.query("SELECT id FROM mall_product WHERE id>? ORDER BY id LIMIT ?",(r,n)->r.getLong(1),afterId,limit);
    }
    // 统计商品总量与未删除的上架商品数量。
    @Override public Counts counts(){
        // 返回执行参数化 SQL，并把结果行映射为目录数据。
        return jdbc.query("SELECT COUNT(*) AS products,COALESCE(SUM(status='ON_SALE' AND deleted_at IS NULL),0) AS on_sale FROM mall_product",r->{r.next();return new Counts(r.getLong("products"),r.getLong("on_sale"));});
    }

}
