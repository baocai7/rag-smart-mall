// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 分别读取普通履约和模拟物流当前授权的端口。
public interface FulfillmentManagementAccess {
    // 依据有效账号角色与权限计算当前仓库访问范围。
    Optional<WarehouseAccessScope> findCurrentScope(long userId);

    // 依据模拟物流专用权限计算当前仓库访问范围。
    Optional<WarehouseAccessScope> findMockLogisticsScope(long userId);
}
