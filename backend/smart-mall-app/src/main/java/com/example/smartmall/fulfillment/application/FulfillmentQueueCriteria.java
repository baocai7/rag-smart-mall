// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 封装接口原始履约筛选文本，交给应用服务解析。
public record FulfillmentQueueCriteria(
        // 声明仓库编号。
        String warehouseId,
        // 声明当前状态。
        String status,
        // 声明支付时间范围下界。
        String paidFrom,
        // 声明支付时间范围上界。
        String paidTo,
        // 声明请求页码。
        String page,
        // 声明每页条数。
        String size) {
}
