// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 Instant 表示或计算业务时间。
import java.time.Instant;

// 封装解析完成的履约队列仓库状态支付时间和分页条件。
public record FulfillmentQueueQuery(
        // 声明仓库编号。
        Long warehouseId,
        // 声明当前状态。
        String status,
        // 声明支付时间范围下界。
        Instant paidFrom,
        // 声明支付时间范围上界。
        Instant paidTo,
        // 声明请求页码。
        int page,
        // 声明每页条数。
        int size) {
}
