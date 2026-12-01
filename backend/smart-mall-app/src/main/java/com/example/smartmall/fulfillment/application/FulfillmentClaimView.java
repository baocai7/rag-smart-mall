// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 封装认领后发货单订单状态版本仓库和商品明细的展示结果。
public record FulfillmentClaimView(
        // 声明发货单编号。
        long shipmentId,
        // 声明发货业务号。
        String shipmentNo,
        // 声明发货状态。
        String shipmentStatus,
        // 声明订单编号。
        long orderId,
        // 声明订单状态。
        String orderStatus,
        // 声明订单版本号。
        int orderVersion,
        // 声明仓库编号。
        long warehouseId,
        // 声明仓库认领时间。
        Instant claimedAt,
        // 声明商品明细集合。
        List<Line> lines) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public FulfillmentClaimView {
        // 将商品明细集合保存为只读副本，避免调用方修改集合内容。
        lines = List.copyOf(lines);
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Line(long orderItemId, int quantity) {
    }
}
