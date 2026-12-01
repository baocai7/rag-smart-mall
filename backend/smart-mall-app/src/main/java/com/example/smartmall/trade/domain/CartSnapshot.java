// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 保存购物车商品行及重新汇总后的数量金额和勾选状态。
public record CartSnapshot(List<CartLine> items) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public CartSnapshot {
        // 将商品明细集合保存为只读副本，避免调用方修改集合内容。
        items = items == null ? List.of() : List.copyOf(items);
    }

    // 构造没有商品条目的购物车快照。
    public static CartSnapshot empty() {
        // 组装并返回保存购物车商品行及重新汇总后的数量金额和勾选状态。
        return new CartSnapshot(List.of());
    }
}
