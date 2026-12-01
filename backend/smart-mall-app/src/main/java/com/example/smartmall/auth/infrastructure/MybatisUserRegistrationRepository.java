// 声明用户注册所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 UserRegistrationRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserRegistrationRepository;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 用户注册：实现数据库、缓存或密码学等基础设施适配。
public class MybatisUserRegistrationRepository implements UserRegistrationRepository {

    // 声明注册用户和默认角色的数据库映射数据库映射器依赖，由构造器注入后供业务使用。
    private final UserRegistrationMapper mapper;

    // 通过构造器接收用户注册所需依赖，并保存供后续业务调用。
    public MybatisUserRegistrationRepository(UserRegistrationMapper mapper) {
        // 保存注册用户和默认角色的数据库映射数据库映射器依赖或配置，供实例方法复用。
        this.mapper = mapper;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 检查用户名或手机号摘要是否已被占用。
    public boolean accountExists(String normalizedUsername, byte[] mobileHash) {
        // 返回统计activeAccounts的结果。
        return mapper.countActiveAccounts(normalizedUsername, mobileHash) > 0;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 查找必须存在且有效的角色 ID。
    public long requireActiveRoleId(String roleCode) {
        // 取得查询activeRoleId的结果，保存为角色 ID供后续使用。
        Long roleId = mapper.findActiveRoleId(roleCode);
        // 若角色 ID为空，进入此分支处理。
        if (roleId == null) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Required active role is missing: " + roleCode);
        }
        // 返回角色 ID。
        return roleId;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 向测试数据库插入合成用户，并配置测试所需角色关系。
    public void createUser(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收标准化用户名，供本方法或记录组件使用。
            String normalizedUsername,
            // 接收手机号密文，供本方法或记录组件使用。
            byte[] mobileCipher,
            // 接收手机号查询摘要，供本方法或记录组件使用。
            byte[] mobileHash,
            // 接收不可逆密码散列，供本方法或记录组件使用。
            String passwordHash) {
        // 传入insertUser的结果，对应上方调用或结果构造中的参数。
        requireSingleRow(mapper.insertUser(
                // 传入用户 ID，对应上方调用或结果构造中的参数。
                userId,
                // 传入标准化用户名，对应上方调用或结果构造中的参数。
                normalizedUsername,
                // 传入手机号密文，对应上方调用或结果构造中的参数。
                mobileCipher,
                // 传入手机号查询摘要，对应上方调用或结果构造中的参数。
                mobileHash,
                // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
                passwordHash), "user");
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 建立新用户与默认角色的关联。
    public void assignRole(long userId, long roleId) {
        // 传入insertUserRole的结果，对应上方调用或结果构造中的参数。
        requireSingleRow(mapper.insertUserRole(userId, roleId), "user role");
    }

    // 要求数据库恰好变更一行，防止丢失更新被当作成功。
    private void requireSingleRow(int affectedRows, String operation) {
        // 若当前数据与业务边界比较所得的判定，进入此分支处理。
        if (affectedRows != 1) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Expected one row while creating " + operation);
        }
    }
}
