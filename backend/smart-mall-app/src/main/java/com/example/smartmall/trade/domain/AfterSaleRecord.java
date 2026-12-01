// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 售后主信息退款金额商品附件与操作事件的聚合记录。
public record AfterSaleRecord(
        // 声明记录编号。
        long id,
        // 声明售后业务号。
        String afterSaleNo,
        // 声明订单编号。
        long orderId,
        // 声明用户编号。
        long userId,
        // 声明售后处理类型。
        AfterSaleType type,
        // 声明当前状态。
        AfterSaleStatus status,
        // 声明本次操作原因。
        String reason,
        // 声明业务补充说明。
        String description,
        // 声明申请退款金额。
        BigDecimal requestedAmount,
        // 声明审核同意退款金额。
        BigDecimal approvedAmount,
        // 声明售后审核人员编号。
        Long reviewedBy,
        // 声明售后审核时间。
        Instant reviewedAt,
        // 声明售后审核说明。
        String resultText,
        // 声明数据版本号。
        int version,
        // 声明记录创建时间。
        Instant createdAt,
        // 声明最近更新时间。
        Instant updatedAt,
        // 声明商品明细集合。
        List<AfterSaleItemRecord> items,
        // 声明售后附件文件编号集合。
        List<Long> attachmentFileIds,
        // 声明事件明细集合。
        List<AfterSaleEventRecord> events
) {
    // 封装售后单涉及的订单明细数量和退款金额。
    public record AfterSaleItemRecord(
            // 声明售后单编号。
            long afterSaleId,
            // 声明订单明细编号。
            long orderItemId,
            // 声明本行商品数量。
            int quantity,
            // 声明金额。
            BigDecimal amount
    ) {}

    // 封装售后状态变迁和操作者说明时间。
    public record AfterSaleEventRecord(
            // 声明记录编号。
            long id,
            // 声明售后单编号。
            long afterSaleId,
            // 声明迁移前状态。
            AfterSaleStatus fromStatus,
            // 声明迁移后状态。
            AfterSaleStatus toStatus,
            // 声明操作账号编号。
            Long actorUserId,
            // 声明操作记录说明。
            String note,
            // 声明本次操作的链路追踪编号。
            String traceId,
            // 声明记录创建时间。
            Instant createdAt
    ) {}
}
