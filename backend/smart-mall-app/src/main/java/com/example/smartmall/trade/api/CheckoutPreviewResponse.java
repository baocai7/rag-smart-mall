// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 引入 ApiPaths，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 CheckoutPreviewResult，用于封装是否可以下单预览凭证有效期金额商品行及失效原因。
import com.example.smartmall.trade.application.CheckoutPreviewResult;
// 引入 CartLine，用于保存购物车行的商品展示数据购买数量实时价格库存与有效性。
import com.example.smartmall.trade.domain.CartLine;
// 使用 JsonInclude 解析或生成 JSON 数据。
import com.fasterxml.jackson.annotation.JsonInclude;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Collectors 保存集合可选结果或处理编码。
import java.util.stream.Collectors;

// 按 JsonInclude 声明本字段或方法的框架约束。
@JsonInclude(JsonInclude.Include.ALWAYS)
// CheckoutPreviewResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record CheckoutPreviewResponse(
        // 声明预览是否可用于下单。
        boolean ready,
        // 声明结算预览凭证。
        String previewToken,
        // 声明预览凭证失效时间。
        Instant expiresAt,
        // 声明收货地址编号。
        String addressId,
        // 声明商品金额合计。
        String goodsAmount,
        // 声明运费金额。
        String freightAmount,
        // 声明应付金额。
        String payAmount,
        // 声明商品明细集合。
        List<Item> items,
        // 声明失效的结算商品及原因。
        List<InvalidLine> invalidLines) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static CheckoutPreviewResponse from(CheckoutPreviewResult result) {
        // 组装并返回CheckoutPreviewResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new CheckoutPreviewResponse(
                // 在当前参数位置传入本次处理结果中的预览是否可用于下单。
                result.ready(),
                // 在当前参数位置传入本次处理结果中的结算预览凭证。
                result.previewToken(),
                // 在当前参数位置传入本次处理结果中的预览凭证失效时间。
                result.expiresAt(),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(result.addressId()),
                // 在当前参数位置传入商品金额合计的文本表示。
                result.goodsAmount().toPlainString(),
                // 在当前参数位置传入运费金额的文本表示。
                result.freightAmount().toPlainString(),
                // 在当前参数位置传入应付金额的文本表示。
                result.payAmount().toPlainString(),
                // 在当前参数位置传入按声明方法逐项转换result.items().stream().map(Item数据。
                result.items().stream().map(Item::from).toList(),
                // 在当前参数位置传入按声明方法逐项转换result.invalidLines().stream().map(InvalidLine数据。
                result.invalidLines().stream().map(InvalidLine::from).toList());
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Item(
            // 声明商品编号。
            String productId,
            // 声明规格商品编号。
            String skuId,
            // 声明商品标题。
            String title,
            // 声明商品封面地址。
            String cover,
            // 声明用于展示的规格文本。
            String specsText,
            // 声明下单单价。
            String unitPrice,
            // 声明本行商品数量。
            int quantity,
            // 声明金额。
            String amount,
            // 声明可用库存数量。
            long availableQuantity,
            // 声明购物车商品失效原因。
            String validity) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static Item from(CartLine line) {
            // 准备金额：当前商品明细中的当前销售价。
            BigDecimal amount = line.currentPrice()
                    // 用精确十进制单价乘商品数量，计算该行金额。
                    .multiply(BigDecimal.valueOf(line.quantity()));
            // 准备用于展示的规格文本：逐个取得映射中的业务键与对应数量所得结果。
            String specsText = line.specs().entrySet().stream()
                    // 把上游每项数据转换为当前需要的字段或业务对象。
                    .map(entry -> entry.getKey() + ": " + entry.getValue())
                    // 在当前参数位置传入按声明的分隔符连接规格值或受控 SQL 条件。
                    .collect(Collectors.joining(" / "));
            // 组装并返回当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            return new Item(
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(line.productId()),
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(line.skuId()),
                    // 在当前参数位置传入当前商品明细中的商品标题。
                    line.title(),
                    // 封面文件编号为空时返回空封面，否则通过文件读取接口构造封面地址。
                    line.coverFileId() == null
                            // 按当前表达式继续组合固定文本“”。
                            ? ""
                            // 按当前表达式继续组合统一 API 路径前缀加固定文本“/files/”。
                            : ApiPaths.BASE + "/files/"
                                    // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数加固定文本“/content”。
                                    + Long.toUnsignedString(line.coverFileId()) + "/content",
                    // 在当前参数位置传入用于展示的规格文本。
                    specsText,
                    // 在当前参数位置传入当前销售价的文本表示。
                    line.currentPrice().toPlainString(),
                    // 在当前参数位置传入当前商品明细中的本行商品数量。
                    line.quantity(),
                    // 在当前参数位置传入金额的文本表示。
                    amount.toPlainString(),
                    // 在当前参数位置传入当前商品明细中的可用库存数量。
                    line.availableQuantity(),
                    // 按商品规格与库存状态确定购物车行失效原因。
                    line.validity().name());
        }
    }

    // 封装不能参与本次下单的规格编号和失效原因。
    public record InvalidLine(
            // 声明购物车条目编号。
            String cartLineId,
            // 声明规格商品编号。
            String skuId,
            // 声明外部传入的状态编码。
            String code,
            // 声明对外返回的错误说明。
            String message) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static InvalidLine from(CheckoutPreviewResult.InvalidLine invalidLine) {
            // 准备规格商品编号：编号的无符号文本，避免前端直接接收大整数。
            String skuId = Long.toUnsignedString(invalidLine.skuId());
            // 组装并返回不能参与本次下单的规格编号和失效原因。
            return new InvalidLine(skuId, skuId, invalidLine.code(), invalidLine.message());
        }
    }
}
