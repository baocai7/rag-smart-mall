// 声明注册用户和默认角色的数据库映射所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 Insert：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Insert;
// 引入 Mapper：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Mapper;
// 引入 Param：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Param;
// 引入 Select：声明 MyBatis SQL 映射与参数绑定。
import org.apache.ibatis.annotations.Select;

// 通过该注解声明框架绑定、测试配置或映射规则。
@Mapper
// 定义注册用户和默认角色的数据库映射端口契约，将业务规则与数据库、缓存或加密实现解耦。
interface UserRegistrationMapper {

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Select("""
            SELECT COUNT(*)
            FROM sys_user
            WHERE deleted_at IS NULL
              AND (username = #{username} OR mobile_hash = #{mobileHash})
            """)
    // 统计activeAccounts。
    int countActiveAccounts(
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("username") String username,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("mobileHash") byte[] mobileHash);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Select("""
            SELECT id
            FROM sys_role
            WHERE role_code = #{roleCode} AND status = 'ACTIVE'
            """)
    // 查询activeRoleId。
    Long findActiveRoleId(@Param("roleCode") String roleCode);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Insert("""
            INSERT INTO sys_user
              (id, username, mobile_cipher, mobile_hash, password_hash, nickname, status)
            VALUES
              (#{userId}, #{username}, #{mobileCipher}, #{mobileHash}, #{passwordHash}, #{username}, 'ACTIVE')
            """)
    // insertUser。
    int insertUser(
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("userId") long userId,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("username") String username,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("mobileCipher") byte[] mobileCipher,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("mobileHash") byte[] mobileHash,
            // 通过该注解声明框架绑定、测试配置或映射规则。
            @Param("passwordHash") String passwordHash);

    // 声明下方 MyBatis 方法执行的参数化 SQL。
    @Insert("""
            INSERT INTO sys_user_role (user_id, role_id, assigned_by)
            VALUES (#{userId}, #{roleId}, NULL)
            """)
    // insertUserRole。
    int insertUserRole(@Param("userId") long userId, @Param("roleId") long roleId);
}
