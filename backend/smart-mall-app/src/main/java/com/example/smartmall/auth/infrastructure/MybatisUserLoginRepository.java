// 声明用户名或手机号登录所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 LoginAccount：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.LoginAccount;
// 引入 UserLoginRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserLoginRepository;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 用户名或手机号登录：实现数据库、缓存或密码学等基础设施适配。
public class MybatisUserLoginRepository implements UserLoginRepository {

    // 声明登录账号与失败计数的数据库映射数据库映射器依赖，由构造器注入后供业务使用。
    private final UserLoginMapper mapper;

    // 通过构造器接收用户名或手机号登录所需依赖，并保存供后续业务调用。
    public MybatisUserLoginRepository(UserLoginMapper mapper) {
        // 保存登录账号与失败计数的数据库映射数据库映射器依赖或配置，供实例方法复用。
        this.mapper = mapper;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按标准化用户名加锁查询登录账号。
    public Optional<LoginAccount> findByUsernameForUpdate(String normalizedUsername) {
        // 将查询命中或缺失转换为显式可选结果返回。
        return Optional.ofNullable(mapper.findByUsernameForUpdate(normalizedUsername));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按手机号摘要加锁查询登录账号。
    public Optional<LoginAccount> findByMobileHashForUpdate(byte[] mobileHash) {
        // 将查询命中或缺失转换为显式可选结果返回。
        return Optional.ofNullable(mapper.findByMobileHashForUpdate(mobileHash));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按失败窗口更新错误次数，达到上限时写入锁定状态与截止时间。
    public void recordFailure(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收本次累计登录失败次数，供本方法或记录组件使用。
            int failedCount,
            // 接收失败计数窗口开始时间，供本方法或记录组件使用。
            LocalDateTime windowStartedAt,
            // 接收状态编码，供本方法或记录组件使用。
            String status,
            // 接收账号锁定截止时间，供本方法或记录组件使用。
            LocalDateTime lockedUntil) {
        // 更新failure。
        requireSingleRow(mapper.updateFailure(
                // 传入用户 ID、本次累计登录失败次数、失败计数窗口开始时间、状态编码、账号锁定截止时间，按上方方法或记录构造器的参数顺序绑定。
                userId, failedCount, windowStartedAt, status, lockedUntil));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 记录登录成功并复位失败计数及锁定信息。
    public void recordSuccess(long userId, LocalDateTime loginAt) {
        // 更新success。
        requireSingleRow(mapper.updateSuccess(userId, loginAt));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 读取用户当前有效的角色编码。
    public List<String> findActiveRoleCodes(long userId) {
        // 返回集合的不可变副本，防止外部修改快照。
        return List.copyOf(mapper.findActiveRoleCodes(userId));
    }

    // 要求数据库恰好变更一行，防止丢失更新被当作成功。
    private void requireSingleRow(int affectedRows) {
        // 若当前数据与业务边界比较所得的判定，进入此分支处理。
        if (affectedRows != 1) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Expected one user login row to be updated");
        }
    }
}
