// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 引入 CartLine，用于保存购物车行的商品展示数据购买数量实时价格库存与有效性。
import com.example.smartmall.trade.domain.CartLine;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 封装是否可以下单预览凭证有效期金额商品行及失效原因。
public record CheckoutPreviewResult(
        // 声明预览是否可用于下单。
        boolean ready,
        // 声明结算预览凭证。
        String previewToken,
        // 声明预览凭证失效时间。
        Instant expiresAt,
        // 声明收货地址编号。
        long addressId,
        // 声明商品金额合计。
        BigDecimal goodsAmount,
        // 声明运费金额。
        BigDecimal freightAmount,
        // 声明应付金额。
        BigDecimal payAmount,
        // 声明商品明细集合。
        List<CartLine> items,
        // 声明失效的结算商品及原因。
        List<InvalidLine> invalidLines) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public CheckoutPreviewResult {
        // 将商品明细集合保存为只读副本，避免调用方修改集合内容。
        items = List.copyOf(items);
        // 将失效的结算商品及原因保存为只读副本，避免调用方修改集合内容。
        invalidLines = List.copyOf(invalidLines);
    }

    // 封装不能参与本次下单的规格编号和失效原因。
    public record InvalidLine(long skuId, String code, String message) {
    }
}
