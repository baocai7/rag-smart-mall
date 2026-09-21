package com.example.smartmall.auth.infrastructure;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
interface UserRegistrationMapper {

    @Select("""
            SELECT COUNT(*)
            FROM sys_user
            WHERE deleted_at IS NULL
              AND (username = #{username} OR mobile_hash = #{mobileHash})
            """)
    int countActiveAccounts(
            @Param("username") String username,
            @Param("mobileHash") byte[] mobileHash);

    @Select("""
            SELECT id
            FROM sys_role
            WHERE role_code = #{roleCode} AND status = 'ACTIVE'
            """)
    Long findActiveRoleId(@Param("roleCode") String roleCode);

    @Insert("""
            INSERT INTO sys_user
              (id, username, mobile_cipher, mobile_hash, password_hash, nickname, status)
            VALUES
              (#{userId}, #{username}, #{mobileCipher}, #{mobileHash}, #{passwordHash}, #{username}, 'ACTIVE')
            """)
    int insertUser(
            @Param("userId") long userId,
            @Param("username") String username,
            @Param("mobileCipher") byte[] mobileCipher,
            @Param("mobileHash") byte[] mobileHash,
            @Param("passwordHash") String passwordHash);

    @Insert("""
            INSERT INTO sys_user_role (user_id, role_id, assigned_by)
            VALUES (#{userId}, #{roleId}, NULL)
            """)
    int insertUserRole(@Param("userId") long userId, @Param("roleId") long roleId);
}
