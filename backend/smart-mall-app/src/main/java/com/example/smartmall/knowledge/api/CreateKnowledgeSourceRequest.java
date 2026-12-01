// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 NotBlank：配置或请求字段的校验约束。
import jakarta.validation.constraints.NotBlank;
// 引入 Size：配置或请求字段的校验约束。
import jakarta.validation.constraints.Size;

// 后台请求参数结构，承载知识源或版本操作所需字段并交给业务层校验。
public record CreateKnowledgeSourceRequest(
        // 声明 @NotBlank @Size 注解所约定的框架绑定或校验行为。
        @NotBlank @Size(max = 64) String sourceCode,
        // 声明或接收 productId：关联商品标识。
        String productId,
        // 声明 @NotBlank String sourceType, 注解所约定的框架绑定或校验行为。
        @NotBlank String sourceType,
        // 声明 @NotBlank @Size 注解所约定的框架绑定或校验行为。
        @NotBlank @Size(max = 255) String title,
        // 声明 @Size 注解所约定的框架绑定或校验行为。
        @Size(max = 1000) String description) {
}
