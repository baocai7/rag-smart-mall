// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 封装脱敏收件信息和待履约商品组成的队列分页视图。
public record FulfillmentQueueView(
        // 声明商品明细集合。
        List<Item> items,
        // 声明符合筛选条件的总数。
        long total,
        // 声明请求页码。
        int page,
        // 声明每页条数。
        int size) {

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Item(
            // 声明订单编号。
            long orderId,
            // 声明订单业务号。
            String orderNo,
            // 声明当前状态。
            String status,
            // 声明支付成功时间。
            Instant paidAt,
            // 声明记录创建时间。
            Instant createdAt,
            // 声明数据版本号。
            int version,
            // 接收 warehouse，作为当前调用或记录的数据。
            Warehouse warehouse,
            // 声明收货人展示信息。
            Recipient recipient,
            // 声明商品明细集合。
            List<Line> lines) {
    }

    // 封装仓库编号编码和名称的展示字段。
    public record Warehouse(long id, String code, String name) {
    }

    // 封装脱敏后的收货人联系电话和地址展示字段。
    public record Recipient(
            // 声明收货人显示值。
            String receiver,
            // 声明联系电话显示值。
            String phone,
            // 声明省级区划编码。
            String provinceCode,
            // 声明市级区划编码。
            String cityCode,
            // 声明区县区划编码。
            String districtCode,
            // 声明详细地址显示值。
            String detail) {
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Line(
            // 声明订单明细编号。
            long orderItemId,
            // 声明规格商品编号。
            long skuId,
            // 声明规格编码。
            String skuCode,
            // 声明商品标题。
            String title,
            // 声明商品规格 JSON。
            String specJson,
            // 声明原订购数量。
            int orderedQuantity,
            // 声明尚未发出的预占数量。
            int remainingQuantity) {
    }
}
