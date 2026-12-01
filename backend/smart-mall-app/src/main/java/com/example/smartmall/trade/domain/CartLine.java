// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;

// 保存购物车行的商品展示数据购买数量实时价格库存与有效性。
public record CartLine(
        // 声明商品编号。
        long productId,
        // 声明规格商品编号。
        long skuId,
        // 声明商品标题。
        String title,
        // 声明规格编码。
        String skuCode,
        // 按调用顺序传入Map小于固定字符串测试值、固定字符串测试值大于商品规格键值集合。
        Map<String, String> specs,
        // 声明商品封面文件编号。
        Long coverFileId,
        // 声明本行商品数量。
        int quantity,
        // 声明是否勾选结算。
        boolean selected,
        // 声明当前销售价。
        BigDecimal currentPrice,
        // 声明可用库存数量。
        long availableQuantity,
        // 声明购物车商品失效原因。
        CartItemValidity validity) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public CartLine {
        // 规格为空时保存空映射，其余情况保存只读副本，保护购物车快照。
        specs = specs == null ? Map.of() : Map.copyOf(specs);
    }

    // 判断该购物车行是否可参与结算。
    public boolean valid() {
        // 返回购物车商品失效原因等于商品行可正常结算。
        return validity == CartItemValidity.VALID;
    }
}
