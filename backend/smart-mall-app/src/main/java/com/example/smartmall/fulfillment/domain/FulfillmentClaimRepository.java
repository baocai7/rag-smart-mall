// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 定义仓库范围校验、待履约预占查询和认领发货单写入的数据访问契约。
public interface FulfillmentClaimRepository {

    // 检查仓库是否启用且属于当前账号的授权范围。
    boolean canAccessWarehouse(WarehouseAccessScope scope, long warehouseId);

    // 锁定并查询订单与仓库分组是否已被认领。
    Optional<Long> findExistingClaim(long orderId, long warehouseId);

    // 按订单仓库分组汇总仍待发货的预占商品明细。
    List<FulfillmentClaim.Line> findOutstandingLines(long orderId, long warehouseId);

    // 保存认领发货单及其商品明细。
    void insertClaim(FulfillmentClaim claim);
}
