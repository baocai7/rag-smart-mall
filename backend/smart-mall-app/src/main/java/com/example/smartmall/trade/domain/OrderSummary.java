// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 封装订单列表使用的主信息金额与商品摘要。
public record OrderSummary(
        // 声明记录编号。
        long id,
        // 声明订单业务号。
        String orderNo,
        // 声明当前状态。
        String status,
        // 声明记录创建时间。
        Instant createdAt,
        // 声明最近更新时间。
        Instant updatedAt,
        // 声明商品金额合计。
        BigDecimal goodsAmount,
        // 声明运费金额。
        BigDecimal freightAmount,
        // 声明应付金额。
        BigDecimal payAmount,
        // 声明商品明细集合。
        List<PlacedOrder.Item> items) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public OrderSummary {
        // 将商品明细集合保存为只读副本，避免调用方修改集合内容。
        items = List.copyOf(items);
    }
}
