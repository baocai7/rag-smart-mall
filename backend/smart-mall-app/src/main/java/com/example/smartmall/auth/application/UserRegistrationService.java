// 声明用户注册所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 AccountNormalizer：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccountNormalizer;
// 引入 MobileProtector：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.MobileProtector;
// 引入 ProtectedMobile：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.ProtectedMobile;
// 引入 UserIdGenerator：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserIdGenerator;
// 引入 UserRegistrationRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserRegistrationRepository;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 DataIntegrityViolationException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataIntegrityViolationException;
// 引入 PasswordEncoder：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.crypto.password.PasswordEncoder;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 用户注册：标准化账号，加密手机号并保存查询摘要，散列密码，创建用户并分配默认客户角色。
public class UserRegistrationService {

    // 约定 CUSTOMER_ROLE：注册时分配的默认客户角色。
    private static final String CUSTOMER_ROLE = "CUSTOMER";
    // 约定 ACCOUNT_EXISTS_MESSAGE：对外返回的统一错误提示，避免暴露底层细节。
    private static final String ACCOUNT_EXISTS_MESSAGE = "An account with the supplied credentials already exists.";

    // 声明用户注册数据仓储依赖，由构造器注入后供业务使用。
    private final UserRegistrationRepository repository;
    // 声明手机号加解密组件依赖，由构造器注入后供业务使用。
    private final MobileProtector mobileProtector;
    // 声明用户主键生成器依赖，由构造器注入后供业务使用。
    private final UserIdGenerator userIdGenerator;
    // 声明密码散列与匹配组件依赖，由构造器注入后供业务使用。
    private final PasswordEncoder passwordEncoder;

    // 通过构造器接收用户注册所需依赖，并保存供后续业务调用。
    public UserRegistrationService(
            // 接收用户注册数据仓储，供本方法或记录组件使用。
            UserRegistrationRepository repository,
            // 接收手机号加解密组件，供本方法或记录组件使用。
            MobileProtector mobileProtector,
            // 接收用户主键生成器，供本方法或记录组件使用。
            UserIdGenerator userIdGenerator,
            // 接收密码散列与匹配组件，供本方法或记录组件使用。
            PasswordEncoder passwordEncoder) {
        // 保存用户注册数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存手机号加解密组件依赖或配置，供实例方法复用。
        this.mobileProtector = mobileProtector;
        // 保存用户主键生成器依赖或配置，供实例方法复用。
        this.userIdGenerator = userIdGenerator;
        // 保存密码散列与匹配组件依赖或配置，供实例方法复用。
        this.passwordEncoder = passwordEncoder;
    }

    // 声明事务边界。
    @Transactional
    // 校验注册信息，创建用户及默认角色。
    public RegisteredUser register(RegisterUserCommand command) {
        // 取得去空格并按稳定 Locale 转成小写的用户名，保存为规范化用户名供后续使用。
        String username = AccountNormalizer.username(command.username());
        // 取得去除首尾空格的手机号，保存为手机号供后续使用。
        String phone = AccountNormalizer.phone(command.phone());
        // 取得按用途加密后的敏感数据，保存为手机号数据供后续使用。
        ProtectedMobile mobile = mobileProtector.protect(phone);

        // 若检查用户名或手机号摘要是否已被占用的结果，进入此分支处理。
        if (repository.accountExists(username, mobile.lookupHash())) {
            // 检查用户名或手机号摘要是否已被占用。
            throw accountExists();
        }

        // 取得用户主键生成器中的nextId，保存为用户 ID供后续使用。
        long userId = userIdGenerator.nextId();
        // 取得查找必须存在且有效的角色 ID的结果，保存为默认客户角色 ID供后续使用。
        long customerRoleId = repository.requireActiveRoleId(CUSTOMER_ROLE);
        // 取得密码编码器生成的不可逆密码散列，保存为不可逆密码散列供后续使用。
        String passwordHash = passwordEncoder.encode(command.password());

        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 向测试数据库插入合成用户，并配置测试所需角色关系。
            repository.createUser(
                    // 传入用户 ID，对应上方调用或结果构造中的参数。
                    userId,
                    // 传入规范化用户名，对应上方调用或结果构造中的参数。
                    username,
                    // 传入手机号数据中的加密后的字节数据，对应上方调用或结果构造中的参数。
                    mobile.cipherText(),
                    // 传入手机号数据中的手机号查询摘要，对应上方调用或结果构造中的参数。
                    mobile.lookupHash(),
                    // 传入不可逆密码散列，对应上方调用或结果构造中的参数。
                    passwordHash);
        // 兜底处理并发注册造成的唯一约束冲突，返回统一账号已存在错误。
        } catch (DataIntegrityViolationException exception) {
            // 检查用户名或手机号摘要是否已被占用。
            throw accountExists();
        }
        // 建立新用户与默认角色的关联。
        repository.assignRole(userId, customerRoleId);

        // 构造并返回新注册用户对象，字段按下方实参组织。
        return new RegisteredUser(userId, username, List.of(CUSTOMER_ROLE));
    }

    // 检查用户名或手机号摘要是否已被占用。
    private ApiException accountExists() {
        // 返回状态或版本冲突错误对应的异常对象。
        return new ApiException(ErrorCode.STATE_CONFLICT, ACCOUNT_EXISTS_MESSAGE);
    }
}
