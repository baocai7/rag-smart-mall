// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 定义授权库存锁定、现存量版本更新及幂等调整流水读写的数据访问契约。
public interface InventoryAdjustmentRepository {

    // 查询该幂等键对应的历史处理记录。
    Optional<InventoryAdjustment> findByIdempotencyKey(String idempotencyKey);

    // 在当前授权仓库范围内锁定库存余额。
    Optional<LockedInventoryBalance> lockAccessibleInventory(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、库存余额编号。
            WarehouseAccessScope scope, long inventoryId);

    // 按预期版本调整现存量并保证调整后能覆盖预占量。
    boolean updateOnHand(long inventoryId, int expectedVersion, int deltaOnHand);

    // 保存库存调整前后数量版本与幂等摘要。
    void insertAdjustment(InventoryAdjustment adjustment);
}
