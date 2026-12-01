// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 声明 @io.swagger.v3.oas.annotations.media.Schema 注解所约定的框架绑定或校验行为。
@io.swagger.v3.oas.annotations.media.Schema(name="KnowledgeVersionRollbackRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"expectedSourceVersion","confirmation","reason"})
// 后台请求参数结构，承载知识源或版本操作所需字段并交给业务层校验。
public record KnowledgeVersionRollbackRequest(
        // 声明 @io.swagger.v3.oas.annotations.media.Schema 注解所约定的框架绑定或校验行为。
        @io.swagger.v3.oas.annotations.media.Schema(minimum="0",maximum="2147483646") int expectedSourceVersion,
        // 声明 @io.swagger.v3.oas.annotations.media.Schema 注解所约定的框架绑定或校验行为。
        @io.swagger.v3.oas.annotations.media.Schema(description="Exact ROLLBACK_KNOWLEDGE_VERSION:versionId:expectedSourceVersion",example="ROLLBACK_KNOWLEDGE_VERSION:123:4") String confirmation,
        // 声明 @io.swagger.v3.oas.annotations.media.Schema 注解所约定的框架绑定或校验行为。
        @io.swagger.v3.oas.annotations.media.Schema(minLength=1,maxLength=500) String reason){}
