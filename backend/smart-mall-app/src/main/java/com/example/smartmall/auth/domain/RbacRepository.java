// 声明角色权限所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;

// 定义角色权限端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface RbacRepository {

    // 从数据库中关联有效用户、有效角色和权限，组装去重后的授权快照。
    Optional<AuthorizationSnapshot> findActiveAuthorization(long userId);
}
