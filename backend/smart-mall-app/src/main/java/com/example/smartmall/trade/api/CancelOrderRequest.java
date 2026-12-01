// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 使用 Size 校验接口入参。
import jakarta.validation.constraints.Size;

// CancelOrderRequest：封装接口请求参数；字段约束在参数校验阶段生效。
public record CancelOrderRequest(
        // 接收并校验本次操作原因。
        @Size(max = 255) String reason) {
}
