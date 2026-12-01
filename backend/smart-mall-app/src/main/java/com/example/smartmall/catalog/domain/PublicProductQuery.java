// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入精确金额和数值处理。
import java.math.BigDecimal;

// 保存经过应用层解析的商品查询条件，供仓储构造参数化查询。
public record PublicProductQuery(
        // 类目 ID。
        Long categoryId,
        // 品牌名称或记录。
        String brand,
        // 最低价格筛选值。
        BigDecimal minPrice,
        // 最高价格筛选值。
        BigDecimal maxPrice,
        // 排序规则。
        Sort sort,
        // 页码（从 1 开始）。
        int page,
        // 每页条数。
        int size) {

    // 定义公开目录允许的默认、价格升序与价格降序排序。
    public enum Sort {
        // 传入CATALOG。
        CATALOG,
        // 传入PRICE_ASC。
        PRICE_ASC,
        // 传入PRICE_DESC。
        PRICE_DESC
    }
}
