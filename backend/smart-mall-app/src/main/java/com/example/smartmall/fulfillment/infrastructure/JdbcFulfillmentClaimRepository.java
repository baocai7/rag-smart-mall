// 本文件属于履约模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.fulfillment.infrastructure;

// 引入 FulfillmentClaim，用于封装仓库认领得到的发货单及其待履约商品明细。
import com.example.smartmall.fulfillment.domain.FulfillmentClaim;
// 引入 FulfillmentClaimRepository，用于定义仓库范围校验、待履约预占查询和认领发货单写入的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 使用 PreparedStatement 读取数据库列或转换数据库时间。
import java.sql.PreparedStatement;
// 使用 Timestamp 读取数据库列或转换数据库时间。
import java.sql.Timestamp;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 通过 JDBC 参数化 SQL 实现仓库范围校验、待履约预占查询和认领发货单写入。
public class JdbcFulfillmentClaimRepository implements FulfillmentClaimRepository {

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcFulfillmentClaimRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查仓库是否启用且属于当前账号的授权范围。
    public boolean canAccessWarehouse(WarehouseAccessScope scope, long warehouseId) {
        // 准备仓库范围限制 SQL 片段：按“本次鉴权得到的仓库访问范围中的是否允许访问全部仓库”选择固定文本“”或下方参数化 SQL 的查询或写入结果。
        // SQL 查询：用户仓库分配表；问号参数由调用处按顺序绑定。
        // 普通账号仅匹配其当前分配的仓库。
        String scopeSql = scope.allWarehouses() ? "" : """
                AND EXISTS (
                  SELECT 1
                  FROM sys_user_warehouse uw
                  WHERE uw.user_id = ? AND uw.warehouse_id = w.id
                )
                """;
        // 初始化按占位符顺序收集的 SQL 参数，用于按顺序收集本次数据。
        List<Object> arguments = new java.util.ArrayList<>();
        // 按 SQL 占位符出现的顺序绑定仓库编号，使筛选值不会改变 SQL 结构。
        arguments.add(warehouseId);
        // 普通账号需要追加仓库分配条件；全仓管理员无需此限制。
        if (!scope.allWarehouses()) {
            // 按 SQL 占位符出现的顺序绑定本次鉴权得到的仓库访问范围中的用户编号，使筛选值不会改变 SQL 结构。
            arguments.add(scope.userId());
        }
        // 准备统计得到的记录数：参数化 SQL 返回的单值查询结果。
        // SQL 查询：仓库表；问号参数由调用处按顺序绑定。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_warehouse w
                WHERE w.id = ? AND w.status = 'ENABLED'
                """ + scopeSql, Integer.class, arguments.toArray());
        // 返回统计得到的记录数不等于空值，且统计得到的记录数等于1 这一固定数值。
        return count != null && count == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 锁定并查询订单与仓库分组是否已被认领。
    public Optional<Long> findExistingClaim(long orderId, long warehouseId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：发货单表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入；在数据库内限制返回条数或分页范围；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        List<Long> rows = jdbcTemplate.query("""
                SELECT id
                FROM mall_shipment
                WHERE order_id = ? AND warehouse_id = ?
                ORDER BY id
                LIMIT 1
                FOR UPDATE
                """, (resultSet, rowNumber) -> resultSet.getLong("id"),
                // 按调用顺序传入订单编号、仓库编号。
                orderId, warehouseId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按订单仓库分组汇总仍待发货的预占商品明细。
    public List<FulfillmentClaim.Line> findOutstandingLines(
            // 按调用顺序传入订单编号、仓库编号。
            long orderId, long warehouseId) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：库存变更流水表、订单商品明细表；问号参数由调用处按顺序绑定。
        // 以预占流水增减之和计算尚待处理的库存预占；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        return jdbcTemplate.query("""
                SELECT oi.id AS order_item_id,
                       reserve.remaining_quantity
                FROM (
                  SELECT sku_id, SUM(delta_reserved) AS remaining_quantity
                  FROM mall_inventory_log
                  WHERE order_id = ? AND warehouse_id = ?
                  GROUP BY sku_id
                  HAVING SUM(delta_reserved) > 0
                ) reserve
                JOIN mall_order_item oi
                  ON oi.order_id = ? AND oi.sku_id = reserve.sku_id
                ORDER BY oi.id
                """, (resultSet, rowNumber) -> new FulfillmentClaim.Line(
                // 读取数据库 order_item_id 列的订单明细编号并填入当前业务对象。
                resultSet.getLong("order_item_id"),
                // 读取数据库 remaining_quantity 列的尚未发出的预占数量并填入当前业务对象。
                resultSet.getInt("remaining_quantity")),
                // 按调用顺序传入订单编号、仓库编号、订单编号。
                orderId, warehouseId, orderId);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存认领发货单及其商品明细。
    public void insertClaim(FulfillmentClaim claim) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：发货单表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_shipment
                  (id, shipment_no, order_id, warehouse_id, status, created_at)
                VALUES (?, ?, ?, ?, 'PICKING', ?)
                """, claim.shipmentId(), claim.shipmentNo(), claim.orderId(),
                // 按调用顺序传入仓库认领生成的发货单中的仓库编号、将业务对象映射为接口传输结构所得结果。
                claim.warehouseId(), Timestamp.from(claim.claimedAt())), "fulfillment claim");

        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：发货商品明细表；问号参数由调用处按顺序绑定。
        jdbcTemplate.batchUpdate("""
                INSERT INTO mall_shipment_item
                  (shipment_id, order_item_id, quantity)
                VALUES (?, ?, ?)
                """, claim.lines(), claim.lines().size(),
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (PreparedStatement statement, FulfillmentClaim.Line line) -> {
                    // 按 SQL 占位符位置绑定当前认领商品的编号或数量。
                    statement.setLong(1, claim.shipmentId());
                    // 按 SQL 占位符位置绑定当前认领商品的编号或数量。
                    statement.setLong(2, line.orderItemId());
                    // 按 SQL 占位符位置绑定当前认领商品的编号或数量。
                    statement.setInt(3, line.quantity());
                });
    }

    // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
    private static void requireSingleRow(int affectedRows, String operation) {
        // 当SQL 实际影响行数不等于1 这一固定数值时处理此分支。
        if (affectedRows != 1) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException(
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Expected one row while writing " + operation + ", affected="
                            // 按当前表达式继续组合SQL 实际影响行数。
                            + affectedRows);
        }
    }
}
