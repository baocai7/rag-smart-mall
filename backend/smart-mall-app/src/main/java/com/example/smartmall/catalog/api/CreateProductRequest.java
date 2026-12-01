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
// 引入有序列表。
import java.util.List;

// 定义商品请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record CreateProductRequest(
        // 商品编号；不可为空白，长度不超过 32。
        @NotBlank @Size(max = 32) String productNo,
        // 类目 ID；必填。
        @NotNull @Positive Long categoryId,
        // 品牌 ID。
        @Positive Long brandId,
        // 商品标题；不可为空白，长度不超过 200。
        @NotBlank @Size(max = 200) String title,
        // 商品副标题；长度不超过 255。
        @Size(max = 255) String subtitle,
        // 商品卖点；不得为空白，最大长度 200。
        List<@NotBlank @Size(max = 200) String> sellingPoints,
        // 描述文本；长度不超过 200。
        @Size(max = 200_000) String description,
        // 售后服务说明；长度不超过 10。
        @Size(max = 10_000) String servicePolicy) {
}
