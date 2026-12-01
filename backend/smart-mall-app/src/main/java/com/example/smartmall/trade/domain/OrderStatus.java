// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 Locale 保存集合可选结果或处理编码。
import java.util.Locale;

// 列出订单状态并将外部状态文本规范化，ALL 表示不筛选状态。
public enum OrderStatus {
    // 在当前参数位置传入订单初始待支付状态码。
    PENDING_PAYMENT,
    // 在当前参数位置传入支付成功等待仓库处理。
    PAID,
    // 在当前参数位置传入仓库已认领并正在拣货。
    PICKING,
    // 在当前参数位置传入商品已交付承运商。
    SHIPPED,
    // 在当前参数位置传入业务处理已完成。
    COMPLETED,
    // 在当前参数位置传入订单或支付已取消。
    CANCELLED,
    // 在当前参数位置传入订单正在售后处理。
    AFTER_SALE;

    // 清理外部状态编码并解析为受支持的枚举。
    public static OrderStatus fromCode(String value) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("Order status is required.");
        }
        // 准备规范化后的输入值：输入文本清除首尾空白后的值。
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        // 当比较记录各业务字段，字节数组按内容比较所得结果时处理此分支。
        if ("ALL".equals(normalized)) {
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        }
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 把已规范化或已持久化的状态编码转成对应枚举，非法值由后续异常分支处理。
            return valueOf(normalized);
        // 捕获 IllegalArgumentException exception，按该业务入口的失败语义处理。
        } catch (IllegalArgumentException exception) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("Unknown order status: " + value, exception);
        }
    }
}
