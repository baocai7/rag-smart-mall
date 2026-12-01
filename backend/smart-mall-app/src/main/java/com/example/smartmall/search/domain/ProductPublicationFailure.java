// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

/** Fixed publication errors; PUBLISHING never becomes an assumed failed/rolled-back alias. */
// 商品代际发布的固定错误码；发布结果不确定时保持PUBLISHING，不能假定ES已经回滚。
public enum ProductPublicationFailure {
    // PUBLISH_ALIAS_CONFLICT表示读别名指向与源目标代不符；PUBLISH_CONTRACT_CHANGED表示发布时模型契约已变化；PUBLISH_COVERAGE_INCOMPLETE表示目标索引覆盖不完整。
    PUBLISH_ALIAS_CONFLICT,PUBLISH_CONTRACT_CHANGED,PUBLISH_COVERAGE_INCOMPLETE,
    // PUBLISH_PERMISSION_REVOKED表示发布授权者权限已撤销；PUBLISH_DEPENDENCY_UNAVAILABLE表示发布依赖不可用；PUBLISH_BATCH_TIMEOUT表示单批发布或对账超时。
    PUBLISH_PERMISSION_REVOKED,PUBLISH_DEPENDENCY_UNAVAILABLE,PUBLISH_BATCH_TIMEOUT
}
