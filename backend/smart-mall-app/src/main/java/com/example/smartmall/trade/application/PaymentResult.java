// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 引入 PaymentRecord，用于保存模拟支付结果及请求摘要，供支付详情读取和幂等重放。
import com.example.smartmall.trade.domain.PaymentRecord;

// 封装模拟支付记录及是否幂等重放的标记。
public record PaymentResult(
        // 声明支付记录。
        PaymentRecord payment,
        // 声明是否重放此前的处理结果。
        boolean replayed) {
}
