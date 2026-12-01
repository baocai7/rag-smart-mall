// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 封装发货操作的发货单版本承运商和运单资料。
public record ShipFulfillmentCommand(
        // 声明发货单编号。
        String shipmentId,
        // 声明承运商编码。
        String carrierCode,
        // 声明承运商名称。
        String carrierName,
        // 声明物流运单号。
        String trackingNo,
        // 声明数据版本号。
        Integer version) {
}
