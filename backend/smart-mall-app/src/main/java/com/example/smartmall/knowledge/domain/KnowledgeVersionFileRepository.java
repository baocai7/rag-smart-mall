// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;

// 定义知识版本绑定的私有文件位置、文件大小与内容摘要的持久化访问契约。
public interface KnowledgeVersionFileRepository {

    // 读取知识版本关联的有效私有文件及校验元数据。
    Optional<KnowledgeVersionFile> findActiveFile(long versionId);
}
