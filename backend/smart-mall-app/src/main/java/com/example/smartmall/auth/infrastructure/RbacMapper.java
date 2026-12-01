// 声明角色、权限和用户状态的数据库映射所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Mapper：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Mapper;
// 引入 Param：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Param;
// 引入 Select：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Select;

// 通过该注解声明框架绑定、测试配置或映射规则。
@Mapper
// 定义角色、权限和用户状态的数据库映射端口契约，将业务规则与数据库、缓存或加密实现解耦。
interface RbacMapper {

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Select("""
            SELECT u.id AS userId,
                   u.username,
                   r.role_code AS roleCode,
                   p.permission_code AS permissionCode
            FROM sys_user u
            LEFT JOIN sys_user_role ur ON ur.user_id = u.id
            LEFT JOIN sys_role r ON r.id = ur.role_id AND r.status = 'ACTIVE'
            LEFT JOIN sys_role_permission rp ON rp.role_id = r.id
            LEFT JOIN sys_permission p ON p.id = rp.permission_id
            WHERE u.id = #{userId}
              AND u.status = 'ACTIVE'
              AND u.deleted_at IS NULL
            ORDER BY r.role_code, p.permission_code
            """)
    // 从数据库中关联有效用户、有效角色和权限，组装去重后的授权快照。
    List<AuthorizationRow> findActiveAuthorization(@Param("userId") long userId);

    // 以不可变记录承载角色、权限和用户状态的数据库映射的 AuthorizationRow，供层间传递或形成快照。
    record AuthorizationRow(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收规范化用户名，供本方法或记录组件使用。
            String username,
            // 接收角色编码，供本方法或记录组件使用。
            String roleCode,
            // 接收权限编码，供本方法或记录组件使用。
            String permissionCode) {
    }
}
