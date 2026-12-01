// 声明认证成功的用户所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;

// 通过构造器接收认证成功的用户所需依赖，并保存供后续业务调用。
public record AuthenticatedUser(long id, String username, List<String> roles) {

    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public AuthenticatedUser {
        // 更新角色集合为集合的不可变副本，防止外部修改快照。
        roles = List.copyOf(roles);
    }
}
