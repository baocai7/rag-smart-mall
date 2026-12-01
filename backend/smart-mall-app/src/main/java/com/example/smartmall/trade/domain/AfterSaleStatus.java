// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 Locale 保存集合可选结果或处理编码。
import java.util.Locale;

// 列出售后状态并解析外部传入的状态编码。
public enum AfterSaleStatus {
    // 在当前参数位置传入售后申请已提交。
    SUBMITTED,
    // 在当前参数位置传入售后正在审核。
    REVIEWING,
    // 在当前参数位置传入售后已审核通过。
    APPROVED,
    // 在当前参数位置传入售后审核被拒绝。
    REJECTED,
    // 在当前参数位置传入用户正在退回商品。
    RETURNING,
    // 在当前参数位置传入仓库已收到退货。
    RECEIVED,
    // 在当前参数位置传入退款流程占位状态。
    REFUND_PLACEHOLDER,
    // 在当前参数位置传入业务处理已完成。
    COMPLETED,
    // 在当前参数位置传入售后已关闭。
    CLOSED;

    // 清理外部状态编码并解析为受支持的枚举。
    public static AfterSaleStatus fromCode(String code) {
        // 当外部传入的状态编码等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (code == null || code.isBlank()) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("After-sale status is required.");
        }
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 把已规范化或已持久化的状态编码转成对应枚举，非法值由后续异常分支处理。
            return valueOf(code.trim().toUpperCase(Locale.ROOT));
        // 捕获 IllegalArgumentException ex，按该业务入口的失败语义处理。
        } catch (IllegalArgumentException ex) {
            // 拒绝不受支持的状态编码或不符合约定的输入。
            throw new IllegalArgumentException("Unknown after-sale status: " + code, ex);
        }
    }
}
