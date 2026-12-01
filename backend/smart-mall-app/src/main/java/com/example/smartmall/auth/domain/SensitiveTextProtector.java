// 声明按字段用途保护的敏感文本所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 定义按字段用途保护的敏感文本端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface SensitiveTextProtector {

    // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
    byte[] protect(SensitiveTextPurpose purpose, String plaintext);

    // 验证密文认证信息并解密敏感值。
    String reveal(SensitiveTextPurpose purpose, byte[] protectedValue);
}
