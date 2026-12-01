// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 引入 InventoryBalance，用于封装库存余额以及仓库商品规格的展示信息。
import com.example.smartmall.fulfillment.domain.InventoryBalance;
// 引入 InventoryBalancePage，用于封装库存余额列表及分页总数。
import com.example.smartmall.fulfillment.domain.InventoryBalancePage;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// InventoryPageResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record InventoryPageResponse(
        // 声明商品明细集合。
        List<Item> items,
        // 声明符合筛选条件的总数。
        long total,
        // 声明请求页码。
        int page,
        // 声明每页条数。
        int size) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static InventoryPageResponse from(InventoryBalancePage page) {
        // 组装并返回InventoryPageResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new InventoryPageResponse(
                // 在当前参数位置传入按声明方法逐项转换page.items().stream().map(Item数据。
                page.items().stream().map(Item::from).toList(),
                // 在当前参数位置传入请求页码中的符合筛选条件的总数。
                page.total(),
                // 在当前参数位置传入请求页码中的请求页码。
                page.page(),
                // 在当前参数位置传入请求页码中的每页条数。
                page.size());
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Item(
            // 声明记录编号。
            String id,
            // 接收 warehouse，作为当前调用或记录的数据。
            Warehouse warehouse,
            // 声明规格商品信息。
            Sku sku,
            // 声明现存库存数量。
            int onHandQuantity,
            // 声明预占库存数量。
            int reservedQuantity,
            // 声明可用库存数量。
            int availableQuantity,
            // 声明数据版本号。
            int version,
            // 声明最近更新时间。
            String updatedAt) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static Item from(InventoryBalance balance) {
            // 组装并返回当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            return new Item(
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(balance.id()),
                    // 在此参数位置构造封装仓库编号编码和名称的展示字段。
                    new Warehouse(
                            // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                            Long.toUnsignedString(balance.warehouseId()),
                            // 在当前参数位置传入锁定后的库存余额中的仓库编码。
                            balance.warehouseCode(),
                            // 在当前参数位置传入锁定后的库存余额中的仓库名称。
                            balance.warehouseName(),
                            // 在当前参数位置传入锁定后的库存余额中的仓库启用状态。
                            balance.warehouseStatus()),
                    // 在此参数位置构造规格商品编号编码状态及所属商品的展示字段。
                    new Sku(
                            // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                            Long.toUnsignedString(balance.skuId()),
                            // 在当前参数位置传入锁定后的库存余额中的规格编码。
                            balance.skuCode(),
                            // 在当前参数位置传入锁定后的库存余额中的规格启用状态。
                            balance.skuStatus(),
                            // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                            Long.toUnsignedString(balance.productId()),
                            // 在当前参数位置传入锁定后的库存余额中的商品业务号。
                            balance.productNo(),
                            // 在当前参数位置传入锁定后的库存余额中的商品标题。
                            balance.productTitle()),
                    // 在当前参数位置传入锁定后的库存余额中的现存库存数量。
                    balance.onHandQuantity(),
                    // 在当前参数位置传入锁定后的库存余额中的预占库存数量。
                    balance.reservedQuantity(),
                    // 在当前参数位置传入锁定后的库存余额中的可用库存数量。
                    balance.availableQuantity(),
                    // 在当前参数位置传入锁定后的库存余额中的数据版本号。
                    balance.version(),
                    // 在当前参数位置传入最近更新时间的文本表示。
                    balance.updatedAt().toString());
        }
    }

    // 封装仓库编号编码和名称的展示字段。
    public record Warehouse(String id, String code, String name, String status) {
    }

    // 规格商品编号编码状态及所属商品的展示字段。
    public record Sku(
            // 声明记录编号。
            String id,
            // 声明外部传入的状态编码。
            String code,
            // 声明当前状态。
            String status,
            // 声明商品编号。
            String productId,
            // 声明商品业务号。
            String productNo,
            // 声明商品标题。
            String productTitle) {
    }
}
