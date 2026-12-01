// 声明用户角色变更结果所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;

// 通过构造器接收用户角色变更结果所需依赖，并保存供后续业务调用。
public record UserRoleChangeResult(long userId, Set<String> roleCodes, boolean changed) {

    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public UserRoleChangeResult {
        // 更新角色编码集合为集合的不可变副本，防止外部修改快照。
        roleCodes = Set.copyOf(roleCodes);
    }
}
