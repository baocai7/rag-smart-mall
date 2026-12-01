// 声明登录账号与失败计数的数据库映射所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 LoginAccount：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.LoginAccount;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Mapper：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Mapper;
// 引入 Param：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Param;
// 引入 Select：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Select;
// 引入 Update：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Update;

// 通过该注解声明框架绑定、测试配置或映射规则。
@Mapper
// 定义登录账号与失败计数的数据库映射端口契约，将业务规则与数据库、缓存或加密实现解耦。
interface UserLoginMapper {

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Select("""
            SELECT id,
                   username,
                   password_hash AS passwordHash,
                   status,
                   failed_login_count AS failedLoginCount,
                   failed_login_window_started_at AS failedLoginWindowStartedAt,
                   locked_until AS lockedUntil
            FROM sys_user
            WHERE username = #{username} AND deleted_at IS NULL
            FOR UPDATE
            """)
    // 按标准化用户名加锁查询登录账号。
    LoginAccount findByUsernameForUpdate(@Param("username") String username);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Select("""
            SELECT id,
                   username,
                   password_hash AS passwordHash,
                   status,
                   failed_login_count AS failedLoginCount,
                   failed_login_window_started_at AS failedLoginWindowStartedAt,
                   locked_until AS lockedUntil
            FROM sys_user
            WHERE mobile_hash = #{mobileHash} AND deleted_at IS NULL
            FOR UPDATE
            """)
    // 按手机号摘要加锁查询登录账号。
    LoginAccount findByMobileHashForUpdate(@Param("mobileHash") byte[] mobileHash);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Update("""
            UPDATE sys_user
            SET failed_login_count = #{failedCount},
                failed_login_window_started_at = #{windowStartedAt},
                status = #{status},
                locked_until = #{lockedUntil}
            WHERE id = #{userId} AND deleted_at IS NULL
            """)
    // 更新failure。
    int updateFailure(
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("userId") long userId,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("failedCount") int failedCount,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("windowStartedAt") LocalDateTime windowStartedAt,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("status") String status,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("lockedUntil") LocalDateTime lockedUntil);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Update("""
            UPDATE sys_user
            SET failed_login_count = 0,
                failed_login_window_started_at = NULL,
                status = 'ACTIVE',
                locked_until = NULL,
                last_login_at = #{loginAt}
            WHERE id = #{userId} AND deleted_at IS NULL
            """)
    // 更新success。
    int updateSuccess(@Param("userId") long userId, @Param("loginAt") LocalDateTime loginAt);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Select("""
            SELECT r.role_code
            FROM sys_user_role ur
            JOIN sys_role r ON r.id = ur.role_id
            WHERE ur.user_id = #{userId} AND r.status = 'ACTIVE'
            ORDER BY r.role_code
            """)
    // 读取用户当前有效的角色编码。
    List<String> findActiveRoleCodes(@Param("userId") long userId);
}
