// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 定义最新发货单与顾客可见物流轨迹查询的数据访问契约。
public interface ShipmentTimelineRepository {

    // 读取订单最新发货单中顾客可见的物流轨迹。
    Optional<ShipmentTimeline> findLatestForOrder(long orderId);
}
