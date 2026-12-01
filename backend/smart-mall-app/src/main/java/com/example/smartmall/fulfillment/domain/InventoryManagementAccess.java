// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

/** Current database authorization; authentication caches do not grant warehouse scope. */
// 从数据库读取当前库存管理授权与仓库范围的端口。
public interface InventoryManagementAccess {
    // 依据有效账号角色与权限计算当前仓库访问范围。
    Optional<WarehouseAccessScope> findCurrentScope(long userId);
}
