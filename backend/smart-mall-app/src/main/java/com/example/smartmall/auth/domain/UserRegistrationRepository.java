// 声明用户注册所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 定义用户注册端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface UserRegistrationRepository {

    // 检查用户名或手机号摘要是否已被占用。
    boolean accountExists(String normalizedUsername, byte[] mobileHash);

    // 查找必须存在且有效的角色 ID。
    long requireActiveRoleId(String roleCode);

    // 向测试数据库插入合成用户，并配置测试所需角色关系。
    void createUser(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收标准化用户名，供本方法或记录组件使用。
            String normalizedUsername,
            // 接收手机号密文，供本方法或记录组件使用。
            byte[] mobileCipher,
            // 接收手机号查询摘要，供本方法或记录组件使用。
            byte[] mobileHash,
            // 接收不可逆密码散列，供本方法或记录组件使用。
            String passwordHash);

    // 建立新用户与默认角色的关联。
    void assignRole(long userId, long roleId);
}
