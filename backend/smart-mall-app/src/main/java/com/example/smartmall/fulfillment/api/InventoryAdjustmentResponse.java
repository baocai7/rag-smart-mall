// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 引入 InventoryAdjustment，用于保存库存调整数量版本操作者和请求摘要，供审计与幂等重放。
import com.example.smartmall.fulfillment.domain.InventoryAdjustment;

// InventoryAdjustmentResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record InventoryAdjustmentResponse(
        // 声明库存流水编号。
        String ledgerId,
        // 声明库存余额编号。
        String inventoryId,
        // 声明现存量增减值。
        int deltaOnHand,
        // 声明变更前现存量。
        int beforeOnHand,
        // 声明调整后现存量。
        int afterOnHand,
        // 声明预占库存数量。
        int reservedQuantity,
        // 声明数据版本号。
        int version,
        // 声明本次操作原因。
        String reason,
        // 声明操作账号编号。
        String actorUserId,
        // 声明本次操作的链路追踪编号。
        String traceId,
        // 声明记录创建时间。
        String createdAt) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static InventoryAdjustmentResponse from(InventoryAdjustment adjustment) {
        // 组装并返回InventoryAdjustmentResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new InventoryAdjustmentResponse(
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(adjustment.ledgerId()),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(adjustment.inventoryId()),
                // 在当前参数位置传入库存调整流水中的现存量增减值。
                adjustment.deltaOnHand(),
                // 在当前参数位置传入库存调整流水中的变更前现存量。
                adjustment.beforeOnHand(),
                // 在当前参数位置传入库存调整流水中的调整后现存量。
                adjustment.afterOnHand(),
                // 在当前参数位置传入库存调整流水中的预占库存数量。
                adjustment.reservedQuantity(),
                // 在当前参数位置传入库存调整流水中的变更后版本号。
                adjustment.afterVersion(),
                // 在当前参数位置传入库存调整流水中的本次操作原因。
                adjustment.reason(),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(adjustment.actorUserId()),
                // 在当前参数位置传入库存调整流水中的本次操作的链路追踪编号。
                adjustment.traceId(),
                // 在当前参数位置传入记录创建时间的文本表示。
                adjustment.createdAt().toString());
    }
}
