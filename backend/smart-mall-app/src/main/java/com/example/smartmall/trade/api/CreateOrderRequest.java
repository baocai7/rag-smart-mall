// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 使用 NotBlank 校验接口入参。
import jakarta.validation.constraints.NotBlank;
// 使用 Pattern 校验接口入参。
import jakarta.validation.constraints.Pattern;
// 使用 Size 校验接口入参。
import jakarta.validation.constraints.Size;

// CreateOrderRequest：封装接口请求参数；字段约束在参数校验阶段生效。
public record CreateOrderRequest(
        // 要求文本包含非空白字符。
        @NotBlank
        // 限制文本长度或集合条数。
        @Size(min = 1, max = 128)
        // 声明结算预览凭证。
        String previewToken,
        // 要求文本包含非空白字符。
        @NotBlank
        // 要求文本符合声明的格式。
        @Pattern(regexp = "[1-9][0-9]{0,19}", message = "must be a positive unsigned integer")
        // 声明收货地址编号。
        String addressId,
        // 限制文本长度或集合条数。
        @Size(max = 100)
        // 声明用户订单备注。
        String remark) {
}
