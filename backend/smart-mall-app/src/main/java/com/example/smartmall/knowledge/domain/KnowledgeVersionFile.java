// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 知识版本绑定的私有文件位置、文件大小与内容摘要。
public record KnowledgeVersionFile(
        // 声明或接收 versionId：知识版本标识。
        long versionId,
        // 声明或接收 bucket：私有对象存储桶。
        String bucket,
        // 声明或接收 objectKey：桶内对象路径。
        String objectKey,
        // 声明或接收 originalName：原始文件名。
        String originalName,
        // 声明或接收 sizeBytes：文件字节数。
        long sizeBytes,
        // 声明或接收 sha256：文件内容 SHA-256 摘要。
        byte[] sha256) {
}
