// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 引入 WarehouseSummary，用于封装仓库编码名称区域及启用状态。
import com.example.smartmall.fulfillment.domain.WarehouseSummary;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// WarehouseListResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record WarehouseListResponse(List<Item> items) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static WarehouseListResponse from(List<WarehouseSummary> warehouses) {
        // 组装并返回WarehouseListResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new WarehouseListResponse(warehouses.stream().map(Item::from).toList());
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Item(
            // 声明记录编号。
            String id,
            // 声明外部传入的状态编码。
            String code,
            // 声明名称。
            String name,
            // 声明仓库区域编码。
            String regionCode,
            // 声明当前状态。
            String status) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static Item from(WarehouseSummary warehouse) {
            // 组装并返回当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            return new Item(
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(warehouse.id()),
                    // 在当前参数位置传入warehouse中的外部传入的状态编码。
                    warehouse.code(),
                    // 在当前参数位置传入warehouse中的名称的文本值。
                    warehouse.name(),
                    // 在当前参数位置传入warehouse中的仓库区域编码。
                    warehouse.regionCode(),
                    // 在当前参数位置传入warehouse中的当前状态。
                    warehouse.status());
        }
    }
}
