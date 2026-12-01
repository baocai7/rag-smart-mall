// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入有序列表。
import java.util.List;

// 保存商品当前页数据、总数与分页信息。
public record ManagedProductPage(
        // 当前页数据。
        List<ManagedProductSummary> items,
        // 满足条件的总记录数。
        long total,
        // 页码（从 1 开始）。
        int page,
        // 每页条数。
        int size) {

    // 构造记录时复制其中的集合，防止外部修改影响已生成的目录结果。
    public ManagedProductPage {
        // 设置当前页数据：保持元素顺序的不可修改集合副本，防止调用方更改快照。
        items = List.copyOf(items);
    }
}
