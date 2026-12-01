// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 Min：配置或请求字段的校验约束。
import jakarta.validation.constraints.Min;
// 引入 NotBlank：配置或请求字段的校验约束。
import jakarta.validation.constraints.NotBlank;
// 引入 NotNull：配置或请求字段的校验约束。
import jakarta.validation.constraints.NotNull;

// 后台请求参数结构，承载知识源或版本操作所需字段并交给业务层校验。
public record UpdateKnowledgeSourceStatusRequest(
        // 声明 @NotBlank String status, 注解所约定的框架绑定或校验行为。
        @NotBlank String status,
        // 声明 @NotNull @Min 注解所约定的框架绑定或校验行为。
        @NotNull @Min(0) Integer version) {
}
