// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 使用 AssertTrue 校验接口入参。
import jakarta.validation.constraints.AssertTrue;
// 使用 Max 校验接口入参。
import jakarta.validation.constraints.Max;
// 使用 Min 校验接口入参。
import jakarta.validation.constraints.Min;

// UpdateCartItemRequest：封装接口请求参数；字段约束在参数校验阶段生效。
public record UpdateCartItemRequest(
        // 接收并校验本行商品数量。
        @Min(1) @Max(99) Integer quantity,
        // 声明是否勾选结算。
        Boolean selected) {

    // 要求下方组合字段校验返回真。
    @AssertTrue(message = "At least one of quantity or selected must be provided.")
    // 要求更新请求至少指定数量或勾选状态。
    public boolean isUpdateRequested() {
        // 返回本行商品数量不等于空值，或是否勾选结算不等于空值。
        return quantity != null || selected != null;
    }
}
