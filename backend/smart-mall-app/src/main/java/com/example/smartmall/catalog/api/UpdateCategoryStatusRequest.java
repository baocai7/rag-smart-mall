// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Min;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotNull;

// 定义类目请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record UpdateCategoryStatusRequest(
        // 是否启用；必填。
        @NotNull Boolean enabled,
        // 记录版本；必填，不得小于 0。
        @NotNull @Min(0) Long version) {
}
