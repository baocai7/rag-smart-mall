// 声明用户角色与权限快照所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;

// 通过构造器接收用户角色与权限快照所需依赖，并保存供后续业务调用。
public record AuthorizationSnapshot(
        // 接收用户 ID，供本方法或记录组件使用。
        long userId,
        // 接收规范化用户名，供本方法或记录组件使用。
        String username,
        // 接收角色集合，供本方法或记录组件使用。
        Set<String> roles,
        // 接收有效权限编码集合，供本方法或记录组件使用。
        Set<String> permissions) {

    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public AuthorizationSnapshot {
        // 若规范化用户名为空或文本空白，进入此分支处理。
        if (username == null || username.isBlank()) {
            // 抛出 IllegalArgumentException，阻止无效数据或失败状态继续处理。
            throw new IllegalArgumentException("username must not be blank");
        }
        // 更新角色集合为集合的不可变副本，防止外部修改快照。
        roles = roles == null ? Set.of() : Set.copyOf(roles);
        // 更新有效权限编码集合为集合的不可变副本，防止外部修改快照。
        permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
    }
}
