// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 LocalDateTime 表示或计算业务时间。
import java.time.LocalDateTime;

// 封装库存余额以及仓库商品规格的展示信息。
public record InventoryBalance(
        // 声明记录编号。
        long id,
        // 声明仓库编号。
        long warehouseId,
        // 声明仓库编码。
        String warehouseCode,
        // 声明仓库名称。
        String warehouseName,
        // 声明仓库启用状态。
        String warehouseStatus,
        // 声明规格商品编号。
        long skuId,
        // 声明规格编码。
        String skuCode,
        // 声明规格启用状态。
        String skuStatus,
        // 声明商品编号。
        long productId,
        // 声明商品业务号。
        String productNo,
        // 声明商品标题。
        String productTitle,
        // 声明现存库存数量。
        int onHandQuantity,
        // 声明预占库存数量。
        int reservedQuantity,
        // 声明可用库存数量。
        int availableQuantity,
        // 声明数据版本号。
        int version,
        // 声明最近更新时间。
        LocalDateTime updatedAt) {
}
