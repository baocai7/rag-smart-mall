package com.example.smartmall.knowledge.api;

@io.swagger.v3.oas.annotations.media.Schema(name="KnowledgeVersionActionRequest",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE,requiredProperties={"expectedSourceVersion","confirmation"})
public record KnowledgeVersionActionRequest(
        @io.swagger.v3.oas.annotations.media.Schema(minimum="0",maximum="2147483646") int expectedSourceVersion,
        @io.swagger.v3.oas.annotations.media.Schema(description="Exact ACTION_KNOWLEDGE_VERSION:versionId:expectedSourceVersion; ACTION is PUBLISH or DISABLE",example="PUBLISH_KNOWLEDGE_VERSION:123:4") String confirmation){}
