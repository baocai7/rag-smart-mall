// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入Locale，提供集合、白名单、标识或基础数据工具。
import java.util.Locale;

/** Only server-owned sort policies; caller input never becomes an Elasticsearch field/expression. */
// 服务端限定的商品排序策略，外部字符串不能直接成为ES字段名或表达式。
public enum ProductSearchSort {
    // RELEVANCE表示按相关度排序；PRICE_ASC表示按最低SKU价格升序；PRICE_DESC表示按最低SKU价格降序。
    RELEVANCE, PRICE_ASC, PRICE_DESC;

    // 把公开排序字符串映射为服务端固定枚举，未知值返回参数错误。
    public static ProductSearchSort parse(String value) {
        // 规范化去除首尾空白后的输入的首尾空白或大小写，后续按固定格式和白名单检查。
        String normalized = value == null || value.isBlank() ? "relevance" : value.trim().toLowerCase(Locale.ROOT);
        // 返回本步骤结果：把公开排序字符串映射为服务端固定枚举，未知值返回参数错误。
        return switch (normalized) {
            // 按相关度从高到低排序，同分用标识稳定顺序。
            case "relevance" -> RELEVANCE;
            // 按最低SKU价格升序，同价继续按相关度排序。
            case "price_asc" -> PRICE_ASC;
            // 按最低SKU价格降序，同价继续按相关度排序。
            case "price_desc" -> PRICE_DESC;
            // 未匹配的输入或失败原因走默认拒绝/不可用分支，不放宽当前契约。
            default -> throw new IllegalArgumentException("sort must be relevance, price_asc, or price_desc.");
        };
    }
}
