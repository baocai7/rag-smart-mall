// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 引入 FulfillmentQueueView，用于封装脱敏收件信息和待履约商品组成的队列分页视图。
import com.example.smartmall.fulfillment.application.FulfillmentQueueView;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// FulfillmentQueuePageResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record FulfillmentQueuePageResponse(
        // 声明商品明细集合。
        List<Item> items,
        // 声明符合筛选条件的总数。
        long total,
        // 声明请求页码。
        int page,
        // 声明每页条数。
        int size) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static FulfillmentQueuePageResponse from(FulfillmentQueueView view) {
        // 组装并返回FulfillmentQueuePageResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new FulfillmentQueuePageResponse(
                // 在当前参数位置传入按声明方法逐项转换view.items().stream().map(Item数据。
                view.items().stream().map(Item::from).toList(),
                // 在当前参数位置传入view中的符合筛选条件的总数。
                view.total(),
                // 在当前参数位置传入view中的请求页码。
                view.page(),
                // 在当前参数位置传入view中的每页条数。
                view.size());
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Item(
            // 声明订单编号。
            String orderId,
            // 声明订单业务号。
            String orderNo,
            // 声明当前状态。
            String status,
            // 声明支付成功时间。
            String paidAt,
            // 声明记录创建时间。
            String createdAt,
            // 声明数据版本号。
            int version,
            // 接收 warehouse，作为当前调用或记录的数据。
            Warehouse warehouse,
            // 声明收货人展示信息。
            Recipient recipient,
            // 声明商品明细集合。
            List<Line> lines) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static Item from(FulfillmentQueueView.Item item) {
            // 组装并返回当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            return new Item(
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(item.orderId()),
                    // 在当前参数位置传入当前商品明细中的订单业务号。
                    item.orderNo(),
                    // 在当前参数位置传入当前商品明细中的当前状态。
                    item.status(),
                    // 在当前参数位置传入支付成功时间的文本表示。
                    item.paidAt().toString(),
                    // 在当前参数位置传入记录创建时间的文本表示。
                    item.createdAt().toString(),
                    // 在当前参数位置传入当前商品明细中的数据版本号。
                    item.version(),
                    // 在此参数位置构造封装仓库编号编码和名称的展示字段。
                    new Warehouse(
                            // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                            Long.toUnsignedString(item.warehouse().id()),
                            // 在当前参数位置传入当前商品明细中的外部传入的状态编码。
                            item.warehouse().code(),
                            // 在当前参数位置传入由当前商品明细、名称组成的当前调用数据。
                            item.warehouse().name()),
                    // 在此参数位置构造封装脱敏后的收货人联系电话和地址展示字段。
                    new Recipient(
                            // 在当前参数位置传入当前商品明细中的收货人显示值。
                            item.recipient().receiver(),
                            // 在当前参数位置传入当前商品明细中的联系电话显示值。
                            item.recipient().phone(),
                            // 在当前参数位置传入当前商品明细中的省级区划编码。
                            item.recipient().provinceCode(),
                            // 在当前参数位置传入当前商品明细中的市级区划编码。
                            item.recipient().cityCode(),
                            // 在当前参数位置传入当前商品明细中的区县区划编码。
                            item.recipient().districtCode(),
                            // 在当前参数位置传入当前商品明细中的详细地址显示值。
                            item.recipient().detail()),
                    // 在当前参数位置传入按声明方法逐项转换item.lines().stream().map(Line数据。
                    item.lines().stream().map(Line::from).toList());
        }
    }

    // 封装仓库编号编码和名称的展示字段。
    public record Warehouse(String id, String code, String name) {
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
            String orderItemId,
            // 声明规格商品编号。
            String skuId,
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

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static Line from(FulfillmentQueueView.Line line) {
            // 组装并返回当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            return new Line(
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(line.orderItemId()),
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(line.skuId()),
                    // 在当前参数位置传入当前商品明细中的规格编码。
                    line.skuCode(),
                    // 在当前参数位置传入当前商品明细中的商品标题。
                    line.title(),
                    // 在当前参数位置传入当前商品明细中的商品规格 JSON。
                    line.specJson(),
                    // 在当前参数位置传入当前商品明细中的原订购数量。
                    line.orderedQuantity(),
                    // 在当前参数位置传入当前商品明细中的尚未发出的预占数量。
                    line.remainingQuantity());
        }
    }
}
