// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 引入 InventoryLedgerEntry，用于封装一笔库存变更的业务原因数量前后值操作者和时间。
import com.example.smartmall.fulfillment.domain.InventoryLedgerEntry;
// 引入 InventoryLedgerPage，用于封装指定库存余额的流水列表及分页总数。
import com.example.smartmall.fulfillment.domain.InventoryLedgerPage;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// InventoryLedgerPageResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record InventoryLedgerPageResponse(
        // 声明库存余额编号。
        String inventoryId,
        // 声明商品明细集合。
        List<Item> items,
        // 声明符合筛选条件的总数。
        long total,
        // 声明请求页码。
        int page,
        // 声明每页条数。
        int size) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static InventoryLedgerPageResponse from(InventoryLedgerPage page) {
        // 组装并返回InventoryLedgerPageResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new InventoryLedgerPageResponse(
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(page.inventoryId()),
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
            // 声明订单编号。
            String orderId,
            // 声明库存流水业务类型。
            String businessType,
            // 声明现存量增减值。
            int deltaOnHand,
            // 声明预占量增减值。
            int deltaReserved,
            // 声明变更前现存量。
            int beforeOnHand,
            // 声明调整后现存量。
            int afterOnHand,
            // 声明变更前预占量。
            int beforeReserved,
            // 声明变更后预占量。
            int afterReserved,
            // 声明本次操作原因。
            String reason,
            // 声明操作账号编号。
            String actorUserId,
            // 声明本次操作的链路追踪编号。
            String traceId,
            // 声明记录创建时间。
            String createdAt) {

        // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
        private static Item from(InventoryLedgerEntry entry) {
            // 组装并返回当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
            return new Item(
                    // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                    Long.toUnsignedString(entry.id()),
                    // 将可空编号转换为前端安全接收的无符号文本。
                    unsigned(entry.orderId()),
                    // 在当前参数位置传入当前键值条目中的库存流水业务类型。
                    entry.businessType(),
                    // 在当前参数位置传入当前键值条目中的现存量增减值。
                    entry.deltaOnHand(),
                    // 在当前参数位置传入当前键值条目中的预占量增减值。
                    entry.deltaReserved(),
                    // 在当前参数位置传入当前键值条目中的变更前现存量。
                    entry.beforeOnHand(),
                    // 在当前参数位置传入当前键值条目中的调整后现存量。
                    entry.afterOnHand(),
                    // 在当前参数位置传入当前键值条目中的变更前预占量。
                    entry.beforeReserved(),
                    // 在当前参数位置传入当前键值条目中的变更后预占量。
                    entry.afterReserved(),
                    // 在当前参数位置传入当前键值条目中的本次操作原因。
                    entry.reason(),
                    // 将可空编号转换为前端安全接收的无符号文本。
                    unsigned(entry.actorUserId()),
                    // 在当前参数位置传入当前键值条目中的本次操作的链路追踪编号。
                    entry.traceId(),
                    // 在当前参数位置传入记录创建时间的文本表示。
                    entry.createdAt().toString());
        }

        // 将可空编号转换为前端安全接收的无符号文本。
        private static String unsigned(Long value) {
            // 空时间值保持为空，其余值转换成业务时刻或 JDBC 时间戳。
            return value == null ? null : Long.toUnsignedString(value);
        }
    }
}
