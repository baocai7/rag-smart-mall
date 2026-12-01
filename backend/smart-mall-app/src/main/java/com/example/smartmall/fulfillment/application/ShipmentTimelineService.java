// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 引入 ShipmentTimeline，用于封装承运商运单号与按时间排列的顾客可见物流事件。
import com.example.smartmall.fulfillment.domain.ShipmentTimeline;
// 引入 ShipmentTimelineRepository，用于定义最新发货单与顾客可见物流轨迹查询的数据访问契约。
import com.example.smartmall.fulfillment.domain.ShipmentTimelineRepository;
// 引入 Service，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Service;

// 将业务编排服务交给 Spring 容器管理。
@Service
// 把订单最新发货单的顾客可见物流事件转换为展示时间线。
public class ShipmentTimelineService {

    // 保存本模块持久化访问接口依赖或数据，供本类方法复用。
    private final ShipmentTimelineRepository repository;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public ShipmentTimelineService(ShipmentTimelineRepository repository) {
        // 保存构造注入的本模块持久化访问接口，供后续业务步骤复用。
        this.repository = repository;
    }

    // 读取订单最新发货单中顾客可见的物流轨迹。
    public ShipmentTimelineView findLatestForOrder(long orderId) {
        // 返回读取订单最新发货单中顾客可见的物流轨迹所得结果。
        return repository.findLatestForOrder(orderId)
                // 逐项映射为将领域数据转换为应用层展示结构的映射回调。
                .map(ShipmentTimelineService::toView)
                // 不存在可选结果时使用声明的缺省值。
                .orElse(null);
    }

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    private static ShipmentTimelineView toView(ShipmentTimeline timeline) {
        // 组装并返回订单详情所需的物流承运商运单与时间线视图。
        return new ShipmentTimelineView(
                // 在当前参数位置传入订单状态时间线中的承运商展示名称。
                timeline.company(),
                // 在当前参数位置传入订单状态时间线中的物流运单号。
                timeline.trackingNo(),
                // 在此参数位置读取当前业务明细的逐项处理流。
                timeline.events().stream()
                        // 把上游每项数据转换为当前需要的字段或业务对象。
                        .map(event -> new ShipmentTimelineView.Event(
                                // 在当前参数位置传入本次事件数据中的当前状态。
                                event.status(),
                                // 在当前参数位置传入本次事件数据中的供页面展示的事件说明。
                                event.label(),
                                // 在当前参数位置传入本次事件数据中的事件发生时间。
                                event.at(),
                                // 在当前参数位置传入本次事件数据中的事件来源标识。
                                event.source()))
                        // 将前面的逐项处理结果收集为列表。
                        .toList());
    }
}
