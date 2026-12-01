// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotBlank;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotNull;
// 引入只允许正数的字段约束。
import jakarta.validation.constraints.Positive;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Size;

// 定义SKU请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record ProductSkuSpecRequest(
        // 属性 ID；必填。
        @NotNull @Positive Long attributeId,
        // 待处理的值；不可为空白，长度不超过 255。
        @NotBlank @Size(max = 255) String value) {
}
