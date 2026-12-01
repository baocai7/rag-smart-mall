// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 引入 InventoryAdjustment，用于保存库存调整数量版本操作者和请求摘要，供审计与幂等重放。
import com.example.smartmall.fulfillment.domain.InventoryAdjustment;

// 封装库存调整流水和幂等重放标记。
public record InventoryAdjustmentResult(
        // 声明库存调整流水。
        InventoryAdjustment adjustment,
        // 声明是否重放此前的处理结果。
        boolean replayed) {
}
