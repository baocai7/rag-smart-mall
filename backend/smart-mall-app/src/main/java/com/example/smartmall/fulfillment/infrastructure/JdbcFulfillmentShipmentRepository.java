// 本文件属于履约模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.fulfillment.infrastructure;

// 引入 FulfillmentShipmentRepository，用于定义发货单与库存锁定、库存扣减、明细已发数量与物流事件读写的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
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
// 通过 JDBC 参数化 SQL 实现发货单与库存锁定、库存扣减、明细已发数量与物流事件读写。
public class JdbcFulfillmentShipmentRepository implements FulfillmentShipmentRepository {

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcFulfillmentShipmentRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取发货单所属订单与仓库供权限校验。
    public Optional<ShipmentReference> findShipment(long shipmentId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：发货单表；问号参数由调用处按顺序绑定。
        List<ShipmentReference> rows = jdbcTemplate.query("""
                SELECT id, order_id, warehouse_id
                FROM mall_shipment
                WHERE id = ?
                """, (resultSet, rowNumber) -> new ShipmentReference(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 order_id 列的订单编号并填入当前业务对象。
                resultSet.getLong("order_id"),
                // 读取数据库 warehouse_id 列的仓库编号并填入当前业务对象。
                resultSet.getLong("warehouse_id")), shipmentId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 锁定发货单并读取当前状态和版本。
    public Optional<LockedShipment> lockShipment(long shipmentId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：发货单表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入。
        List<LockedShipment> rows = jdbcTemplate.query("""
                SELECT id, order_id, warehouse_id, status, version
                FROM mall_shipment
                WHERE id = ?
                FOR UPDATE
                """, (resultSet, rowNumber) -> new LockedShipment(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 order_id 列的订单编号并填入当前业务对象。
                resultSet.getLong("order_id"),
                // 读取数据库 warehouse_id 列的仓库编号并填入当前业务对象。
                resultSet.getLong("warehouse_id"),
                // 读取数据库 status 列的当前状态并填入当前业务对象。
                resultSet.getString("status"),
                // 读取数据库 version 列的数据版本号并填入当前业务对象。
                resultSet.getInt("version")), shipmentId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取发货单商品并按规格顺序排列。
    public List<ShipmentLine> findShipmentLines(long shipmentId) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：发货商品明细表、订单商品明细表；问号参数由调用处按顺序绑定。
        // 按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        return jdbcTemplate.query("""
                SELECT si.order_item_id, oi.sku_id, si.quantity
                FROM mall_shipment_item si
                JOIN mall_order_item oi ON oi.id = si.order_item_id
                WHERE si.shipment_id = ?
                ORDER BY oi.sku_id, si.order_item_id
                """, (resultSet, rowNumber) -> new ShipmentLine(
                // 读取数据库 order_item_id 列的订单明细编号并填入当前业务对象。
                resultSet.getLong("order_item_id"),
                // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                resultSet.getLong("sku_id"),
                // 读取数据库 quantity 列的本行商品数量并填入当前业务对象。
                resultSet.getInt("quantity")), shipmentId);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 锁定指定仓库和规格的库存余额。
    public Optional<LockedInventory> lockInventory(long warehouseId, long skuId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：库存余额表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入。
        List<LockedInventory> rows = jdbcTemplate.query("""
                SELECT id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version
                FROM mall_inventory
                WHERE warehouse_id = ? AND sku_id = ?
                FOR UPDATE
                """, (resultSet, rowNumber) -> new LockedInventory(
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
                resultSet.getInt("version")), warehouseId, skuId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按版本条件同时扣减发货数量对应的现存量和预占量。
    public boolean deductInventory(
            // 按调用顺序传入库存余额编号、调用方期望的数据版本号、本行商品数量。
            long inventoryId, int expectedVersion, int quantity) {
        // 执行下方参数化条件更新，后续仅在恰好影响一行时返回成功。
        // SQL 更新：库存余额表；问号参数由调用处按顺序绑定。
        // 用预期版本条件拒绝过期并发写入。
        return jdbcTemplate.update("""
                UPDATE mall_inventory
                SET on_hand_qty = on_hand_qty - ?,
                    reserved_qty = reserved_qty - ?,
                    version = version + 1
                WHERE id = ? AND version = ?
                  AND on_hand_qty >= ? AND reserved_qty >= ?
                """, quantity, quantity, inventoryId, expectedVersion,
                // 为现存量和预占量的下限条件绑定本次发货数量，只更新一行才表示扣减成功。
                quantity, quantity) == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 记录发货同时扣减现存量和预占量的审计流水。
    public void insertInventoryDeduction(InventoryDeduction deduction) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：库存变更流水表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'SHIP_DEDUCT', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, deduction.id(), deduction.warehouseId(), deduction.skuId(),
                // 按调用顺序传入发货库存扣减流水中的订单编号、发货库存扣减流水中的防止重复处理的幂等键、发货库存扣减流水中的本行商品数量的负向变化值。
                deduction.orderId(), deduction.idempotencyKey(), -deduction.quantity(),
                // 流水把发货数量记为负向现存与预占变化，并保留变更前数量。
                -deduction.quantity(), deduction.beforeOnHand(),
                // 在当前参数位置传入发货库存扣减流水中的变更前现存量减发货库存扣减流水中的本行商品数量。
                deduction.beforeOnHand() - deduction.quantity(),
                // 在当前参数位置传入发货库存扣减流水中的变更前预占量。
                deduction.beforeReserved(),
                // 在当前参数位置传入发货库存扣减流水中的变更前预占量减发货库存扣减流水中的本行商品数量。
                deduction.beforeReserved() - deduction.quantity(),
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Shipment inventory deduction", deduction.actorUserId(),
                // 在当前参数位置传入发货库存扣减流水中的本次操作的链路追踪编号。
                deduction.traceId()), "shipment inventory log");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 累加订单明细已发货数量并防止超过订购数量。
    public boolean addShippedQuantity(long orderItemId, int quantity) {
        // 执行下方参数化条件更新，后续仅在恰好影响一行时返回成功。
        // SQL 更新：订单商品明细表；问号参数由调用处按顺序绑定。
        return jdbcTemplate.update("""
                UPDATE mall_order_item
                SET shipped_qty = shipped_qty + ?
                WHERE id = ? AND shipped_qty + ? <= quantity
                """, quantity, orderItemId, quantity) == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按状态和版本条件保存运单资料并标记已发货。
    public boolean markShipmentShipped(
            // 声明发货单编号。
            long shipmentId,
            // 声明调用方期望的数据版本号。
            int expectedVersion,
            // 声明承运商编码。
            String carrierCode,
            // 声明承运商名称。
            String carrierName,
            // 声明物流运单号。
            String trackingNo,
            // 声明交付承运商时间。
            Instant shippedAt) {
        // 执行下方参数化条件更新，后续仅在恰好影响一行时返回成功。
        // SQL 更新：发货单表；问号参数由调用处按顺序绑定。
        // 用预期版本条件拒绝过期并发写入。
        return jdbcTemplate.update("""
                UPDATE mall_shipment
                SET status = 'SHIPPED', carrier_code = ?, carrier_name = ?,
                    tracking_no = ?, shipped_at = ?, version = version + 1
                WHERE id = ? AND status = 'PICKING' AND version = ?
                """, carrierCode, carrierName, trackingNo, Timestamp.from(shippedAt),
                // 绑定发货单编号与期望版本，仅恰好更新一行才表示发货成功。
                shipmentId, expectedVersion) == 1;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存物流事件及其时间来源和顾客可见性。
    public void insertShipmentEvent(ShipmentEvent event) {
        // 要求持久化操作恰好影响一行，否则抛错阻止部分成功。
        // SQL 写入：物流事件表；问号参数由调用处按顺序绑定。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO mall_shipment_event
                  (id, shipment_id, event_type, event_time, description,
                   location, visible_to_user, source)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, event.id(), event.shipmentId(), event.eventType(),
                // 按调用顺序传入将业务对象映射为接口传输结构所得结果、本次事件数据中的业务补充说明、本次事件数据中的物流事件发生地点。
                Timestamp.from(event.eventTime()), event.description(), event.location(),
                // 按调用顺序传入本次事件数据中的物流事件是否向顾客展示、本次事件数据中的事件来源标识。
                event.visibleToUser(), event.source()), "shipment event");
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按时间地点描述可见性与来源查找完全相同的物流事件。
    public Optional<ShipmentEvent> findDuplicateShipmentEvent(
            // 声明发货单编号。
            long shipmentId,
            // 声明物流事件类型。
            String eventType,
            // 声明物流事件发生时间。
            Instant eventTime,
            // 声明物流事件发生地点。
            String location,
            // 声明业务补充说明。
            String description,
            // 声明物流事件是否向顾客展示。
            boolean visibleToUser,
            // 声明事件来源标识。
            String source) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：物流事件表；问号参数由调用处按顺序绑定。
        // 在数据库内限制返回条数或分页范围；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        List<ShipmentEvent> rows = jdbcTemplate.query("""
                SELECT id, shipment_id, event_type, event_time, location, description,
                       visible_to_user, source
                FROM mall_shipment_event
                WHERE shipment_id = ? AND event_type = ? AND event_time = ?
                  AND description = ? AND visible_to_user = ? AND source = ?
                  AND (location = ? OR (location IS NULL AND ? IS NULL))
                ORDER BY id
                LIMIT 1
                """, (resultSet, rowNumber) -> shipmentEvent(resultSet), shipmentId,
                // 按调用顺序传入物流事件类型、将业务对象映射为接口传输结构所得结果、业务补充说明、物流事件是否向顾客展示、事件来源标识。
                eventType, Timestamp.from(eventTime), description, visibleToUser, source,
                // 按调用顺序传入物流事件发生地点、物流事件发生地点。
                location, location);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取该发货单时间最新的物流事件。
    public Optional<ShipmentEvent> findLatestShipmentEvent(long shipmentId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：物流事件表；问号参数由调用处按顺序绑定。
        // 在数据库内限制返回条数或分页范围；按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        List<ShipmentEvent> rows = jdbcTemplate.query("""
                SELECT id, shipment_id, event_type, event_time, location, description,
                       visible_to_user, source
                FROM mall_shipment_event
                WHERE shipment_id = ?
                ORDER BY event_time DESC, id DESC
                LIMIT 1
                """, (resultSet, rowNumber) -> shipmentEvent(resultSet), shipmentId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查订单是否仍有尚未扣减或释放的预占量。
    public boolean hasOutstandingReservations(long orderId) {
        // 准备统计得到的记录数：参数化 SQL 返回的单值查询结果。
        // SQL 查询：库存变更流水表；问号参数由调用处按顺序绑定。
        // 以预占流水增减之和计算尚待处理的库存预占。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM (
                  SELECT warehouse_id, sku_id
                  FROM mall_inventory_log
                  WHERE order_id = ?
                  GROUP BY warehouse_id, sku_id
                  HAVING SUM(delta_reserved) > 0
                ) outstanding
                """, Integer.class, orderId);
        // 返回统计得到的记录数不等于空值，且统计得到的记录数大于0 这一固定数值。
        return count != null && count > 0;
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

    // 将数据库物流事件行映射为保留时间来源和可见性的领域记录。
    private static ShipmentEvent shipmentEvent(
            // 声明数据库结果行。
            java.sql.ResultSet resultSet) throws java.sql.SQLException {
        // 组装并返回带来源时间地点描述与顾客可见性的物流事件。
        return new ShipmentEvent(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 shipment_id 列的发货单编号并填入当前业务对象。
                resultSet.getLong("shipment_id"),
                // 读取数据库 event_type 列的物流事件类型并填入当前业务对象。
                resultSet.getString("event_type"),
                // 读取数据库 event_time 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("event_time").toInstant(),
                // 读取数据库 location 列的物流事件发生地点并填入当前业务对象。
                resultSet.getString("location"),
                // 读取数据库 description 列的业务补充说明并填入当前业务对象。
                resultSet.getString("description"),
                // 读取数据库 visible_to_user 列的物流事件是否向顾客展示并填入当前业务对象。
                resultSet.getBoolean("visible_to_user"),
                // 读取数据库 source 列的事件来源标识并填入当前业务对象。
                resultSet.getString("source"));
    }
}
