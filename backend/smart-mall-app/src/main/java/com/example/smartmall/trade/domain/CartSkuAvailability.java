// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;

// 封装购物车写入前检查的商品规格可售状态与当前可用数量。
public record CartSkuAvailability(
        // 声明规格商品编号。
        long skuId,
        // 声明当前销售价。
        BigDecimal currentPrice,
        // 声明可用库存数量。
        long availableQuantity,
        // 声明商品是否可售。
        boolean productSellable,
        // 声明规格是否已启用。
        boolean skuEnabled) {

    // 判断商品与规格是否都处于可售状态。
    public boolean sellable() {
        // 返回商品是否可售，且规格是否已启用。
        return productSellable && skuEnabled;
    }
}
