// 声明随机令牌及摘要生成所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 定义随机令牌及摘要生成端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface SecureTokenGenerator {

    // 生成密码学安全随机字节并编码成 URL 安全令牌。
    String nextToken();

    // 计算令牌或敏感值摘要，供检索和校验使用。
    byte[] hash(String token);
}
