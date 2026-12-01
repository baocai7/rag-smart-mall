// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 使用 Max 校验接口入参。
import jakarta.validation.constraints.Max;
// 使用 Min 校验接口入参。
import jakarta.validation.constraints.Min;
// 使用 NotBlank 校验接口入参。
import jakarta.validation.constraints.NotBlank;
// 使用 NotNull 校验接口入参。
import jakarta.validation.constraints.NotNull;
// 使用 Pattern 校验接口入参。
import jakarta.validation.constraints.Pattern;
// 使用 Size 校验接口入参。
import jakarta.validation.constraints.Size;

// ShipFulfillmentRequest：封装接口请求参数；字段约束在参数校验阶段生效。
public record ShipFulfillmentRequest(
        // 要求文本包含非空白字符。
        @NotBlank @Size(max = 32)
        // 要求文本符合声明的格式。
        @Pattern(regexp = "[A-Za-z0-9_-]+")
        // 声明承运商编码。
        String carrierCode,
        // 接收并校验承运商名称。
        @NotBlank @Size(max = 64) String carrierName,
        // 要求文本包含非空白字符。
        @NotBlank @Size(max = 64)
        // 要求文本符合声明的格式。
        @Pattern(regexp = "[A-Za-z0-9_-]+")
        // 声明物流运单号。
        String trackingNo,
        // 接收并校验数据版本号。
        @NotNull @Min(0) @Max(2_147_483_646) Integer version) {
}
