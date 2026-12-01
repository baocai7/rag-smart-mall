// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 封装仓库编码名称区域及启用状态。
public record WarehouseSummary(
        // 声明记录编号。
        long id,
        // 声明外部传入的状态编码。
        String code,
        // 声明名称。
        String name,
        // 声明仓库区域编码。
        String regionCode,
        // 声明当前状态。
        String status) {
}
