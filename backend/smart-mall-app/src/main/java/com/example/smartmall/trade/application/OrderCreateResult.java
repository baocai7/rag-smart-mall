// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 引入 PlacedOrder，用于汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
import com.example.smartmall.trade.domain.PlacedOrder;

// 封装下单得到的订单及幂等重放标记。
public record OrderCreateResult(PlacedOrder order, boolean replayed) {
}
