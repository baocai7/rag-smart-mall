// 声明RbacCache所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;

// 定义RbacCache端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface RbacCache {

    // find。
    Optional<AuthorizationSnapshot> find(long userId);

    // 写入权限快照及其缓存有效期。
    void put(AuthorizationSnapshot snapshot);

    // 使用户权限快照缓存失效。
    void invalidate(long userId);
}
