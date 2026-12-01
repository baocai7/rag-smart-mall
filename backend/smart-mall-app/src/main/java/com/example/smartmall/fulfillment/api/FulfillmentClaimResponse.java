// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 引入 FulfillmentClaimView，用于封装认领后发货单订单状态版本仓库和商品明细的展示结果。
import com.example.smartmall.fulfillment.application.FulfillmentClaimView;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// FulfillmentClaimResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record FulfillmentClaimResponse(
        // 声明发货单编号。
        String shipmentId,
        // 声明发货业务号。
        String shipmentNo,
        // 声明发货状态。
        String shipmentStatus,
        // 声明订单编号。
        String orderId,
        // 声明订单状态。
        String orderStatus,
        // 声明订单版本号。
        int orderVersion,
        // 声明仓库编号。
        String warehouseId,
        // 声明仓库认领时间。
        String claimedAt,
        // 声明商品明细集合。
        List<Line> lines) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static FulfillmentClaimResponse from(FulfillmentClaimView view) {
        // 组装并返回FulfillmentClaimResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new FulfillmentClaimResponse(
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(view.shipmentId()),
                // 按发货单编号生成可读业务号。
                view.shipmentNo(),
                // 在当前参数位置传入view中的发货状态。
                view.shipmentStatus(),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(view.orderId()),
                // 解析持久化订单状态，非法值视为内部数据异常。
                view.orderStatus(),
                // 在当前参数位置传入view中的订单版本号。
                view.orderVersion(),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(view.warehouseId()),
                // 在当前参数位置传入仓库认领时间的文本表示。
                view.claimedAt().toString(),
                // 在当前参数位置传入按声明方法逐项转换view.lines().stream().map(Line数据。
                view.lines().stream().map(Line::from).toList());
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Line(String orderItemId, int quantity) {
        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static Line from(FulfillmentClaimView.Line line) {
            // 组装并返回当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            return new Line(Long.toUnsignedString(line.orderItemId()), line.quantity());
        }
    }
}
