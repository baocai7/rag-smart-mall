package com.example.smartmall.knowledge.api;

@io.swagger.v3.oas.annotations.media.Schema(name="KnowledgeVersionRollbackRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"expectedSourceVersion","confirmation","reason"})
public record KnowledgeVersionRollbackRequest(
        @io.swagger.v3.oas.annotations.media.Schema(minimum="0",maximum="2147483646") int expectedSourceVersion,
        @io.swagger.v3.oas.annotations.media.Schema(description="Exact ROLLBACK_KNOWLEDGE_VERSION:versionId:expectedSourceVersion",example="ROLLBACK_KNOWLEDGE_VERSION:123:4") String confirmation,
        @io.swagger.v3.oas.annotations.media.Schema(minLength=1,maxLength=500) String reason){}
