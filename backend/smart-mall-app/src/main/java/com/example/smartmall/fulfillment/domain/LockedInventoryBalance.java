// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 封装事务锁定的库存余额数量及乐观版本。
public record LockedInventoryBalance(
        // 声明记录编号。
        long id,
        // 声明仓库编号。
        long warehouseId,
        // 声明规格商品编号。
        long skuId,
        // 声明现存库存数量。
        int onHandQuantity,
        // 声明预占库存数量。
        int reservedQuantity,
        // 声明数据版本号。
        int version) {
}
