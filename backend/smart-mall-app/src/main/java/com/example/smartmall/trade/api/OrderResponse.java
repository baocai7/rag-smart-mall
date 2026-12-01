// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 引入 OwnedAddressPlaintext，用于已解密或脱敏的收件人电话与地址展示字段。
import com.example.smartmall.auth.application.UserAddressService.OwnedAddressPlaintext;
// 引入 ShipmentTimelineView，用于封装订单详情所需的物流承运商运单与时间线视图。
import com.example.smartmall.fulfillment.application.ShipmentTimelineView;
// 引入 PlacedOrder，用于汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
import com.example.smartmall.trade.domain.PlacedOrder;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// OrderResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record OrderResponse(
        // 声明记录编号。
        String id,
        // 声明订单业务号。
        String orderNo,
        // 声明用户编号。
        String userId,
        // 声明当前状态。
        String status,
        // 声明记录创建时间。
        String createdAt,
        // 声明最近更新时间。
        String updatedAt,
        // 声明用户订单备注。
        String remark,
        // 声明商品金额合计。
        String goodsAmount,
        // 声明运费金额。
        String freightAmount,
        // 声明应付金额。
        String payAmount,
        // 声明订单收货地址快照。
        AddressSnapshot addressSnapshot,
        // 声明商品明细集合。
        List<Item> items,
        // 声明订单状态时间线。
        List<TimelineEvent> timeline,
        // 声明发货单数据。
        Shipment shipment,
        // 声明防止重复处理的幂等键。
        String idempotencyKey) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static OrderResponse from(
            // 声明订单数据。
            PlacedOrder order,
            // 声明收货地址数据。
            OwnedAddressPlaintext address,
            // 声明面向顾客的物流时间线。
            ShipmentTimelineView shipmentTimeline) {
        // 组装并返回OrderResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new OrderResponse(
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(order.id()),
                // 在当前参数位置传入订单数据中的订单业务号。
                order.orderNo(),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(order.userId()),
                // 在当前参数位置传入订单数据中的当前状态。
                order.status(),
                // 在当前参数位置传入记录创建时间的文本表示。
                order.createdAt().toString(),
                // 在当前参数位置传入最近更新时间的文本表示。
                order.updatedAt().toString(),
                // 在当前参数位置传入按“订单数据中的用户订单备注等于空值”选择固定文本“”或订单数据中的用户订单备注。
                order.remark() == null ? "" : order.remark(),
                // 在当前参数位置传入商品金额合计的文本表示。
                order.goodsAmount().toPlainString(),
                // 在当前参数位置传入运费金额的文本表示。
                order.freightAmount().toPlainString(),
                // 在当前参数位置传入应付金额的文本表示。
                order.payAmount().toPlainString(),
                // 在此参数位置构造封装订单收货人联系电话区划和详细地址的展示快照。
                new AddressSnapshot(
                        // 在当前参数位置传入收货地址数据中的收货人显示值。
                        address.receiver(),
                        // 在当前参数位置传入收货地址数据中的联系电话显示值。
                        address.phone(),
                        // 在当前参数位置传入收货地址数据中的省份名称。
                        address.province(),
                        // 在当前参数位置传入收货地址数据中的城市名称。
                        address.city(),
                        // 在当前参数位置传入收货地址数据中的区县名称。
                        address.district(),
                // 在当前参数位置传入收货地址数据中的详细地址显示值。
                address.detail()),
                // 在当前参数位置传入按声明方法逐项转换order.items().stream().map(Item数据。
                order.items().stream().map(Item::from).toList(),
                // 在当前参数位置传入按声明方法逐项转换order.timeline().stream().map(TimelineEvent数据。
                order.timeline().stream().map(TimelineEvent::from).toList(),
                // 将业务对象映射为接口传输结构。
                Shipment.from(shipmentTimeline),
                // 在当前参数位置传入订单数据中的防止重复处理的幂等键。
                order.idempotencyKey());
    }

    // 封装订单收货人联系电话区划和详细地址的展示快照。
    public record AddressSnapshot(
            // 声明收货人显示值。
            String receiver,
            // 声明联系电话显示值。
            String phone,
            // 声明省份名称。
            String province,
            // 声明城市名称。
            String city,
            // 声明区县名称。
            String district,
            // 声明详细地址显示值。
            String detail) {
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Item(
            // 声明商品编号。
            String productId,
            // 声明规格商品编号。
            String skuId,
            // 声明商品标题。
            String title,
            // 声明商品封面地址。
            String cover,
            // 声明用于展示的规格文本。
            String specsText,
            // 声明下单单价。
            String unitPrice,
            // 声明本行商品数量。
            int quantity,
            // 声明金额。
            String amount) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        static Item from(PlacedOrder.Item item) {
            // 组装并返回当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            return new Item(
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(item.productId()),
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(item.skuId()),
                    // 在当前参数位置传入当前商品明细中的商品标题。
                    item.title(),
                    // 在当前参数位置传入当前商品明细中的商品封面地址。
                    item.cover(),
                    // 把规格 JSON 转成页面可读的规格说明。
                    item.specsText(),
                    // 在当前参数位置传入下单单价的文本表示。
                    item.unitPrice().toPlainString(),
                    // 在当前参数位置传入当前商品明细中的本行商品数量。
                    item.quantity(),
                    // 在当前参数位置传入金额的文本表示。
                    item.amount().toPlainString());
        }
    }

    // 封装事件状态发生时间与展示说明，供时间线逐项展示。
    public record TimelineEvent(
            // 声明当前状态。
            String status,
            // 声明供页面展示的事件说明。
            String label,
            // 声明事件发生时间。
            String at,
            // 声明本次通过鉴权的操作者。
            String actor) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static TimelineEvent from(PlacedOrder.StatusEvent event) {
            // 组装并返回事件状态发生时间与展示说明，供时间线逐项展示。
            return new TimelineEvent(
                    // 在当前参数位置传入本次事件数据中的当前状态。
                    event.status(),
                    // 在当前参数位置传入本次事件数据中的供页面展示的事件说明。
                    event.label(),
                    // 在当前参数位置传入事件发生时间的文本表示。
                    event.at().toString(),
                    // 在当前参数位置传入本次事件数据中的本次通过鉴权的操作者。
                    event.actor());
        }
    }

    // 封装订单页面的承运商运单与顾客可见物流时间线。
    public record Shipment(
            // 声明承运商展示名称。
            String company,
            // 声明物流运单号。
            String trackingNo,
            // 声明事件明细集合。
            List<TimelineEvent> events) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static Shipment from(ShipmentTimelineView view) {
            // view未找到或未提供时进入错误或缺省处理。
            if (view == null) {
                // 该输入或查询没有可返回的有效值，返回空值。
                return null;
            }
            // 组装并返回订单页面的承运商运单与顾客可见物流时间线。
            return new Shipment(
                    // 在当前参数位置传入view中的承运商展示名称。
                    view.company(),
                    // 在当前参数位置传入view中的物流运单号。
                    view.trackingNo(),
                    // 在此参数位置读取当前业务明细的逐项处理流。
                    view.events().stream()
                            // 把上游每项数据转换为当前需要的字段或业务对象。
                            .map(event -> new TimelineEvent(
                                    // 在当前参数位置传入本次事件数据中的当前状态。
                                    event.status(),
                                    // 在当前参数位置传入本次事件数据中的供页面展示的事件说明。
                                    event.label(),
                                    // 在当前参数位置传入事件发生时间的文本表示。
                                    event.at().toString(),
                                    // 在当前参数位置传入本次事件数据中的事件来源标识。
                                    event.source()))
                            // 将前面的逐项处理结果收集为列表。
                            .toList());
        }
    }
}
