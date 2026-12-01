// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 保存经过应用层解析的商品查询条件，供仓储构造参数化查询。
public record ManagedProductQuery(
        // 管理端关键字。
        String keyword,
        // 类目 ID。
        Long categoryId,
        // 状态。
        Status status,
        // 页码（从 1 开始）。
        int page,
        // 每页条数。
        int size) {

    // 定义管理端可筛选的四种商品状态。
    public enum Status {
        // 传入商品草稿状态。
        DRAFT,
        // 传入商品待审核状态。
        PENDING_REVIEW,
        // 传入商品已上架状态。
        ON_SALE,
        // 传入商品已下架状态。
        OFF_SALE
    }
}
