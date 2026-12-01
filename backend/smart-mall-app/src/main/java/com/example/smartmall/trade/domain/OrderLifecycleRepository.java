// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 定义订单状态锁定与版本更新、超时扫描、库存预占释放和状态日志的数据访问契约。
public interface OrderLifecycleRepository {

    // 检查账号当前是否具有取消本人订单的权限。
    boolean canCancelOwnOrder(long actorId);

    // 检查账号当前是否具有确认本人收货的权限。
    boolean canConfirmOwnOrder(long actorId);

    // 锁定属于当前用户的订单并读取状态和版本。
    Optional<LockedOrder> lockOwnedOrder(long userId, long orderId);

    // 锁定指定订单以串行处理状态迁移。
    Optional<LockedOrder> lockOrder(long orderId);

    // 按截止时间读取本批超时未支付订单编号。
    List<Long> findExpiredPendingOrderIds(Instant cutoff, int batchSize);

    // 汇总订单仍未释放或扣减的预占数量。
    List<ReservationAllocation> findOutstandingReservations(long orderId);

    // 锁定指定仓库和规格的库存余额。
    Optional<InventoryBalance> lockInventory(long warehouseId, long skuId);

    // 减少库存预占量并推进版本，不减少现存量。
    void releaseInventory(long inventoryId, int quantity);

    // 保存取消订单释放预占的库存流水。
    void insertInventoryRelease(InventoryRelease release);

    // 按版本条件将待支付订单改为已取消。
    boolean cancelOrder(long orderId, int expectedVersion, String reason);

    // 按版本条件将已发货订单改为已完成。
    boolean completeOrder(long orderId, int expectedVersion, Instant completedAt);

    // 按版本条件将已支付订单改为拣货中。
    boolean startPicking(long orderId, int expectedVersion);

    // 按版本条件将拣货中订单改为已发货。
    boolean shipOrder(long orderId, int expectedVersion);

    // 记录订单状态迁移前后状态和操作主体。
    void insertStatusTransition(StatusTransition transition);

    // 封装事务锁定的订单状态版本取消原因及时间。
    record LockedOrder(
            // 声明记录编号。
            long id,
            // 声明订单业务号。
            String orderNo,
            // 声明当前状态。
            String status,
            // 声明数据版本号。
            int version,
            // 声明订单取消原因。
            String cancelReason,
            // 声明确认收货时间。
            Instant completedAt,
            // 声明记录创建时间。
            Instant createdAt) {
    }

    // 封装订单尚未消耗的单仓单规格预占数量。
    record ReservationAllocation(
            // 声明仓库编号。
            long warehouseId,
            // 声明规格商品编号。
            long skuId,
            // 声明本行商品数量。
            int quantity) {
    }

    // 封装库存余额以及仓库商品规格的展示信息。
    record InventoryBalance(
            // 声明库存余额编号。
            long inventoryId,
            // 声明仓库编号。
            long warehouseId,
            // 声明规格商品编号。
            long skuId,
            // 声明现存库存数量。
            int onHandQuantity,
            // 声明预占库存数量。
            int reservedQuantity) {
    }

    // 封装订单取消释放预占的流水数据。
    record InventoryRelease(
            // 声明记录编号。
            long id,
            // 声明仓库编号。
            long warehouseId,
            // 声明规格商品编号。
            long skuId,
            // 声明订单编号。
            long orderId,
            // 声明防止重复处理的幂等键。
            String idempotencyKey,
            // 声明本行商品数量。
            int quantity,
            // 声明现存库存数量。
            int onHandQuantity,
            // 声明释放前预占量。
            int beforeReservedQuantity,
            // 声明本次操作原因。
            String reason,
            // 声明操作账号编号。
            Long actorUserId,
            // 声明本次操作的链路追踪编号。
            String traceId) {
    }

    // 封装订单状态变更的前后状态操作者原因及链路号。
    record StatusTransition(
            // 声明记录编号。
            long id,
            // 声明订单编号。
            long orderId,
            // 声明迁移前状态。
            String fromStatus,
            // 声明迁移后状态。
            String toStatus,
            // 声明操作账号编号。
            Long actorUserId,
            // 声明操作主体类型。
            String actorType,
            // 声明本次操作原因。
            String reason,
            // 声明本次操作的链路追踪编号。
            String traceId) {
    }
}
