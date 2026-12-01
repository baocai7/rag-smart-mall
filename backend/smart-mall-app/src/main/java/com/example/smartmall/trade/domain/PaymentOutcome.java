// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 Locale 保存集合可选结果或处理编码。
import java.util.Locale;

// 列出模拟支付的成功失败和取消结果并提供编码解析。
public enum PaymentOutcome {
    // 在当前参数位置传入模拟支付成功。
    SUCCESS,
    // 在当前参数位置传入模拟支付失败。
    FAILED,
    // 在当前参数位置传入订单或支付已取消。
    CANCELLED;

    // 清理外部状态编码并解析为受支持的枚举。
    public static PaymentOutcome fromCode(String value) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("Payment result is required.");
        }
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 把已规范化或已持久化的状态编码转成对应枚举，非法值由后续异常分支处理。
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        // 捕获 IllegalArgumentException exception，按该业务入口的失败语义处理。
        } catch (IllegalArgumentException exception) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("Unsupported payment result: " + value, exception);
        }
    }
}
