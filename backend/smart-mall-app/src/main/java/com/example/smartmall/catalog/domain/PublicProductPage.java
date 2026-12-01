// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入有序列表。
import java.util.List;

// 保存商品当前页数据、总数与分页信息。
public record PublicProductPage(
        // 当前页数据。
        List<PublicProductSummary> items,
        // 满足条件的总记录数。
        long total,
        // 页码（从 1 开始）。
        int page,
        // 每页条数。
        int size) {

    // 构造记录时复制其中的集合，防止外部修改影响已生成的目录结果。
    public PublicProductPage {
        // 设置当前页数据：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        items = items == null ? List.of() : List.copyOf(items);
    }
}
