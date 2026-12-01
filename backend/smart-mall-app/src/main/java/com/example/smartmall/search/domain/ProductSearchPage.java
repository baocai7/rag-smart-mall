// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

/** BM25 totals are exact; kNN totals describe only its bounded candidate window. */
// 单路商品搜索分页，BM25总数精确，kNN总数只表示有界候选窗口。
public record ProductSearchPage(List<ProductSearchHit> items, long total, boolean totalIsExact,
        // 声明或传递page（页码或单路结果页）、pageSize（每页条数），保持调用参数与当前业务范围一致。
        int page, int pageSize) {
    // 创建不可变值对象时规范化输入并校验本模型的不变量，集合使用防御性副本。
    public ProductSearchPage {
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if (items == null || total < 0 || page < 1 || pageSize < 1 || items.size() > pageSize) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Product search page is invalid.");
        }
        // 将结果列表保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        items = List.copyOf(items);
    }

    // 根据页码、每页条数与当前结果总数判断是否还有下一页。
    public boolean hasNext() {
        // 返回本步骤结果：根据页码、每页条数与当前结果总数判断是否还有下一页。
        return (long) page * pageSize < total;
    }
}
