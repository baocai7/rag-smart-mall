// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 封装库存余额列表及分页总数。
public record InventoryBalancePage(
        // 声明商品明细集合。
        List<InventoryBalance> items,
        // 声明符合筛选条件的总数。
        long total,
        // 声明请求页码。
        int page,
        // 声明每页条数。
        int size) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public InventoryBalancePage {
        // 将商品明细集合保存为只读副本，避免调用方修改集合内容。
        items = items == null ? List.of() : List.copyOf(items);
    }
}
