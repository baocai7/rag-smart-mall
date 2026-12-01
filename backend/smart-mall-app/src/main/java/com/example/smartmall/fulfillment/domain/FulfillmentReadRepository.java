// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 定义授权仓库列表、库存余额和库存流水分页查询的数据访问契约。
public interface FulfillmentReadRepository {

    // 按当前仓库访问范围读取仓库列表。
    List<WarehouseSummary> findWarehouses(WarehouseAccessScope scope);

    // 按仓库范围和筛选条件分页读取库存余额。
    InventoryBalancePage findInventory(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、已解析的仓储查询条件。
            WarehouseAccessScope scope, InventorySearchQuery query);

    // 检查库存余额是否位于当前账号可读的仓库范围。
    boolean canReadInventory(WarehouseAccessScope scope, long inventoryId);

    // 按仓库范围分页读取指定库存的变更流水。
    InventoryLedgerPage findInventoryLedger(
            // 按调用顺序传入本次鉴权得到的仓库访问范围、库存余额编号、请求页码、每页条数。
            WarehouseAccessScope scope, long inventoryId, int page, int size);
}
