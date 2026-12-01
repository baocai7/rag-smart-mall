// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 保存商品列表的原始筛选参数，应用层会解析并校验这些输入。
public record AdminProductListCriteria(
        // 请求中的关键字。
        String q,
        // 类目 ID。
        String categoryId,
        // 状态。
        String status,
        // 页码（从 1 开始）。
        String page,
        // 每页条数。
        String size) {
}
