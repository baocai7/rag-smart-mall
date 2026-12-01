// 本文件属于履约模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.fulfillment.infrastructure;

// 引入 InventoryAdjustment，用于保存库存调整数量版本操作者和请求摘要，供审计与幂等重放。
import com.example.smartmall.fulfillment.domain.InventoryAdjustment;
// 引入 InventoryAdjustmentRepository，用于定义授权库存锁定、现存量版本更新及幂等调整流水读写的数据访问契约。
import com.example.smartmall.fulfillment.domain.InventoryAdjustmentRepository;
// 引入 LockedInventoryBalance，用于封装事务锁定的库存余额数量及乐观版本。
import com.example.smartmall.fulfillment.domain.LockedInventoryBalance;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 使用 ResultSet 读取数据库列或转换数据库时间。
import java.sql.ResultSet;
// 使用 SQLException 读取数据库列或转换数据库时间。
import java.sql.SQLException;
// 使用 Timestamp 读取数据库列或转换数据库时间。
import java.sql.Timestamp;
// 引入 ArrayList，用于按顺序收集测试请求或业务明细的列表。
import java.util.ArrayList;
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
// 通过 JDBC 参数化 SQL 实现授权库存锁定、现存量版本更新及幂等调整流水读写。
public class JdbcInventoryAdjustmentRepository implements InventoryAdjustmentRepository {

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcInventoryAdjustmentRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 查询该幂等键对应的历史处理记录。
    public Optional<InventoryAdjustment> findByIdempotencyKey(String idempotencyKey) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：库存变更流水表、库存余额表；问号参数由调用处按顺序绑定。
        List<InventoryAdjustment> values = jdbcTemplate.query("""
                SELECT l.id,
                       i.id AS inventory_id,
                       l.warehouse_id,
                       l.sku_id,
                       l.idempotency_key,
                       l.request_hash,
                       l.delta_on_hand,
                       l.before_on_hand,
                       l.after_on_hand,
                       l.after_reserved,
                       l.before_version,
                       l.after_version,
                       l.reason,
                       l.actor_user_id,
                       l.trace_id,
                       l.created_at
                FROM mall_inventory_log l
                JOIN mall_inventory i
                  ON i.warehouse_id = l.warehouse_id AND i.sku_id = l.sku_id
                WHERE l.idempotency_key = ? AND l.biz_type = 'ADJUST'
                """, this::mapAdjustment, idempotencyKey);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return values.isEmpty() ? Optional.empty() : Optional.of(values.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 在当前授权仓库范围内锁定库存余额。
    public Optional<LockedInventoryBalance> lockAccessibleInventory(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、库存余额编号。
            WarehouseAccessScope scope, long inventoryId) {
        // 初始化按占位符顺序收集的 SQL 参数，用于按顺序收集本次数据。
        List<Object> arguments = new ArrayList<>();
        // 按 SQL 占位符出现的顺序绑定库存余额编号，使筛选值不会改变 SQL 结构。
        arguments.add(inventoryId);
        // 准备仓库范围限制 SQL 片段：固定文本“”。
        String scopeSql = "";
        // 普通账号需要追加仓库分配条件；全仓管理员无需此限制。
        if (!scope.allWarehouses()) {
            // 准备仓库范围限制 SQL 片段：下方参数化 SQL 的查询或写入结果。
            // SQL 查询：用户仓库分配表；问号参数由调用处按顺序绑定。
            // 普通账号仅匹配其当前分配的仓库。
            scopeSql = """
                    AND EXISTS (
                      SELECT 1
                      FROM sys_user_warehouse uw
                      WHERE uw.user_id = ? AND uw.warehouse_id = i.warehouse_id
                    )
                    """;
            // 按 SQL 占位符出现的顺序绑定本次鉴权得到的仓库访问范围中的用户编号，使筛选值不会改变 SQL 结构。
            arguments.add(scope.userId());
        }
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：库存余额表；问号参数由调用处按顺序绑定。
        List<LockedInventoryBalance> values = jdbcTemplate.query("""
                SELECT i.id, i.warehouse_id, i.sku_id,
                       i.on_hand_qty, i.reserved_qty, i.version
                FROM mall_inventory i
                WHERE i.id = ?
                """ + scopeSql + " FOR UPDATE",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (resultSet, rowNumber) -> new LockedInventoryBalance(
                        // 读取数据库 id 列的记录编号并填入当前业务对象。
                        resultSet.getLong("id"),
                        // 读取数据库 warehouse_id 列的仓库编号并填入当前业务对象。
                        resultSet.getLong("warehouse_id"),
                        // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                        resultSet.getLong("sku_id"),
                        // 读取数据库 on_hand_qty 列的现存库存数量并填入当前业务对象。
                        resultSet.getInt("on_hand_qty"),
                        // 读取数据库 reserved_qty 列的预占库存数量并填入当前业务对象。
                        resultSet.getInt("reserved_qty"),
                        // 读取数据库 version 列的数据版本号并填入当前业务对象。
                        resultSet.getInt("version")),
                // 在当前参数位置传入按 SQL 占位符顺序排列的绑定参数数组。
                arguments.toArray());
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return values.isEmpty() ? Optional.empty() : Optional.of(values.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按预期版本调整现存量并保证调整后能覆盖预占量。
    public boolean updateOnHand(long inventoryId, int expectedVersion, int deltaOnHand) {
        // 执行下方参数化条件更新，后续仅在恰好影响一行时返回成功。
        // SQL 更新：库存余额表；问号参数由调用处按顺序绑定。
        // 用预期版本条件拒绝过期并发写入。
        return jdbcTemplate.update("""
                UPDATE mall_inventory
                SET on_hand_qty = on_hand_qty + ?, version = version + 1
                WHERE id = ? AND version = ?
                  AND CAST(on_hand_qty AS SIGNED) + ? >= CAST(reserved_qty AS SIGNED)
                """, deltaOnHand, inventoryId, expectedVersion, deltaOnHand) == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存库存调整前后数量版本与幂等摘要。
    public void insertAdjustment(InventoryAdjustment adjustment) {
        // 执行下方参数化更新并保存实际影响行数，后续据此判断条件更新是否命中。
        // SQL 写入：库存变更流水表；问号参数由调用处按顺序绑定。
        int inserted = jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, biz_type, idempotency_key, request_hash,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, before_version, after_version,
                   reason, actor_user_id, trace_id, created_at)
                VALUES (?, ?, ?, 'ADJUST', ?, ?, ?, 0, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                // 在当前参数位置传入库存调整流水中的库存流水编号。
                adjustment.ledgerId(),
                // 在当前参数位置传入库存调整流水中的仓库编号。
                adjustment.warehouseId(),
                // 在当前参数位置传入库存调整流水中的规格商品编号。
                adjustment.skuId(),
                // 在当前参数位置传入库存调整流水中的防止重复处理的幂等键。
                adjustment.idempotencyKey(),
                // 按固定字段顺序序列化请求并计算 SHA-256 幂等摘要。
                adjustment.requestHash(),
                // 在当前参数位置传入库存调整流水中的现存量增减值。
                adjustment.deltaOnHand(),
                // 在当前参数位置传入库存调整流水中的变更前现存量。
                adjustment.beforeOnHand(),
                // 在当前参数位置传入库存调整流水中的调整后现存量。
                adjustment.afterOnHand(),
                // 在当前参数位置传入库存调整流水中的预占库存数量。
                adjustment.reservedQuantity(),
                // 在当前参数位置传入库存调整流水中的预占库存数量。
                adjustment.reservedQuantity(),
                // 在当前参数位置传入库存调整流水中的变更前版本号。
                adjustment.beforeVersion(),
                // 在当前参数位置传入库存调整流水中的变更后版本号。
                adjustment.afterVersion(),
                // 在当前参数位置传入库存调整流水中的本次操作原因。
                adjustment.reason(),
                // 在当前参数位置传入库存调整流水中的操作账号编号。
                adjustment.actorUserId(),
                // 在当前参数位置传入库存调整流水中的本次操作的链路追踪编号。
                adjustment.traceId(),
                // 把已规范化的状态文本或数值转换为对应业务类型。
                Timestamp.valueOf(adjustment.createdAt()));
        // 当实际插入的记录数不等于1 这一固定数值时处理此分支。
        if (inserted != 1) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Expected one inventory adjustment log row.");
        }
    }

    // 将调整库存流水转换为可幂等重放的领域记录。
    private InventoryAdjustment mapAdjustment(ResultSet resultSet, int rowNumber)
            // 接收 SQLException，作为当前调用或记录的数据。
            throws SQLException {
        // 组装并返回保存库存调整数量版本操作者和请求摘要，供审计与幂等重放。
        return new InventoryAdjustment(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 inventory_id 列的库存余额编号并填入当前业务对象。
                resultSet.getLong("inventory_id"),
                // 读取数据库 warehouse_id 列的仓库编号并填入当前业务对象。
                resultSet.getLong("warehouse_id"),
                // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                resultSet.getLong("sku_id"),
                // 读取数据库 idempotency_key 列的防止重复处理的幂等键并填入当前业务对象。
                resultSet.getString("idempotency_key"),
                // 读取数据库 request_hash 列的用于比较幂等请求的摘要并填入当前业务对象。
                resultSet.getBytes("request_hash"),
                // 读取数据库 delta_on_hand 列的现存量增减值并填入当前业务对象。
                resultSet.getInt("delta_on_hand"),
                // 读取数据库 before_on_hand 列的变更前现存量并填入当前业务对象。
                resultSet.getInt("before_on_hand"),
                // 读取数据库 after_on_hand 列的调整后现存量并填入当前业务对象。
                resultSet.getInt("after_on_hand"),
                // 读取数据库 after_reserved 列的变更后预占量并填入当前业务对象。
                resultSet.getInt("after_reserved"),
                // 读取数据库 before_version 列的变更前版本号并填入当前业务对象。
                resultSet.getInt("before_version"),
                // 读取数据库 after_version 列的变更后版本号并填入当前业务对象。
                resultSet.getInt("after_version"),
                // 读取数据库 reason 列的本次操作原因并填入当前业务对象。
                resultSet.getString("reason"),
                // 读取数据库 actor_user_id 列的操作账号编号并填入当前业务对象。
                resultSet.getLong("actor_user_id"),
                // 读取数据库 trace_id 列的本次操作的链路追踪编号并填入当前业务对象。
                resultSet.getString("trace_id"),
                // 读取数据库 created_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("created_at").toLocalDateTime());
    }
}
