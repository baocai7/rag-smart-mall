// 声明当前登录用户资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;

// 定义当前登录用户资料端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface AuthMeRepository {

    // 核实用户当前仍拥有读取目录的权限。
    boolean canReadCatalog(long actorId);

    // 读取当前有效用户的基础资料。
    Optional<AuthMeRecord> findActiveMe(long actorId);

    // 以不可变记录承载当前登录用户资料的 AuthMeRecord，供层间传递或形成快照。
    record AuthMeRecord(long id, String username) {
    }
}
