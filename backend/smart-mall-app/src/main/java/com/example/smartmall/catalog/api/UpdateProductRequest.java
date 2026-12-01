// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入JSON 字段类型及显式 null 检查。
import com.fasterxml.jackson.databind.JsonNode;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Min;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotNull;

// 定义商品请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record UpdateProductRequest(
        // 类目 ID。
        JsonNode categoryId,
        // 品牌 ID。
        JsonNode brandId,
        // 商品标题。
        JsonNode title,
        // 商品副标题。
        JsonNode subtitle,
        // 商品卖点。
        JsonNode sellingPoints,
        // 描述文本。
        JsonNode description,
        // 售后服务说明。
        JsonNode servicePolicy,
        // 记录版本；必填，不得小于 0。
        @NotNull @Min(0) Long version) {
}
