// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 引入 OrderActionResult，用于封装订单操作后的状态版本原因时间及重放标记。
import com.example.smartmall.trade.application.OrderActionResult;

// OrderActionResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record OrderActionResponse(
        // 声明订单编号。
        String orderId,
        // 声明当前状态。
        String status,
        // 声明数据版本号。
        int version,
        // 声明订单取消原因。
        String cancelReason,
        // 声明确认收货时间。
        String completedAt) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static OrderActionResponse from(OrderActionResult result) {
        // 组装并返回OrderActionResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new OrderActionResponse(
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(result.orderId()),
                // 在当前参数位置传入本次处理结果中的当前状态。
                result.status(),
                // 在当前参数位置传入本次处理结果中的数据版本号。
                result.version(),
                // 在当前参数位置传入本次处理结果中的订单取消原因。
                result.cancelReason(),
                // 在当前参数位置传入按“本次处理结果中的确认收货时间等于空值”选择空值或确认收货时间的文本表示。
                result.completedAt() == null ? null : result.completedAt().toString());
    }
}
