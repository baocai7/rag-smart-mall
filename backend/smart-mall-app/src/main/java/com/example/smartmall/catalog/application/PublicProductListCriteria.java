// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 保存商品列表的原始筛选参数，应用层会解析并校验这些输入。
public record PublicProductListCriteria(
        // 请求中的关键字。
        String q,
        // 类目 ID。
        String categoryId,
        // 品牌名称或记录。
        String brand,
        // 最低价格筛选值。
        String minPrice,
        // 最高价格筛选值。
        String maxPrice,
        // 仅查询上架商品的标记。
        String onSaleOnly,
        // 排序规则。
        String sort,
        // 页码（从 1 开始）。
        String page,
        // 每页条数。
        String size) {
}
