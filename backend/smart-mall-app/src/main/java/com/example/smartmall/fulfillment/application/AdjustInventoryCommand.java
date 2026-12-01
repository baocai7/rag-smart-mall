// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 封装库存调整的编号数量版本原因与幂等键。
public record AdjustInventoryCommand(
        // 声明库存余额编号。
        String inventoryId,
        // 声明现存量增减值。
        Integer deltaOnHand,
        // 声明数据版本号。
        Integer version,
        // 声明本次操作原因。
        String reason,
        // 声明防止重复处理的幂等键。
        String idempotencyKey) {
}
