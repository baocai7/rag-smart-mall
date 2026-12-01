// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 Locale 保存集合可选结果或处理编码。
import java.util.Locale;

// 区分仅退款和退货退款两种售后处理类型。
public enum AfterSaleType {
    // 在当前参数位置传入退货并退款。
    RETURN_REFUND,
    // 在当前参数位置传入仅退款，无需退回商品。
    REFUND_ONLY;

    // 清理外部状态编码并解析为受支持的枚举。
    public static AfterSaleType fromCode(String code) {
        // 当外部传入的状态编码等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (code == null || code.isBlank()) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("After-sale type is required.");
        }
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 把已规范化或已持久化的状态编码转成对应枚举，非法值由后续异常分支处理。
            return valueOf(code.trim().toUpperCase(Locale.ROOT));
        // 捕获 IllegalArgumentException ex，按该业务入口的失败语义处理。
        } catch (IllegalArgumentException ex) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("Unknown after-sale type: " + code, ex);
        }
    }
}
