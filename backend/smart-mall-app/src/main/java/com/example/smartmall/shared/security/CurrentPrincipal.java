// 声明 com.example.smartmall.shared.security 包，归属安全配置与认证适配。
package com.example.smartmall.shared.security;

// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;

// 保存业务可读取的用户身份及角色权限快照，并防御性复制权限集合。
public record CurrentPrincipal(
        // 定义记录字段 userId（用户ID），类型为 long。
        long userId,
        // 定义记录字段 roles（角色集合），类型为 Set<String>。
        Set<String> roles,
        // 定义记录字段 permissions（权限集合），类型为 Set<String>。
        Set<String> permissions) {

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public CurrentPrincipal {
        // 把 `roles == null ? Set.of() : Set.copyOf(roles)` 保存到角色集合。
        roles = roles == null ? Set.of() : Set.copyOf(roles);
        // 把 `permissions == null ? Set.of() : Set.copyOf(permissions)` 保存到权限集合。
        permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
    }

    // 在当前权限快照中精确检查给定权限码。
    public boolean hasPermission(String permission) {
        // 返回 `permissions.contains(permission)`，作为当前方法的处理结果。
        return permissions.contains(permission);
    }
}
