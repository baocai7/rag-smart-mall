// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 引入 ShipmentEvent，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentEvent;

// 封装物流事件记录和幂等重放标记。
public record ShipmentEventResult(ShipmentEvent event, boolean replayed) {
}
