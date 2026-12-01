// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 使用 Instant 表示或计算业务时间。
import java.time.Instant;

// 封装追加物流事件的发货单类型时间地点说明和可见性。
public record AppendShipmentEventCommand(
        // 声明发货单编号。
        String shipmentId,
        // 声明物流事件类型。
        String eventType,
        // 声明物流事件发生时间。
        Instant eventTime,
        // 声明物流事件发生地点。
        String location,
        // 声明业务补充说明。
        String description,
        // 声明物流事件是否向顾客展示。
        boolean visibleToUser) {
}
