// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotBlank;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotNull;
// 引入允许零及正数的字段约束。
import jakarta.validation.constraints.PositiveOrZero;

// 定义商品请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record ChangeProductStatusRequest(
        // 状态；不可为空白。
        @NotBlank String status,
        // 记录版本；必填。
        @NotNull @PositiveOrZero Long version) {
}
