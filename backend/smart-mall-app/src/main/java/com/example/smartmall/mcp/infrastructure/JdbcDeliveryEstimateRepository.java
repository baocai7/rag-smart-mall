// 声明 com.example.smartmall.mcp.infrastructure 包，归属基础设施层，实现数据库等外部适配。
package com.example.smartmall.mcp.infrastructure;

// 引入 DeliveryEstimateRepository，用于项目内模块类型。
import com.example.smartmall.mcp.domain.DeliveryEstimateRepository;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Repository;

// 将当前数据访问适配器注册为 Spring 组件。
@Repository
// 联查商品、SKU、库存和仓库，判断指定地区是否存在可销售的正数库存。
public class JdbcDeliveryEstimateRepository implements DeliveryEstimateRepository {

    // 保存数据库查询模板（JdbcTemplate）；由构造器或依赖注入提供。
    private final JdbcTemplate jdbcTemplate;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public JdbcDeliveryEstimateRepository(JdbcTemplate jdbcTemplate) {
        // 保存数据库查询模板，供当前对象后续方法使用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 判断指定地区是否存在启用 SKU、在售商品、启用仓库及大于零的可用库存。
    public boolean hasAvailableSkuInRegion(String regionCode, long skuId) {
        // 执行数据库单值查询，把结果保存到数量。
        // 下方 SQL 作为字符串交给数据库执行；注释放在字符串外，保持查询内容及占位符不变。
        // 该语句涉及的数据表：mall_sku、mall_product、mall_inventory、mall_warehouse。
        // SELECT：选择需要返回的列或聚合结果，详细表达式见字符串。
        // JOIN：关联相应业务表或最新记录，详细表达式见字符串。
        // WHERE：限定有效记录及参数指定的范围，详细表达式见字符串。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_sku s
                JOIN mall_product p ON p.id = s.product_id
                JOIN mall_inventory i ON i.sku_id = s.id
                JOIN mall_warehouse w ON w.id = i.warehouse_id
                WHERE s.id = ?
                  AND s.status = 'ENABLED'
                  AND s.deleted_at IS NULL
                  AND p.status = 'ON_SALE'
                  AND p.deleted_at IS NULL
                  AND w.region_code = ?
                  AND w.status = 'ENABLED'
                  AND i.available_qty > 0
                """, Integer.class, skuId, regionCode);
        // 返回条件判断结果：`count != null && count > 0`。
        return count != null && count > 0;
    }
}
