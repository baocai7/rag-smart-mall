// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 Arrays 保存集合可选结果或处理编码。
import java.util.Arrays;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Objects 保存集合可选结果或处理编码。
import java.util.Objects;

// 汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
public record PlacedOrder(
        // 声明记录编号。
        long id,
        // 声明订单业务号。
        String orderNo,
        // 声明用户编号。
        long userId,
        // 声明当前状态。
        String status,
        // 声明记录创建时间。
        Instant createdAt,
        // 声明最近更新时间。
        Instant updatedAt,
        // 声明用户订单备注。
        String remark,
        // 声明商品金额合计。
        BigDecimal goodsAmount,
        // 声明运费金额。
        BigDecimal freightAmount,
        // 声明应付金额。
        BigDecimal payAmount,
        // 声明防止重复处理的幂等键。
        String idempotencyKey,
        // 声明用于比较幂等请求的摘要。
        byte[] requestHash,
        // 声明订单中的收货地址密文快照。
        OrderAddressCiphers addressCiphers,
        // 声明商品明细集合。
        List<Item> items,
        // 声明订单状态时间线。
        List<StatusEvent> timeline) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public PlacedOrder {
        // 复制用于比较幂等请求的摘要的字节内容，保护已形成的快照不被外部修改。
        requestHash = requestHash.clone();
        // 将商品明细集合保存为只读副本，避免调用方修改集合内容。
        items = List.copyOf(items);
        // 将订单状态时间线保存为只读副本，避免调用方修改集合内容。
        timeline = List.copyOf(timeline);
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
        if (!(other instanceof PlacedOrder that)) {
            // 返回与全部业务字段及数组内容对应的相等判断结果。
            return false;
        }
        // 返回与全部业务字段及数组内容对应的相等判断结果。
        return id == that.id
                // 同时比较用户编号，确保记录相等判断覆盖该内容。
                && userId == that.userId
                // 同时比较订单业务号，确保记录相等判断覆盖该内容。
                && orderNo.equals(that.orderNo)
                // 同时比较当前状态，确保记录相等判断覆盖该内容。
                && status.equals(that.status)
                // 同时比较记录创建时间，确保记录相等判断覆盖该内容。
                && createdAt.equals(that.createdAt)
                // 同时比较最近更新时间，确保记录相等判断覆盖该内容。
                && updatedAt.equals(that.updatedAt)
                // 同时比较用户订单备注，确保记录相等判断覆盖该内容。
                && Objects.equals(remark, that.remark)
                // 同时比较商品金额合计，确保记录相等判断覆盖该内容。
                && goodsAmount.equals(that.goodsAmount)
                // 同时比较运费金额，确保记录相等判断覆盖该内容。
                && freightAmount.equals(that.freightAmount)
                // 同时比较应付金额，确保记录相等判断覆盖该内容。
                && payAmount.equals(that.payAmount)
                // 同时比较防止重复处理的幂等键，确保记录相等判断覆盖该内容。
                && idempotencyKey.equals(that.idempotencyKey)
                // 同时比较用于比较幂等请求的摘要，确保记录相等判断覆盖该内容。
                && Arrays.equals(requestHash, that.requestHash)
                // 同时比较订单中的收货地址密文快照，确保记录相等判断覆盖该内容。
                && addressCiphers.equals(that.addressCiphers)
                // 同时比较商品明细集合，确保记录相等判断覆盖该内容。
                && items.equals(that.items)
                // 同时比较订单状态时间线，确保记录相等判断覆盖该内容。
                && timeline.equals(that.timeline);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按与相等判断一致的字段计算哈希值。
    public int hashCode() {
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        int result = Long.hashCode(id);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + orderNo.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Long.hashCode(userId);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + status.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + createdAt.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + updatedAt.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Objects.hashCode(remark);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + goodsAmount.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + freightAmount.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + payAmount.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + idempotencyKey.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Arrays.hashCode(requestHash);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + addressCiphers.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + items.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + timeline.hashCode();
        // 返回与全部业务字段及数组内容对应的累计哈希值。
        return result;
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Item(
            // 声明商品编号。
            long productId,
            // 声明规格商品编号。
            long skuId,
            // 声明商品标题。
            String title,
            // 声明商品封面地址。
            String cover,
            // 声明用于展示的规格文本。
            String specsText,
            // 声明下单单价。
            BigDecimal unitPrice,
            // 声明本行商品数量。
            int quantity,
            // 声明金额。
            BigDecimal amount) {
    }

    // 封装事件状态发生时间与展示说明，供时间线逐项展示。
    public record StatusEvent(
            // 声明当前状态。
            String status,
            // 声明供页面展示的事件说明。
            String label,
            // 声明事件发生时间。
            Instant at,
            // 声明本次通过鉴权的操作者。
            String actor) {
    }
}
