// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 封装库存列表使用的仓库规格关键字与分页条件。
public record InventorySearchQuery(
        // 声明仓库编号。
        Long warehouseId,
        // 声明规格商品编号。
        Long skuId,
        // 声明清理空白后的搜索关键字。
        String keyword,
        // 声明请求页码。
        int page,
        // 声明每页条数。
        int size) {
}
