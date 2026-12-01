// 声明AuthUser所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 AuthenticatedUser：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.AuthenticatedUser;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;

// 通过构造器接收AuthUser所需依赖，并保存供后续业务调用。
public record AuthUserResponse(
        // 接收记录 ID，供本方法或记录组件使用。
        String id,
        // 接收规范化用户名，供本方法或记录组件使用。
        String username,
        // 接收角色集合，供本方法或记录组件使用。
        List<String> roles,
        // 接收有效权限编码集合，供本方法或记录组件使用。
        List<String> permissions) {

    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public AuthUserResponse {
        // 更新角色集合为集合的不可变副本，防止外部修改快照。
        roles = List.copyOf(roles);
        // 更新有效权限编码集合为集合的不可变副本，防止外部修改快照。
        permissions = List.copyOf(permissions);
    }

    // 将业务层对象映射为接口响应。
    public static AuthUserResponse from(AuthenticatedUser user) {
        // 构造并返回AuthUser对象，字段按下方实参组织。
        return new AuthUserResponse(
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失、用户数据中的规范化用户名、用户数据中的角色集合、空的不可变列表，按上方方法或记录构造器的参数顺序绑定。
                Long.toUnsignedString(user.id()), user.username(), user.roles(), List.of());
    }
}
