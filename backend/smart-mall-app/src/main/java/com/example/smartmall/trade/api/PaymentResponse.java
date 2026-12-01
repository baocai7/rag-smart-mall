// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 引入 PaymentRecord，用于保存模拟支付结果及请求摘要，供支付详情读取和幂等重放。
import com.example.smartmall.trade.domain.PaymentRecord;

// PaymentResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
public record PaymentResponse(
        // 声明记录编号。
        String id,
        // 声明支付业务号。
        String paymentNo,
        // 声明订单编号。
        String orderId,
        // 声明支付方式。
        String method,
        // 声明当前状态。
        String status,
        // 声明金额。
        String amount,
        // 声明模拟渠道交易编号。
        String externalTxnNo,
        // 声明模拟支付响应码。
        String responseCode,
        // 声明支付成功时间。
        String paidAt,
        // 声明记录创建时间。
        String createdAt,
        // 声明最近更新时间。
        String updatedAt) {

    // 将上游业务对象逐字段转换为当前层的数据结构，保持编号金额状态与明细对应关系。
    static PaymentResponse from(PaymentRecord payment) {
        // 组装并返回PaymentResponse：封装向客户端输出的业务数据，转换时将大整数编号表示为文本。
        return new PaymentResponse(
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(payment.id()),
                // 在当前参数位置传入支付记录中的支付业务号。
                payment.paymentNo(),
                // 在当前参数位置传入编号的无符号文本，避免前端直接接收大整数。
                Long.toUnsignedString(payment.orderId()),
                // 在当前参数位置传入支付记录中的支付方式。
                payment.method(),
                // 在当前参数位置传入支付记录中的当前状态。
                payment.status(),
                // 在当前参数位置传入金额的文本表示。
                payment.amount().toPlainString(),
                // 在当前参数位置传入支付记录中的模拟渠道交易编号。
                payment.externalTxnNo(),
                // 将模拟支付结果映射为接口响应码。
                payment.responseCode(),
                // 在当前参数位置传入按“支付记录中的支付成功时间等于空值”选择空值或支付成功时间的文本表示。
                payment.paidAt() == null ? null : payment.paidAt().toString(),
                // 在当前参数位置传入记录创建时间的文本表示。
                payment.createdAt().toString(),
                // 在当前参数位置传入最近更新时间的文本表示。
                payment.updatedAt().toString());
    }
}
