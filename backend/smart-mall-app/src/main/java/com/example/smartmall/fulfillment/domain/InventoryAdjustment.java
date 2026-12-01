// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 LocalDateTime 表示或计算业务时间。
import java.time.LocalDateTime;
// 使用 Arrays 保存集合可选结果或处理编码。
import java.util.Arrays;

// 保存库存调整数量版本操作者和请求摘要，供审计与幂等重放。
public record InventoryAdjustment(
        // 声明库存流水编号。
        long ledgerId,
        // 声明库存余额编号。
        long inventoryId,
        // 声明仓库编号。
        long warehouseId,
        // 声明规格商品编号。
        long skuId,
        // 声明防止重复处理的幂等键。
        String idempotencyKey,
        // 声明用于比较幂等请求的摘要。
        byte[] requestHash,
        // 声明现存量增减值。
        int deltaOnHand,
        // 声明变更前现存量。
        int beforeOnHand,
        // 声明调整后现存量。
        int afterOnHand,
        // 声明预占库存数量。
        int reservedQuantity,
        // 声明变更前版本号。
        int beforeVersion,
        // 声明变更后版本号。
        int afterVersion,
        // 声明本次操作原因。
        String reason,
        // 声明操作账号编号。
        long actorUserId,
        // 声明本次操作的链路追踪编号。
        String traceId,
        // 声明记录创建时间。
        LocalDateTime createdAt) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public InventoryAdjustment {
        // 复制用于比较幂等请求的摘要的字节内容，保护已形成的快照不被外部修改。
        requestHash = requestHash.clone();
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 返回内部摘要的独立字节副本，避免调用方改变快照或幂等判断依据。
    public byte[] requestHash() {
        // 返回用于比较幂等请求的摘要的独立字节副本，防止调用方修改内部数组。
        return requestHash.clone();
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 比较记录各业务字段，字节数组按内容比较。
    public boolean equals(Object other) {
        // 当当前对象等于传入的待比较对象时处理此分支。
        if (this == other) {
            // 返回与全部业务字段及数组内容对应的相等判断结果。
            return true;
        }
        // 传入对象不是同一种记录类型时直接判定不相等。
        if (!(other instanceof InventoryAdjustment that)) {
            // 返回与全部业务字段及数组内容对应的相等判断结果。
            return false;
        }
        // 返回与全部业务字段及数组内容对应的相等判断结果。
        return ledgerId == that.ledgerId
                // 同时比较库存余额编号，确保记录相等判断覆盖该内容。
                && inventoryId == that.inventoryId
                // 同时比较操作账号编号，确保记录相等判断覆盖该内容。
                && actorUserId == that.actorUserId
                // 同时比较用于比较幂等请求的摘要，确保记录相等判断覆盖该内容。
                && Arrays.equals(requestHash, that.requestHash);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按与相等判断一致的字段计算哈希值。
    public int hashCode() {
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        int result = Long.hashCode(ledgerId);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Long.hashCode(inventoryId);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Long.hashCode(actorUserId);
        // 返回与全部业务字段及数组内容对应的累计哈希值。
        return 31 * result + Arrays.hashCode(requestHash);
    }
}
