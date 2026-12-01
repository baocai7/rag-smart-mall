// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 封装接口原始库存列表筛选与分页文本。
public record InventoryListCriteria(
        // 声明仓库编号。
        String warehouseId,
        // 声明规格商品编号。
        String skuId,
        // 声明搜索关键字。
        String q,
        // 声明请求页码。
        String page,
        // 声明每页条数。
        String size) {
}
