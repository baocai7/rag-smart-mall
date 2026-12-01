// 声明敏感值查询摘要所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 定义敏感值查询摘要端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface SensitiveValueHasher {

    // 计算令牌或敏感值摘要，供检索和校验使用。
    byte[] hash(String normalizedValue);
}
