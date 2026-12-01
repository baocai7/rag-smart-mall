// 声明AccessTokenIssuer所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;

// 定义AccessTokenIssuer端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface AccessTokenIssuer {

    // 签发AccessTokenIssuer。
    AccessToken issue(long userId, String username, List<String> roles);
}
