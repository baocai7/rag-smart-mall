// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 定义授权仓库待履约分组与商品明细的分页查询的数据访问契约。
public interface FulfillmentQueueRepository {

    // 按授权仓库筛选仍有待履约预占的订单分组。
    FulfillmentQueuePage findQueue(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、已解析的仓储查询条件。
            WarehouseAccessScope scope, FulfillmentQueueQuery query);
}
