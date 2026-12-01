// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 版本变更后的生效状态、知识源新乐观锁版本及被替换版本。
public record KnowledgeVersionActionResult(long versionId, long sourceId, String status,
        // 声明或接收 sourceVersion：知识源乐观锁版本；replacedVersionId：被替换的旧生效版本标识。
        int sourceVersion, Long replacedVersionId) { }
