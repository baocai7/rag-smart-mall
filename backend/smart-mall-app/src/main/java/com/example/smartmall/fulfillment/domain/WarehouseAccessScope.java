// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
public record WarehouseAccessScope(long userId, boolean allWarehouses) {
}
