// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 定义本人订单读写、下单地址商品复验、库存预占及订单事务消息的数据访问契约。
public interface OrderRepository {

    // 按用户与幂等键查找已创建订单。
    Optional<PlacedOrder> findByUserAndIdempotencyKey(long userId, String idempotencyKey);

    // 分页查询当前用户自己的订单。
    OrderPage findOwnedPage(long userId, OrderStatus status, int page, int size);

    // 按编号读取当前用户拥有的业务记录。
    Optional<PlacedOrder> findOwnedById(long userId, long orderId);

    // 检查账号当前是否具有顾客下单权限。
    boolean canCreateOwnOrder(long actorId);

    // 检查账号当前是否具有读取本人订单的权限。
    boolean canReadOwnOrder(long actorId);

    // 锁定有效用户记录，协调同一用户的购物车和下单写入。
    boolean lockActiveUser(long userId);

    // 锁定本人收货地址并读取其版本及密文快照。
    Optional<CheckoutAddressRevision> lockOwnedAddress(long userId, long addressId);

    // 批量读取规格商品价格可售状态与可用库存。
    List<SkuSellableFacts> findSkuSellableFacts(List<Long> skuIds);

    // 按规格和仓库顺序锁定可分配的库存记录。
    List<InventoryRow> lockInventoryRows(List<Long> skuIds);

    // 增加库存预占量并推进库存版本。
    void reserveInventory(long inventoryId, int deltaReserved);

    // 写入下单预占库存的审计流水。
    void insertInventoryLog(InventoryReserveLog log);

    // 写入待支付订单主记录及幂等请求摘要。
    void insertOrder(NewOrder order);

    // 保存商品价格规格等下单时的明细快照。
    void insertOrderItem(NewOrderItem item);

    // 保存本次下单收货地址的密文快照。
    void insertOrderAddress(NewOrderAddress address);

    // 保存订单状态变更的审计日志。
    void insertStatusLog(NewOrderStatusLog statusLog);

    // 将订单创建事件写入事务消息表。
    void insertOrderCreatedEvent(OrderCreatedEvent event);

    // 移除本次成功下单的勾选购物车条目。
    void deleteSelectedCartLines(long userId, List<Long> skuIds);

    // 封装下单复验需要的商品规格价格库存与可售事实。
    record SkuSellableFacts(
            // 声明商品编号。
            long productId,
            // 声明规格商品编号。
            long skuId,
            // 声明商品业务号。
            String productNo,
            // 声明规格编码。
            String skuCode,
            // 声明商品标题。
            String title,
            // 声明商品规格 JSON。
            String specJson,
            // 声明商品图片对象键。
            String imageObjectKey,
            // 声明商品封面文件编号。
            Long coverFileId,
            // 声明当前销售价。
            BigDecimal salePrice,
            // 声明商品及其分类是否可售。
            boolean productOnSale,
            // 声明规格是否已启用。
            boolean skuEnabled,
            // 声明可用库存数量。
            long availableQuantity) {
    }

    // 封装按仓库锁定后的库存现存预占和可用数量。
    record InventoryRow(
            // 声明库存余额编号。
            long inventoryId,
            // 声明仓库编号。
            long warehouseId,
            // 声明规格商品编号。
            long skuId,
            // 声明现存库存数量。
            int onHandQty,
            // 声明预占库存数量。
            int reservedQty,
            // 声明可用库存数量。
            int availableQty) {
    }

    // 封装订单预占库存的数量前后值与幂等审计信息。
    record InventoryReserveLog(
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
            // 声明预占量增减值。
            int deltaReserved,
            // 声明变更前现存量。
            int beforeOnHand,
            // 声明调整后现存量。
            int afterOnHand,
            // 声明变更前预占量。
            int beforeReserved,
            // 声明变更后预占量。
            int afterReserved,
            // 声明本次操作原因。
            String reason,
            // 声明操作账号编号。
            Long actorUserId,
            // 声明本次操作的链路追踪编号。
            String traceId) {
    }

    // 封装写入待支付订单主表的数据及幂等摘要。
    record NewOrder(
            // 声明记录编号。
            long id,
            // 声明订单业务号。
            String orderNo,
            // 声明用户编号。
            long userId,
            // 声明商品金额小计。
            BigDecimal subtotal,
            // 声明运费金额。
            BigDecimal shippingFee,
            // 声明应付金额。
            BigDecimal payableAmount,
            // 声明防止重复处理的幂等键。
            String idempotencyKey,
            // 声明用于比较幂等请求的摘要。
            byte[] requestHash,
            // 声明结算预览凭证摘要。
            byte[] previewTokenHash,
            // 声明用户订单备注。
            String remark) {
    }

    // 封装下单时固化的商品明细快照。
    record NewOrderItem(
            // 声明记录编号。
            long id,
            // 声明订单编号。
            long orderId,
            // 声明商品编号。
            long productId,
            // 声明规格商品编号。
            long skuId,
            // 声明下单时商品编号快照。
            String productNoSnapshot,
            // 声明下单时规格编码快照。
            String skuCodeSnapshot,
            // 声明下单时商品标题快照。
            String titleSnapshot,
            // 声明下单时商品规格 JSON 快照。
            String specSnapshotJson,
            // 声明下单时图片对象键快照。
            String imageObjectKeySnapshot,
            // 声明下单单价。
            BigDecimal unitPrice,
            // 声明本行商品数量。
            int quantity,
            // 声明明细金额。
            BigDecimal lineAmount) {
    }

    // 封装下单时固化的收货地址密文与摘要。
    record NewOrderAddress(
            // 声明记录编号。
            long id,
            // 声明订单编号。
            long orderId,
            // 声明收货人姓名密文。
            byte[] receiverCipher,
            // 声明收货联系电话密文。
            byte[] phoneCipher,
            // 声明收货联系电话摘要。
            byte[] phoneHash,
            // 声明省级区划编码。
            String provinceCode,
            // 声明市级区划编码。
            String cityCode,
            // 声明区县区划编码。
            String districtCode,
            // 声明详细地址密文。
            byte[] detailCipher,
            // 声明地址快照摘要。
            byte[] snapshotHash) {
    }

    // 封装订单创建时的初始状态日志。
    record NewOrderStatusLog(
            // 声明记录编号。
            long id,
            // 声明订单编号。
            long orderId,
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

    // 封装需随订单事务落库的订单创建消息。
    record OrderCreatedEvent(
            // 声明记录编号。
            long id,
            // 声明消息事件编号。
            String eventId,
            // 声明订单编号。
            long orderId,
            // 声明事件消息的 JSON 内容。
            String payloadJson) {
    }
}
