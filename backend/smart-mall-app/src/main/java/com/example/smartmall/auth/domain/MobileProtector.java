// 声明手机号密文与查询摘要所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 定义手机号密文与查询摘要端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface MobileProtector {

    // 加密敏感值，供持久化存储。
    ProtectedMobile protect(String normalizedPhone);

    // 验证密文认证信息并解密敏感值。
    String reveal(byte[] cipherText);
}
