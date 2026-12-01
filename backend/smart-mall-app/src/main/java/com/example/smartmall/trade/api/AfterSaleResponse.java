// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 引入 AfterSaleRecord，用于售后主信息退款金额商品附件与操作事件的聚合记录。
import com.example.smartmall.trade.domain.AfterSaleRecord;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// AfterSaleResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record AfterSaleResponse(
        // 声明记录编号。
        String id,
        // 声明售后业务号。
        String afterSaleNo,
        // 声明订单编号。
        String orderId,
        // 声明用户编号。
        String userId,
        // 声明售后处理类型。
        String type,
        // 声明当前状态。
        String status,
        // 声明本次操作原因。
        String reason,
        // 声明业务补充说明。
        String description,
        // 声明申请退款金额。
        BigDecimal requestedAmount,
        // 声明审核同意退款金额。
        BigDecimal approvedAmount,
        // 声明售后审核人员编号。
        String reviewedBy,
        // 声明售后审核时间。
        Instant reviewedAt,
        // 声明售后审核说明。
        String resultText,
        // 声明记录创建时间。
        Instant createdAt,
        // 声明最近更新时间。
        Instant updatedAt,
        // 声明商品明细集合。
        List<ItemResponse> items,
        // 声明售后附件文件编号集合。
        List<String> attachmentFileIds,
        // 声明事件明细集合。
        List<EventResponse> events
) {
    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record ItemResponse(
            // 声明订单明细编号。
            String orderItemId,
            // 声明本行商品数量。
            int quantity,
            // 声明金额。
            BigDecimal amount
    ) {}

    // 封装事件状态发生时间与展示说明，供时间线逐项展示。
    public record EventResponse(
            // 声明记录编号。
            String id,
            // 声明迁移前状态。
            String fromStatus,
            // 声明迁移后状态。
            String toStatus,
            // 声明操作记录说明。
            String note,
            // 声明记录创建时间。
            Instant createdAt
    ) {}

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    public static AfterSaleResponse from(AfterSaleRecord record) {
        // 准备接口商品明细列表：当前业务明细的逐项处理流。
        List<ItemResponse> itemResponses = record.items().stream()
                // 把上游每项数据转换为当前需要的字段或业务对象。
                .map(it -> new ItemResponse(
                        // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                        Long.toUnsignedString(it.orderItemId()),
                        // 在当前参数位置传入当前映射明细中的本行商品数量。
                        it.quantity(),
                        // 在此参数位置读取当前映射明细中的金额。
                        it.amount()
                ))
                // 将前面的逐项处理结果收集为列表。
                .toList();

        // 准备接口附件编号列表：当前业务明细的逐项处理流。
        List<String> attachmentResponses = record.attachmentFileIds().stream()
                // 逐项映射为把每个编号转换为无符号文本。
                .map(Long::toUnsignedString)
                // 将前面的逐项处理结果收集为列表。
                .toList();

        // 准备接口事件列表：当前业务明细的逐项处理流。
        List<EventResponse> eventResponses = record.events().stream()
                // 把上游每项数据转换为当前需要的字段或业务对象。
                .map(ev -> new EventResponse(
                        // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                        Long.toUnsignedString(ev.id()),
                        // 在当前参数位置传入按“当前售后事件中的迁移前状态等于空值”选择空值或当前售后事件中的迁移前状态的文本值。
                        ev.fromStatus() == null ? null : ev.fromStatus().name(),
                        // 在当前参数位置传入当前售后事件中的迁移后状态的文本值。
                        ev.toStatus().name(),
                        // 在当前参数位置传入当前售后事件中的操作记录说明。
                        ev.note(),
                        // 在此参数位置读取当前售后事件中的记录创建时间。
                        ev.createdAt()
                ))
                // 将前面的逐项处理结果收集为列表。
                .toList();

        // 组装并返回AfterSaleResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new AfterSaleResponse(
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(record.id()),
                // 在当前参数位置传入售后单数据中的售后业务号。
                record.afterSaleNo(),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(record.orderId()),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(record.userId()),
                // 在当前参数位置传入售后单数据中的售后处理类型的文本值。
                record.type().name(),
                // 在当前参数位置传入售后单数据中的当前状态的文本值。
                record.status().name(),
                // 在当前参数位置传入售后单数据中的本次操作原因。
                record.reason(),
                // 在当前参数位置传入售后单数据中的业务补充说明。
                record.description(),
                // 在当前参数位置传入售后单数据中的申请退款金额。
                record.requestedAmount(),
                // 在当前参数位置传入售后单数据中的审核同意退款金额。
                record.approvedAmount(),
                // 在当前参数位置传入按“售后单数据中的售后审核人员编号等于空值”选择空值或编号的无符号文本，避免前端直接接收大整数。
                record.reviewedBy() == null ? null : Long.toUnsignedString(record.reviewedBy()),
                // 在当前参数位置传入售后单数据中的售后审核时间。
                record.reviewedAt(),
                // 在当前参数位置传入售后单数据中的售后审核说明。
                record.resultText(),
                // 在当前参数位置传入售后单数据中的记录创建时间。
                record.createdAt(),
                // 在当前参数位置传入售后单数据中的最近更新时间。
                record.updatedAt(),
                // 在当前参数位置传入接口商品明细列表。
                itemResponses,
                // 在当前参数位置传入接口附件编号列表。
                attachmentResponses,
                // 在当前参数位置传入接口事件列表。
                eventResponses
        );
    }
}
