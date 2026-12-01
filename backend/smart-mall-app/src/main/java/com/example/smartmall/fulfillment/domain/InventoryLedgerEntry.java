// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 LocalDateTime 表示或计算业务时间。
import java.time.LocalDateTime;

// 封装一笔库存变更的业务原因数量前后值操作者和时间。
public record InventoryLedgerEntry(
        // 声明记录编号。
        long id,
        // 声明订单编号。
        Long orderId,
        // 声明库存流水业务类型。
        String businessType,
        // 声明现存量增减值。
        int deltaOnHand,
        // 声明预占量增减值。
        int deltaReserved,
        // 声明变更前现存量。
        int beforeOnHand,
        // 声明调整后现存量。
        int afterOnHand,
        // 声明变更前预占量。
        int beforeReserved,
        // 声明变更后预占量。
        int afterReserved,
        // 声明本次操作原因。
        String reason,
        // 声明操作账号编号。
        Long actorUserId,
        // 声明本次操作的链路追踪编号。
        String traceId,
        // 声明记录创建时间。
        LocalDateTime createdAt) {
}
