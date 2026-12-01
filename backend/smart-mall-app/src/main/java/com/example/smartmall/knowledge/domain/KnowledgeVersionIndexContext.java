// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

/** Stable MySQL metadata required to build one version's ES chunk documents. */
// 构建一个知识版本 ES 文档所需的版本、源和可选商品标识。
public record KnowledgeVersionIndexContext(long versionId, long sourceId, Long productId) {

    // 构造KnowledgeVersionIndexContext，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeVersionIndexContext {
        // 根据知识版本标识判断是否进入本分支（versionId <= 0 || sourceId <= 0)）。
        if (versionId <= 0 || sourceId <= 0) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("versionId and sourceId must be positive.");
        }
        // 根据关联商品标识判断是否进入本分支（productId != null && productId <= 0)）。
        if (productId != null && productId <= 0) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("productId must be positive when supplied.");
        }
    }
}
