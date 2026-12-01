// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 定义发货单与库存锁定、库存扣减、明细已发数量与物流事件读写的数据访问契约。
public interface FulfillmentShipmentRepository {

    // 读取发货单所属订单与仓库供权限校验。
    Optional<ShipmentReference> findShipment(long shipmentId);

    // 锁定发货单并读取当前状态和版本。
    Optional<LockedShipment> lockShipment(long shipmentId);

    // 读取发货单商品并按规格顺序排列。
    List<ShipmentLine> findShipmentLines(long shipmentId);

    // 锁定指定仓库和规格的库存余额。
    Optional<LockedInventory> lockInventory(long warehouseId, long skuId);

    // 按版本条件同时扣减发货数量对应的现存量和预占量。
    boolean deductInventory(long inventoryId, int expectedVersion, int quantity);

    // 记录发货同时扣减现存量和预占量的审计流水。
    void insertInventoryDeduction(InventoryDeduction deduction);

    // 累加订单明细已发货数量并防止超过订购数量。
    boolean addShippedQuantity(long orderItemId, int quantity);

    // 按状态和版本条件保存运单资料并标记已发货。
    boolean markShipmentShipped(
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
            Instant shippedAt);

    // 保存物流事件及其时间来源和顾客可见性。
    void insertShipmentEvent(ShipmentEvent event);

    // 按时间地点描述可见性与来源查找完全相同的物流事件。
    Optional<ShipmentEvent> findDuplicateShipmentEvent(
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
            String source);

    // 读取该发货单时间最新的物流事件。
    Optional<ShipmentEvent> findLatestShipmentEvent(long shipmentId);

    // 检查订单是否仍有尚未扣减或释放的预占量。
    boolean hasOutstandingReservations(long orderId);

    // 封装发货单归属的订单和仓库，供先行权限校验。
    record ShipmentReference(long id, long orderId, long warehouseId) {
    }

    // 封装已锁定发货单的状态版本和所属订单仓库。
    record LockedShipment(
            // 声明记录编号。
            long id,
            // 声明订单编号。
            long orderId,
            // 声明仓库编号。
            long warehouseId,
            // 声明当前状态。
            String status,
            // 声明数据版本号。
            int version) {
    }

    // 封装本发货单某个订单明细所需发货的规格和数量。
    record ShipmentLine(long orderItemId, long skuId, int quantity) {
    }

    // 封装发货事务锁定的库存现存量预占量与版本。
    record LockedInventory(
            // 声明记录编号。
            long id,
            // 声明仓库编号。
            long warehouseId,
            // 声明规格商品编号。
            long skuId,
            // 声明现存库存数量。
            int onHandQuantity,
            // 声明预占库存数量。
            int reservedQuantity,
            // 声明数据版本号。
            int version) {
    }

    // 封装发货扣减库存时需要记录的数量前后值和幂等审计字段。
    record InventoryDeduction(
            // 声明记录编号。
            long id,
            // 声明库存余额编号。
            long inventoryId,
            // 声明仓库编号。
            long warehouseId,
            // 声明规格商品编号。
            long skuId,
            // 声明订单编号。
            long orderId,
            // 声明本行商品数量。
            int quantity,
            // 声明变更前现存量。
            int beforeOnHand,
            // 声明变更前预占量。
            int beforeReserved,
            // 声明操作账号编号。
            Long actorUserId,
            // 声明本次操作的链路追踪编号。
            String traceId,
            // 声明防止重复处理的幂等键。
            String idempotencyKey) {
    }

    // 封装带来源时间地点描述与顾客可见性的物流事件。
    record ShipmentEvent(
            // 声明记录编号。
            long id,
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
    }
}
