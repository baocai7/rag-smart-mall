// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 引入 FulfillmentShipmentView，用于封装发货结果及各规格库存数量前后值的展示结果。
import com.example.smartmall.fulfillment.application.FulfillmentShipmentView;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// FulfillmentShipmentResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record FulfillmentShipmentResponse(
        // 声明发货单编号。
        String shipmentId,
        // 声明发货状态。
        String shipmentStatus,
        // 声明发货单版本号。
        int shipmentVersion,
        // 声明订单编号。
        String orderId,
        // 声明订单状态。
        String orderStatus,
        // 声明订单版本号。
        int orderVersion,
        // 声明仓库编号。
        String warehouseId,
        // 声明承运商编码。
        String carrierCode,
        // 声明承运商名称。
        String carrierName,
        // 声明物流运单号。
        String trackingNo,
        // 声明交付承运商时间。
        String shippedAt,
        // 声明发货造成的库存变更列表。
        List<InventoryChange> inventoryChanges) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static FulfillmentShipmentResponse from(FulfillmentShipmentView view) {
        // 组装并返回FulfillmentShipmentResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new FulfillmentShipmentResponse(
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(view.shipmentId()),
                // 在当前参数位置传入view中的发货状态。
                view.shipmentStatus(),
                // 在当前参数位置传入view中的发货单版本号。
                view.shipmentVersion(),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(view.orderId()),
                // 解析持久化订单状态，非法值视为内部数据异常。
                view.orderStatus(),
                // 在当前参数位置传入view中的订单版本号。
                view.orderVersion(),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(view.warehouseId()),
                // 在当前参数位置传入view中的承运商编码。
                view.carrierCode(),
                // 在当前参数位置传入view中的承运商名称。
                view.carrierName(),
                // 在当前参数位置传入view中的物流运单号。
                view.trackingNo(),
                // 在当前参数位置传入交付承运商时间的文本表示。
                view.shippedAt().toString(),
                // 在当前参数位置传入按声明方法逐项转换view.inventoryChanges().stream().map(InventoryChange数据。
                view.inventoryChanges().stream().map(InventoryChange::from).toList());
    }

    // 封装发货时单规格库存数量前后值和新版本。
    public record InventoryChange(
            // 声明规格商品编号。
            String skuId,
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

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static InventoryChange from(
                // 声明单项库存变更。
                FulfillmentShipmentView.InventoryChange change) {
            // 组装并返回发货时单规格库存数量前后值和新版本。
            return new InventoryChange(
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(change.skuId()),
                    // 在当前参数位置传入单项库存变更中的本行商品数量。
                    change.quantity(),
                    // 在当前参数位置传入单项库存变更中的变更前现存量。
                    change.beforeOnHand(),
                    // 在当前参数位置传入单项库存变更中的调整后现存量。
                    change.afterOnHand(),
                    // 在当前参数位置传入单项库存变更中的变更前预占量。
                    change.beforeReserved(),
                    // 在当前参数位置传入单项库存变更中的变更后预占量。
                    change.afterReserved(),
                    // 在当前参数位置传入单项库存变更中的数据版本号。
                    change.version());
        }
    }
}
