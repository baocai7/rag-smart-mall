// 声明刷新会话主键所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 定义刷新会话主键端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface SessionIdGenerator {

    // 生成业务记录使用的唯一主键。
    long nextId();
}
