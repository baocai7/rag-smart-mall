// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 Arrays 保存集合可选结果或处理编码。
import java.util.Arrays;
// 使用 Objects 保存集合可选结果或处理编码。
import java.util.Objects;

// 保存模拟支付结果及请求摘要，供支付详情读取和幂等重放。
public record PaymentRecord(
        // 声明记录编号。
        long id,
        // 声明用户编号。
        long userId,
        // 声明支付业务号。
        String paymentNo,
        // 声明订单编号。
        long orderId,
        // 声明支付方式。
        String method,
        // 声明当前状态。
        String status,
        // 声明金额。
        BigDecimal amount,
        // 声明防止重复处理的幂等键。
        String idempotencyKey,
        // 声明模拟渠道交易编号。
        String externalTxnNo,
        // 声明用于比较幂等请求的摘要。
        byte[] requestHash,
        // 声明模拟支付响应码。
        String responseCode,
        // 声明支付成功时间。
        Instant paidAt,
        // 声明记录创建时间。
        Instant createdAt,
        // 声明最近更新时间。
        Instant updatedAt) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public PaymentRecord {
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
        if (!(other instanceof PaymentRecord that)) {
            // 返回与全部业务字段及数组内容对应的相等判断结果。
            return false;
        }
        // 返回与全部业务字段及数组内容对应的相等判断结果。
        return id == that.id
                // 同时比较用户编号，确保记录相等判断覆盖该内容。
                && userId == that.userId
                // 同时比较订单编号，确保记录相等判断覆盖该内容。
                && orderId == that.orderId
                // 同时比较支付业务号，确保记录相等判断覆盖该内容。
                && paymentNo.equals(that.paymentNo)
                // 同时比较支付方式，确保记录相等判断覆盖该内容。
                && method.equals(that.method)
                // 同时比较当前状态，确保记录相等判断覆盖该内容。
                && status.equals(that.status)
                // 同时比较金额，确保记录相等判断覆盖该内容。
                && amount.equals(that.amount)
                // 同时比较防止重复处理的幂等键，确保记录相等判断覆盖该内容。
                && idempotencyKey.equals(that.idempotencyKey)
                // 同时比较模拟渠道交易编号，确保记录相等判断覆盖该内容。
                && Objects.equals(externalTxnNo, that.externalTxnNo)
                // 同时比较用于比较幂等请求的摘要，确保记录相等判断覆盖该内容。
                && Arrays.equals(requestHash, that.requestHash)
                // 同时比较模拟支付响应码，确保记录相等判断覆盖该内容。
                && Objects.equals(responseCode, that.responseCode)
                // 同时比较支付成功时间，确保记录相等判断覆盖该内容。
                && Objects.equals(paidAt, that.paidAt)
                // 同时比较记录创建时间，确保记录相等判断覆盖该内容。
                && createdAt.equals(that.createdAt)
                // 同时比较最近更新时间，确保记录相等判断覆盖该内容。
                && updatedAt.equals(that.updatedAt);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按与相等判断一致的字段计算哈希值。
    public int hashCode() {
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        int result = Long.hashCode(id);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Long.hashCode(userId);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + paymentNo.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Long.hashCode(orderId);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + method.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + status.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + amount.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + idempotencyKey.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Objects.hashCode(externalTxnNo);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Arrays.hashCode(requestHash);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Objects.hashCode(responseCode);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Objects.hashCode(paidAt);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + createdAt.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + updatedAt.hashCode();
        // 返回与全部业务字段及数组内容对应的累计哈希值。
        return result;
    }
}
