// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 引入 ShipmentEventResult，用于封装物流事件记录和幂等重放标记。
import com.example.smartmall.fulfillment.application.ShipmentEventResult;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;

// ShipmentEventResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record ShipmentEventResponse(
        // 声明消息事件编号。
        String eventId,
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
        boolean visibleToUser,
        // 声明事件来源标识。
        String source,
        // 声明是否重放此前的处理结果。
        boolean replayed) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    public static ShipmentEventResponse from(ShipmentEventResult result) {
        // 准备本次事件数据：本次处理结果中的本次事件数据。
        var event = result.event();
        // 组装并返回ShipmentEventResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new ShipmentEventResponse(
                // 在当前参数位置传入指定测试账号或仓库编号的十进制文本。
                Long.toString(event.id()),
                // 在当前参数位置传入指定测试账号或仓库编号的十进制文本。
                Long.toString(event.shipmentId()),
                // 在当前参数位置传入本次事件数据中的物流事件类型。
                event.eventType(),
                // 在当前参数位置传入本次事件数据中的物流事件发生时间。
                event.eventTime(),
                // 在当前参数位置传入本次事件数据中的物流事件发生地点。
                event.location(),
                // 在当前参数位置传入本次事件数据中的业务补充说明。
                event.description(),
                // 在当前参数位置传入本次事件数据中的物流事件是否向顾客展示。
                event.visibleToUser(),
                // 在当前参数位置传入本次事件数据中的事件来源标识。
                event.source(),
                // 在当前参数位置传入本次处理结果中的是否重放此前的处理结果。
                result.replayed());
    }
}
