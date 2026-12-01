// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;

// 定义构建一个知识版本 ES 文档所需的版本、源和可选商品标识的持久化访问契约。
public interface KnowledgeVersionIndexContextRepository {

    // 查询构建索引所需的版本、源和可选商品标识。
    Optional<KnowledgeVersionIndexContext> findByVersionId(long versionId);
}
