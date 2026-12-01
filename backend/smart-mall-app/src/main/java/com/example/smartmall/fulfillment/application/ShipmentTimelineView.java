// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 封装订单详情所需的物流承运商运单与时间线视图。
public record ShipmentTimelineView(
        // 声明承运商展示名称。
        String company,
        // 声明物流运单号。
        String trackingNo,
        // 声明事件明细集合。
        List<Event> events) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public ShipmentTimelineView {
        // 将事件明细集合保存为只读副本，避免调用方修改集合内容。
        events = List.copyOf(events);
    }

    // 封装事件状态发生时间与展示说明，供时间线逐项展示。
    public record Event(
            // 声明当前状态。
            String status,
            // 声明供页面展示的事件说明。
            String label,
            // 声明事件发生时间。
            Instant at,
            // 声明事件来源标识。
            String source) {
    }
}
