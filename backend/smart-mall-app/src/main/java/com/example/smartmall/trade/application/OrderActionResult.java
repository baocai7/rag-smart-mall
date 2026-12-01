// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 使用 Instant 表示或计算业务时间。
import java.time.Instant;

// 封装订单操作后的状态版本原因时间及重放标记。
public record OrderActionResult(
        // 声明订单编号。
        long orderId,
        // 声明当前状态。
        String status,
        // 声明数据版本号。
        int version,
        // 声明订单取消原因。
        String cancelReason,
        // 声明确认收货时间。
        Instant completedAt,
        // 声明是否重放此前的处理结果。
        boolean replayed) {
}
