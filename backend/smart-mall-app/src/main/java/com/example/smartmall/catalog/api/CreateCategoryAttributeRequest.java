// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Min;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotBlank;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotNull;

// 定义类目属性绑定请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record CreateCategoryAttributeRequest(
        // 属性 ID；不可为空白。
        @NotBlank String attributeId,
        // 该属性是否必填；必填。
        @NotNull Boolean required,
        // SKU 记录或查询条件；必填。
        @NotNull Boolean sku,
        // 显示排序值；必填，不得小于 0。
        @NotNull @Min(0) Integer sortOrder) {
}
