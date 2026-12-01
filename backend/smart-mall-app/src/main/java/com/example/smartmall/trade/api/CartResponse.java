// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 引入 CartLine，用于保存购物车行的商品展示数据购买数量实时价格库存与有效性。
import com.example.smartmall.trade.domain.CartLine;
// 引入 CartSnapshot，用于保存购物车商品行及重新汇总后的数量金额和勾选状态。
import com.example.smartmall.trade.domain.CartSnapshot;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;

// CartResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record CartResponse(
        // 声明商品明细集合。
        List<Item> items,
        // 声明购物车汇总信息。
        Summary summary) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    public static CartResponse from(CartSnapshot cart) {
        // 准备商品明细集合：按声明方法逐项转换cart.items().stream().map(Item数据。
        List<Item> items = cart.items().stream().map(Item::from).toList();
        // 累计购物车所有商品行数量，作为页面总数量展示。
        int totalQuantity = cart.items().stream().mapToInt(CartLine::quantity).sum();
        // 从购物车条目中过滤已勾选行，后续汇总其商品数量。
        int selectedQuantity = cart.items().stream()
                // 仅保留满足此处业务条件的元素。
                .filter(CartLine::selected)
                // 把每项购物车商品数量映射为整数，供后续汇总数量。
                .mapToInt(CartLine::quantity)
                // 把前面各商品数量相加，得到购物车汇总数量。
                .sum();
        // 仅累加已勾选且有效商品的当前单价乘数量，作为可结算金额。
        BigDecimal selectedAmount = cart.items().stream()
                // 仅保留满足此处业务条件的元素。
                .filter(line -> line.selected() && line.valid())
                // 把上游每项数据转换为当前需要的字段或业务对象。
                .map(line -> line.currentPrice().multiply(BigDecimal.valueOf(line.quantity())))
                // 把每项金额累计为本次商品总金额。
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        // 检查已勾选商品中是否存在失效条目，决定是否提示用户处理结算冲突。
        boolean hasInvalidSelectedItems = cart.items().stream()
                // 检查是否存在已勾选但无效的条目，供结算入口提示冲突。
                .anyMatch(line -> line.selected() && !line.valid());
        // 组装并返回CartResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new CartResponse(items, new Summary(
                // 在当前参数位置传入商品明细集合中的每页条数。
                items.size(),
                // 在当前参数位置传入购物车商品总数量。
                totalQuantity,
                // 在当前参数位置传入勾选有效商品数量。
                selectedQuantity,
                // 在当前参数位置传入勾选有效商品金额的文本表示。
                selectedAmount.toPlainString(),
                // 在当前参数位置传入是否存在勾选的失效商品。
                hasInvalidSelectedItems));
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Item(
            // 声明商品编号。
            String productId,
            // 声明规格商品编号。
            String skuId,
            // 声明商品标题。
            String title,
            // 声明规格编码。
            String skuCode,
            // 按调用顺序传入Map小于固定字符串测试值、固定字符串测试值大于商品规格键值集合。
            Map<String, String> specs,
            // 声明商品封面地址。
            String cover,
            // 声明本行商品数量。
            int quantity,
            // 声明是否勾选结算。
            boolean selected,
            // 声明当前销售价。
            String currentPrice,
            // 声明可用库存数量。
            long availableQuantity,
            // 声明明细金额。
            String lineAmount,
            // 声明是否可参与结算。
            boolean valid,
            // 声明购物车商品失效原因。
            String validity) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static Item from(CartLine line) {
            // 准备明细金额：当前商品明细中的当前销售价。
            BigDecimal lineAmount = line.currentPrice()
                    // 用精确十进制单价乘商品数量，计算该行金额。
                    .multiply(BigDecimal.valueOf(line.quantity()));
            // 组装并返回当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            return new Item(
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(line.productId()),
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(line.skuId()),
                    // 在当前参数位置传入当前商品明细中的商品标题。
                    line.title(),
                    // 在当前参数位置传入当前商品明细中的规格编码。
                    line.skuCode(),
                    // 在当前参数位置传入当前商品明细中的商品规格键值集合。
                    line.specs(),
                    // 封面文件编号为空时返回空封面，否则通过文件读取接口构造封面地址。
                    line.coverFileId() == null
                            // 按当前表达式继续组合固定文本“”。
                            ? ""
                            // 按当前表达式继续组合固定文本“/api/v1/files/”。
                            : "/api/v1/files/"
                                    // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数。
                                    + Long.toUnsignedString(line.coverFileId())
                                    // 按当前表达式继续组合固定文本“/content”。
                                    + "/content",
                    // 在当前参数位置传入当前商品明细中的本行商品数量。
                    line.quantity(),
                    // 在当前参数位置传入当前商品明细中的是否勾选结算。
                    line.selected(),
                    // 在当前参数位置传入当前销售价的文本表示。
                    line.currentPrice().toPlainString(),
                    // 在当前参数位置传入当前商品明细中的可用库存数量。
                    line.availableQuantity(),
                    // 在当前参数位置传入明细金额的文本表示。
                    lineAmount.toPlainString(),
                    // 判断该购物车行是否可参与结算。
                    line.valid(),
                    // 按商品规格与库存状态确定购物车行失效原因。
                    line.validity().name());
        }
    }

    // 封装购物车数量勾选有效性及金额统计。
    public record Summary(
            // 声明购物车条目数。
            int lineCount,
            // 声明购物车商品总数量。
            int totalQuantity,
            // 声明勾选有效商品数量。
            int selectedQuantity,
            // 声明勾选有效商品金额。
            String selectedAmount,
            // 声明是否存在勾选的失效商品。
            boolean hasInvalidSelectedItems) {
    }
}
