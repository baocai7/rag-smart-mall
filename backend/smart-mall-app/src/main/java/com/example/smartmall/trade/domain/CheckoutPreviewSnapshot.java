// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 保存预览时用户地址版本商品价格数量金额及有效期，作为后续下单的比对依据。
public record CheckoutPreviewSnapshot(
        // 声明用户编号。
        long userId,
        // 声明收货地址编号。
        long addressId,
        // 声明预览时的地址更新时间。
        Instant addressUpdatedAt,
        // 声明商品明细集合。
        List<Item> items,
        // 声明商品金额合计。
        BigDecimal goodsAmount,
        // 声明运费金额。
        BigDecimal freightAmount,
        // 声明应付金额。
        BigDecimal payAmount,
        // 声明预览凭证签发时间。
        Instant issuedAt,
        // 声明预览凭证失效时间。
        Instant expiresAt) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public CheckoutPreviewSnapshot {
        // 将商品明细集合保存为只读副本，避免调用方修改集合内容。
        items = List.copyOf(items);
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Item(
            // 声明商品编号。
            long productId,
            // 声明规格商品编号。
            long skuId,
            // 声明本行商品数量。
            int quantity,
            // 声明下单单价。
            BigDecimal unitPrice) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        public static Item from(CartLine line) {
            // 组装并返回当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            return new Item(
                    // 按调用顺序传入当前商品明细中的商品编号、当前商品明细中的规格商品编号、当前商品明细中的本行商品数量、当前商品明细中的当前销售价。
                    line.productId(), line.skuId(), line.quantity(), line.currentPrice());
        }
    }
}
