// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 使用 Max 校验接口入参。
import jakarta.validation.constraints.Max;
// 使用 Min 校验接口入参。
import jakarta.validation.constraints.Min;
// 使用 NotNull 校验接口入参。
import jakarta.validation.constraints.NotNull;
// 使用 Positive 校验接口入参。
import jakarta.validation.constraints.Positive;

// AddCartItemRequest：封装接口请求参数；字段约束在参数校验阶段生效。
public record AddCartItemRequest(
        // 要求字段必须提供非空值。
        @NotNull @Positive Long skuId,
        // 接收并校验本行商品数量。
        @NotNull @Min(1) @Max(99) Integer quantity) {
}
