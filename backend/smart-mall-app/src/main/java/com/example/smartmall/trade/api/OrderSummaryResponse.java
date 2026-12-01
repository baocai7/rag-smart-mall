// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 引入 OrderSummary，用于封装订单列表使用的主信息金额与商品摘要。
import com.example.smartmall.trade.domain.OrderSummary;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// OrderSummaryResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record OrderSummaryResponse(
        // 声明记录编号。
        String id,
        // 声明订单业务号。
        String orderNo,
        // 声明当前状态。
        String status,
        // 声明记录创建时间。
        String createdAt,
        // 声明最近更新时间。
        String updatedAt,
        // 声明商品金额合计。
        String goodsAmount,
        // 声明运费金额。
        String freightAmount,
        // 声明应付金额。
        String payAmount,
        // 声明商品明细集合。
        List<OrderResponse.Item> items) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static OrderSummaryResponse from(OrderSummary summary) {
        // 组装并返回OrderSummaryResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new OrderSummaryResponse(
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(summary.id()),
                // 在当前参数位置传入购物车汇总信息中的订单业务号。
                summary.orderNo(),
                // 在当前参数位置传入购物车汇总信息中的当前状态。
                summary.status(),
                // 在当前参数位置传入记录创建时间的文本表示。
                summary.createdAt().toString(),
                // 在当前参数位置传入最近更新时间的文本表示。
                summary.updatedAt().toString(),
                // 在当前参数位置传入商品金额合计的文本表示。
                summary.goodsAmount().toPlainString(),
                // 在当前参数位置传入运费金额的文本表示。
                summary.freightAmount().toPlainString(),
                // 在当前参数位置传入应付金额的文本表示。
                summary.payAmount().toPlainString(),
                // 在当前参数位置传入按声明方法逐项转换summary.items().stream().map(OrderResponse.Item数据。
                summary.items().stream().map(OrderResponse.Item::from).toList());
    }
}
