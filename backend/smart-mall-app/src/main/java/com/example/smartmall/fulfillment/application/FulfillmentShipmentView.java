// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 封装发货结果及各规格库存数量前后值的展示结果。
public record FulfillmentShipmentView(
        // 声明发货单编号。
        long shipmentId,
        // 声明发货状态。
        String shipmentStatus,
        // 声明发货单版本号。
        int shipmentVersion,
        // 声明订单编号。
        long orderId,
        // 声明订单状态。
        String orderStatus,
        // 声明订单版本号。
        int orderVersion,
        // 声明仓库编号。
        long warehouseId,
        // 声明承运商编码。
        String carrierCode,
        // 声明承运商名称。
        String carrierName,
        // 声明物流运单号。
        String trackingNo,
        // 声明交付承运商时间。
        Instant shippedAt,
        // 声明发货造成的库存变更列表。
        List<InventoryChange> inventoryChanges) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public FulfillmentShipmentView {
        // 将发货造成的库存变更列表保存为只读副本，避免调用方修改集合内容。
        inventoryChanges = List.copyOf(inventoryChanges);
    }

    // 封装发货时单规格库存数量前后值和新版本。
    public record InventoryChange(
            // 声明规格商品编号。
            long skuId,
            // 声明本行商品数量。
            int quantity,
            // 声明变更前现存量。
            int beforeOnHand,
            // 声明调整后现存量。
            int afterOnHand,
            // 声明变更前预占量。
            int beforeReserved,
            // 声明变更后预占量。
            int afterReserved,
            // 声明数据版本号。
            int version) {
    }
}
