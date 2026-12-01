// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 使用 NotBlank 校验接口入参。
import jakarta.validation.constraints.NotBlank;

// MockPaymentRequest：封装接口请求参数；字段约束在参数校验阶段生效。
public record MockPaymentRequest(
        // 要求文本包含非空白字符。
        @NotBlank String orderId,
        // 要求文本包含非空白字符。
        @NotBlank String result) {
}
