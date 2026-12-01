// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 定义售后单商品附件事件读写、售后数量占用与退货补库的数据访问契约。
public interface AfterSaleRepository {

    // 检查账号当前是否具有提交本人售后申请的权限。
    boolean canCreateOwnAfterSale(long actorId);

    // 检查账号当前是否具有读取本人订单的权限。
    boolean canReadOwnOrder(long actorId);

    // 读取指定编号的售后单并装配关联数据。
    Optional<AfterSaleRecord> findById(long afterSaleId);

    // 按编号读取当前用户拥有的业务记录。
    Optional<AfterSaleRecord> findOwnedById(long userId, long afterSaleId);

    // 读取订单关联的售后单。
    List<AfterSaleRecord> findByOrderId(long orderId);

    // 分页读取当前用户自己的售后单。
    List<AfterSaleRecord> findOwnedList(long userId, int page, int size);

    // 按状态分页查询管理端售后单。
    List<AfterSaleRecord> findAdminList(AfterSaleStatus status, int page, int size);

    // 统计管理端售后筛选结果总数。
    long countAdminList(AfterSaleStatus status);

    // 封装原订单明细价格数量和已申请售后的数量。
    record OrderItemDetail(
            // 声明记录编号。
            long id,
            // 声明订单编号。
            long orderId,
            // 声明商品编号。
            long productId,
            // 声明规格商品编号。
            long skuId,
            // 声明下单时商品标题快照。
            String titleSnapshot,
            // 声明下单单价。
            BigDecimal unitPrice,
            // 声明本行商品数量。
            int quantity,
            // 接收 afterSaleQty，作为当前调用或记录的数据。
            int afterSaleQty,
            // 声明明细金额。
            BigDecimal lineAmount
    ) {}

    // 读取订单明细及已申请售后数量。
    List<OrderItemDetail> findOrderItems(long orderId);

    // 创建售后单主记录。
    void insertAfterSale(
            // 声明记录编号。
            long id,
            // 声明售后业务号。
            String afterSaleNo,
            // 声明订单编号。
            long orderId,
            // 声明用户编号。
            long userId,
            // 声明售后处理类型。
            AfterSaleType type,
            // 声明当前状态。
            AfterSaleStatus status,
            // 声明本次操作原因。
            String reason,
            // 声明业务补充说明。
            String description,
            // 声明申请退款金额。
            BigDecimal requestedAmount,
            // 声明数据版本号。
            int version
    );

    // 保存本次售后涉及的订单明细数量与金额。
    void insertItem(long afterSaleId, long orderItemId, int quantity, BigDecimal amount);

    // 保存售后附件关联及显示顺序。
    void insertAttachment(long id, long afterSaleId, long fileId, int sortOrder);

    // 保存售后状态变更事件。
    void insertEvent(
            // 声明记录编号。
            long id,
            // 声明售后单编号。
            long afterSaleId,
            // 声明迁移前状态。
            AfterSaleStatus fromStatus,
            // 声明迁移后状态。
            AfterSaleStatus toStatus,
            // 声明操作账号编号。
            Long actorUserId,
            // 声明操作记录说明。
            String note,
            // 声明本次操作的链路追踪编号。
            String traceId
    );

    // 累加订单明细已申请售后的数量。
    void updateOrderItemAfterSaleQty(long orderItemId, int additionalQty);

    // 审核拒绝后释放订单明细占用的售后数量。
    void revertOrderItemAfterSaleQty(long orderItemId, int quantityToRevert);

    // 更新售后关联订单的状态。
    void updateOrderStatus(long orderId, OrderStatus status);

    // 按预期版本保存售后审核状态金额及审核人。
    boolean updateReview(
            // 声明售后单编号。
            long afterSaleId,
            // 声明当前状态。
            AfterSaleStatus status,
            // 声明审核同意退款金额。
            BigDecimal approvedAmount,
            // 声明审核人员编号。
            long reviewerId,
            // 声明售后审核说明。
            String resultText,
            // 声明调用方期望的数据版本号。
            int expectedVersion
    );

    // 按预期版本推进售后单状态。
    boolean updateStatus(
            // 声明售后单编号。
            long afterSaleId,
            // 声明当前状态。
            AfterSaleStatus status,
            // 声明调用方期望的数据版本号。
            int expectedVersion
    );

    // 将收到的退货补入仓库现存量并记录退货入库流水。
    void replenishInventory(
            // 声明库存流水编号。
            long logId,
            // 声明仓库编号。
            long warehouseId,
            // 声明规格商品编号。
            long skuId,
            // 声明本行商品数量。
            int quantity,
            // 声明售后单编号。
            long afterSaleId,
            // 声明订单明细编号。
            long orderItemId,
            // 声明订单编号。
            long orderId,
            // 声明操作账号编号。
            long actorId,
            // 声明售后业务号。
            String afterSaleNo,
            // 声明本次操作的链路追踪编号。
            String traceId
    );
}
