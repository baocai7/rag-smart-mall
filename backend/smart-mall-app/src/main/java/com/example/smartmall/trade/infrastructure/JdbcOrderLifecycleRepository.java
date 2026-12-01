// 本文件属于交易模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.trade.infrastructure;

// 引入 OrderLifecycleRepository，用于定义订单状态锁定与版本更新、超时扫描、库存预占释放和状态日志的数据访问契约。
import com.example.smartmall.trade.domain.OrderLifecycleRepository;
// 使用 Timestamp 读取数据库列或转换数据库时间。
import java.sql.Timestamp;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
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
// 通过 JDBC 参数化 SQL 实现订单状态锁定与版本更新、超时扫描、库存预占释放和状态日志。
public class JdbcOrderLifecycleRepository implements OrderLifecycleRepository {

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcOrderLifecycleRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查账号当前是否具有取消本人订单的权限。
    public boolean canCancelOwnOrder(long actorId) {
        // 执行下方实时数据库授权查询，仅明确返回真时允许该业务操作。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:cancel-own'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查账号当前是否具有确认本人收货的权限。
    public boolean canConfirmOwnOrder(long actorId) {
        // 执行下方实时数据库授权查询，仅明确返回真时允许该业务操作。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:confirm-own'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 锁定属于当前用户的订单并读取状态和版本。
    public Optional<LockedOrder> lockOwnedOrder(long userId, long orderId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：订单主表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入。
        List<LockedOrder> rows = jdbcTemplate.query("""
                SELECT id, order_no, status, version, cancel_reason, completed_at, created_at
                FROM mall_order
                WHERE id = ? AND user_id = ?
                FOR UPDATE
                """, this::mapLockedOrder, orderId, userId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 锁定指定订单以串行处理状态迁移。
    public Optional<LockedOrder> lockOrder(long orderId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：订单主表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入。
        List<LockedOrder> rows = jdbcTemplate.query("""
                SELECT id, order_no, status, version, cancel_reason, completed_at, created_at
                FROM mall_order
                WHERE id = ?
                FOR UPDATE
                """, this::mapLockedOrder, orderId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按截止时间读取本批超时未支付订单编号。
    public List<Long> findExpiredPendingOrderIds(Instant cutoff, int batchSize) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：订单主表；问号参数由调用处按顺序绑定。
        // 在数据库内限制返回条数或分页范围；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        return jdbcTemplate.query("""
                SELECT id
                FROM mall_order
                WHERE status = 'PENDING_PAYMENT' AND created_at <= ?
                ORDER BY created_at, id
                LIMIT ?
                """, (resultSet, rowNumber) -> resultSet.getLong("id"),
                // 按调用顺序传入将业务对象映射为接口传输结构所得结果、单次扫描最多处理的订单数。
                Timestamp.from(cutoff), batchSize);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 汇总订单仍未释放或扣减的预占数量。
    public List<ReservationAllocation> findOutstandingReservations(long orderId) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：库存变更流水表；问号参数由调用处按顺序绑定。
        // 以预占流水增减之和计算尚待处理的库存预占；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        return jdbcTemplate.query("""
                SELECT warehouse_id, sku_id, SUM(delta_reserved) AS outstanding_quantity
                FROM mall_inventory_log
                WHERE order_id = ?
                GROUP BY warehouse_id, sku_id
                HAVING SUM(delta_reserved) > 0
                ORDER BY warehouse_id, sku_id
                """, (resultSet, rowNumber) -> new ReservationAllocation(
                // 读取数据库 warehouse_id 列的仓库编号并填入当前业务对象。
                resultSet.getLong("warehouse_id"),
                // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                resultSet.getLong("sku_id"),
                // 读取数据库 outstanding_quantity 列的outstandingQuantity并填入当前业务对象。
                resultSet.getInt("outstanding_quantity")), orderId);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 锁定指定仓库和规格的库存余额。
    public Optional<InventoryBalance> lockInventory(long warehouseId, long skuId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：库存余额表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入。
        List<InventoryBalance> rows = jdbcTemplate.query("""
                SELECT id, warehouse_id, sku_id, on_hand_qty, reserved_qty
                FROM mall_inventory
                WHERE warehouse_id = ? AND sku_id = ?
                FOR UPDATE
                """, (resultSet, rowNumber) -> new InventoryBalance(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 warehouse_id 列的仓库编号并填入当前业务对象。
                resultSet.getLong("warehouse_id"),
                // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                resultSet.getLong("sku_id"),
                // 读取数据库 on_hand_qty 列的现存库存数量并填入当前业务对象。
                resultSet.getInt("on_hand_qty"),
                // 读取数据库 reserved_qty 列的预占库存数量并填入当前业务对象。
                resultSet.getInt("reserved_qty")), warehouseId, skuId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 减少库存预占量并推进版本，不减少现存量。
    public void releaseInventory(long inventoryId, int quantity) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 更新：库存余额表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                UPDATE mall_inventory
                SET reserved_qty = reserved_qty - ?,
                    version = version + 1
                WHERE id = ? AND reserved_qty >= ?
                """, quantity, inventoryId, quantity), "inventory release");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存取消订单释放预占的库存流水。
    public void insertInventoryRelease(InventoryRelease release) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：库存变更流水表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'RELEASE', ?, 0, ?, ?, ?, ?, ?, ?, ?, ?)
                """, release.id(), release.warehouseId(), release.skuId(), release.orderId(),
                // 按调用顺序传入取消订单的库存释放流水中的防止重复处理的幂等键、取消订单的库存释放流水中的本行商品数量的负向变化值、取消订单的库存释放流水中的现存库存数量。
                release.idempotencyKey(), -release.quantity(), release.onHandQuantity(),
                // 按调用顺序传入取消订单的库存释放流水中的现存库存数量、取消订单的库存释放流水中的释放前预占量。
                release.onHandQuantity(), release.beforeReservedQuantity(),
                // 按调用顺序传入取消订单的库存释放流水中的释放前预占量减取消订单的库存释放流水中的本行商品数量、取消订单的库存释放流水中的本次操作原因。
                release.beforeReservedQuantity() - release.quantity(), release.reason(),
                // 按调用顺序传入取消订单的库存释放流水中的操作账号编号、取消订单的库存释放流水中的本次操作的链路追踪编号。
                release.actorUserId(), release.traceId()), "inventory release log");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按版本条件将待支付订单改为已取消。
    public boolean cancelOrder(long orderId, int expectedVersion, String reason) {
        // 执行下方参数化条件更新，后续仅在恰好影响一行时返回成功。
        // SQL 更新：订单主表；问号参数由调用处按顺序绑定。
        // 用预期版本条件拒绝过期并发写入。
        return jdbcTemplate.update("""
                UPDATE mall_order
                SET status = 'CANCELLED', cancel_reason = ?, version = version + 1
                WHERE id = ? AND status = 'PENDING_PAYMENT' AND version = ?
                """, reason, orderId, expectedVersion) == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按版本条件将已发货订单改为已完成。
    public boolean completeOrder(long orderId, int expectedVersion, Instant completedAt) {
        // 执行下方参数化条件更新，后续仅在恰好影响一行时返回成功。
        // SQL 更新：订单主表；问号参数由调用处按顺序绑定。
        // 用预期版本条件拒绝过期并发写入。
        return jdbcTemplate.update("""
                UPDATE mall_order
                SET status = 'COMPLETED', completed_at = ?, version = version + 1
                WHERE id = ? AND status = 'SHIPPED' AND version = ?
                """, Timestamp.from(completedAt), orderId, expectedVersion) == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按版本条件将已支付订单改为拣货中。
    public boolean startPicking(long orderId, int expectedVersion) {
        // 执行下方参数化条件更新，后续仅在恰好影响一行时返回成功。
        // SQL 更新：订单主表；问号参数由调用处按顺序绑定。
        // 用预期版本条件拒绝过期并发写入。
        return jdbcTemplate.update("""
                UPDATE mall_order
                SET status = 'PICKING', version = version + 1
                WHERE id = ? AND status = 'PAID' AND version = ?
                """, orderId, expectedVersion) == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按版本条件将拣货中订单改为已发货。
    public boolean shipOrder(long orderId, int expectedVersion) {
        // 执行下方参数化条件更新，后续仅在恰好影响一行时返回成功。
        // SQL 更新：订单主表；问号参数由调用处按顺序绑定。
        // 用预期版本条件拒绝过期并发写入。
        return jdbcTemplate.update("""
                UPDATE mall_order
                SET status = 'SHIPPED', version = version + 1
                WHERE id = ? AND status = 'PICKING' AND version = ?
                """, orderId, expectedVersion) == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 记录订单状态迁移前后状态和操作主体。
    public void insertStatusTransition(StatusTransition transition) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：订单状态日志表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_order_status_log
                  (id, order_id, from_status, to_status, actor_user_id, actor_type,
                   accepted, reason, trace_id)
                VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
                """, transition.id(), transition.orderId(), transition.fromStatus(),
                // 按调用顺序传入订单状态迁移记录中的迁移后状态、订单状态迁移记录中的操作账号编号、订单状态迁移记录中的操作主体类型。
                transition.toStatus(), transition.actorUserId(), transition.actorType(),
                // 按调用顺序传入订单状态迁移记录中的本次操作原因、订单状态迁移记录中的本次操作的链路追踪编号。
                transition.reason(), transition.traceId()), "order status transition");
    }

    // 将可空数据库时间戳转换为 UTC 时刻。
    private static Instant instant(Timestamp value) {
        // 空时间值保持为空，其余值转换成业务时刻或 JDBC 时间戳。
        return value == null ? null : value.toInstant();
    }

    // 将锁定订单的查询行转换为状态版本快照。
    private LockedOrder mapLockedOrder(java.sql.ResultSet resultSet, int rowNumber)
            // 向调用方声明 JDBC 字段读取可能抛出 SQL 异常。
            throws java.sql.SQLException {
        // 组装并返回事务锁定的订单状态版本取消原因及时间。
        return new LockedOrder(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 order_no 列的订单业务号并填入当前业务对象。
                resultSet.getString("order_no"),
                // 读取数据库 status 列的当前状态并填入当前业务对象。
                resultSet.getString("status"),
                // 读取数据库 version 列的数据版本号并填入当前业务对象。
                resultSet.getInt("version"),
                // 读取数据库 cancel_reason 列的订单取消原因并填入当前业务对象。
                resultSet.getString("cancel_reason"),
                // 读取将可空数据库时间戳转换为 UTC 时刻所得结果并填入当前业务对象。
                instant(resultSet.getTimestamp("completed_at")),
                // 读取数据库 created_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("created_at").toInstant());
    }

    // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
    private static void requireSingleRow(int affectedRows, String operation) {
        // 当SQL 实际影响行数不等于1 这一固定数值时处理此分支。
        if (affectedRows != 1) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException(
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Expected one row while writing " + operation + ", affected=" + affectedRows);
        }
    }
}
