// 声明替换用户角色所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;

// 通过构造器接收替换用户角色所需依赖，并保存供后续业务调用。
public record ReplaceUserRolesCommand(
        // 接收待管理用户 ID，供本方法或记录组件使用。
        long targetUserId,
        // 接收角色编码集合，供本方法或记录组件使用。
        Set<String> roleCodes,
        // 接收操作者用户 ID，供本方法或记录组件使用。
        long actorUserId,
        // 接收操作者角色集合，供本方法或记录组件使用。
        Set<String> actorRoles) {

    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public ReplaceUserRolesCommand {
        // 更新角色编码集合为集合的不可变副本，防止外部修改快照。
        roleCodes = Set.copyOf(roleCodes);
        // 更新操作者角色集合为集合的不可变副本，防止外部修改快照。
        actorRoles = Set.copyOf(actorRoles);
    }
}
