// 声明用户名或手机号登录所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 AccountNormalizer：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccountNormalizer;
// 引入 LoginAccount：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.LoginAccount;
// 引入 LoginPolicy：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.LoginPolicy;
// 引入 LoginRateLimiter：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.LoginRateLimiter;
// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 UserLoginRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserLoginRepository;
// 引入 Clock：处理业务时间、时区及有效期。
import java.time.Clock;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 ZoneOffset：处理业务时间、时区及有效期。
import java.time.ZoneOffset;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 PasswordEncoder：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.crypto.password.PasswordEncoder;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 账号登录：先检查 IP 和账号限流，再锁定账号校验密码；维护失败窗口与锁定状态，成功后读取有效角色。
public class UserLoginService {

    // 约定 ACTIVE：持久化记录的有效状态编码。
    private static final String ACTIVE = "ACTIVE";
    // 约定 LOCKED：登录失败达到阈值后的账号锁定状态。
    private static final String LOCKED = "LOCKED";
    // 声明用户名或手机号登录数据仓储依赖，由构造器注入后供业务使用。
    private final UserLoginRepository repository;
    // 声明带密钥的敏感值摘要组件依赖，由构造器注入后供业务使用。
    private final SensitiveValueHasher sensitiveValueHasher;
    // 声明登录 IP 与账号限流器依赖，由构造器注入后供业务使用。
    private final LoginRateLimiter rateLimiter;
    // 声明当前策略依赖，由构造器注入后供业务使用。
    private final LoginPolicy policy;
    // 声明密码散列与匹配组件依赖，由构造器注入后供业务使用。
    private final PasswordEncoder passwordEncoder;
    // 声明可注入时钟依赖，由构造器注入后供业务使用。
    private final Clock clock;
    // 声明用于不存在账号的占位密码散列依赖，由构造器注入后供业务使用。
    private final String dummyPasswordHash;

    // 通过构造器接收用户名或手机号登录所需依赖，并保存供后续业务调用。
    public UserLoginService(
            // 接收用户名或手机号登录数据仓储，供本方法或记录组件使用。
            UserLoginRepository repository,
            // 接收带密钥的敏感值摘要组件，供本方法或记录组件使用。
            SensitiveValueHasher sensitiveValueHasher,
            // 接收登录 IP 与账号限流器，供本方法或记录组件使用。
            LoginRateLimiter rateLimiter,
            // 接收当前策略，供本方法或记录组件使用。
            LoginPolicy policy,
            // 接收密码散列与匹配组件，供本方法或记录组件使用。
            PasswordEncoder passwordEncoder,
            // 接收可注入时钟，供本方法或记录组件使用。
            Clock clock) {
        // 保存用户名或手机号登录数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存带密钥的敏感值摘要组件依赖或配置，供实例方法复用。
        this.sensitiveValueHasher = sensitiveValueHasher;
        // 保存登录 IP 与账号限流器依赖或配置，供实例方法复用。
        this.rateLimiter = rateLimiter;
        // 保存当前策略依赖或配置，供实例方法复用。
        this.policy = policy;
        // 保存密码散列与匹配组件依赖或配置，供实例方法复用。
        this.passwordEncoder = passwordEncoder;
        // 保存可注入时钟依赖或配置，供实例方法复用。
        this.clock = clock;
        // 预生成不可登录的占位密码散列，使不存在账号的请求也执行一次密码匹配，减少时序差异。
        this.dummyPasswordHash = passwordEncoder.encode("dummy-password-never-used");
    }

    // 声明事务边界，指定业务异常不回滚，以保留失败计数或会话撤销结果。
    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    // 校验账号、密码、限流与锁定状态。
    public AuthenticatedUser login(LoginUserCommand command) {
        // 把用户名去空格并统一成小写；手机号也先去除首尾空格，确保查询和限流使用相同账号值。
        String account = AccountNormalizer.loginAccount(command.account());
        // 在访问账号数据前，分别校验当前客户端地址和标准化账号的登录尝试频率。
        rateLimiter.checkAllowed(command.clientAddress(), account);

        // 判断输入是否为手机号；手机号走摘要查询，否则走用户名查询，两条路径都锁定账号行。
        Optional<LoginAccount> accountResult = AccountNormalizer.isPhone(account)
                // 按手机号摘要加锁查询登录账号。
                ? repository.findByMobileHashForUpdate(sensitiveValueHasher.hash(account))
                // 按标准化用户名加锁查询登录账号。
                : repository.findByUsernameForUpdate(account);

        // 若按用户名或手机号摘要未查到登录账号，进入此分支处理。
        if (accountResult.isEmpty()) {
            // 即使账号不存在也执行密码散列匹配，以减少账号枚举的时序差异。
            passwordEncoder.matches(command.password(), dummyPasswordHash);
            // 统一表示账号或密码不正确，避免暴露账号是否存在。
            throw invalidCredentials();
        }

        // 取得账号加锁查询结果中已经确认存在的记录，保存为数据库中的登录账号状态供后续使用。
        LoginAccount loginAccount = accountResult.orElseThrow();
        // 取得明文密码与已存散列的匹配结果，保存为密码匹配结果供后续使用。
        boolean passwordMatches = passwordEncoder.matches(command.password(), loginAccount.passwordHash());
        // 取得按 UTC 转换的业务时间，保存为当前 UTC 时间供后续使用。
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);

        // 若账号既非有效状态，也非可按锁定时间进一步检查的锁定状态，进入此分支处理。
        if (!ACTIVE.equals(loginAccount.status()) && !LOCKED.equals(loginAccount.status())) {
            // 统一表示账号或密码不正确，避免暴露账号是否存在。
            throw invalidCredentials();
        }
        // 若账号处于锁定状态，并继续检查锁定截止时间，进入此分支处理。
        if (LOCKED.equals(loginAccount.status())
                // 锁定账号只有配置了截止时间，才继续比较是否仍处于锁定期。
                && loginAccount.lockedUntil() != null
                // 锁定截止时间仍晚于当前时刻时拒绝登录；已到期的锁定账号可继续校验密码。
                && loginAccount.lockedUntil().isAfter(now)) {
            // 统一表示账号或密码不正确，避免暴露账号是否存在。
            throw invalidCredentials();
        }

        // 若密码不匹配，进入此分支处理。
        if (!passwordMatches) {
            // 按失败窗口更新错误次数，达到上限时写入锁定状态与截止时间。
            recordFailure(loginAccount, now);
            // 统一表示账号或密码不正确，避免暴露账号是否存在。
            throw invalidCredentials();
        }

        // 记录登录成功并复位失败计数及锁定信息。
        repository.recordSuccess(loginAccount.id(), now);
        // 构造并返回认证成功的用户对象，字段按下方实参组织。
        return new AuthenticatedUser(
                // 传入数据库中的登录账号状态中的记录 ID，对应上方调用或结果构造中的参数。
                loginAccount.id(),
                // 传入数据库中的登录账号状态中的规范化用户名，对应上方调用或结果构造中的参数。
                loginAccount.username(),
                // 读取用户当前有效的角色编码。
                repository.findActiveRoleCodes(loginAccount.id()));
    }

    // 按失败窗口更新错误次数，达到上限时写入锁定状态与截止时间。
    private void recordFailure(LoginAccount account, LocalDateTime now) {
        // 取得上次登录失败窗口的起点，用于决定本次失败是否重新计数。
        LocalDateTime windowStartedAt = account.failedLoginWindowStartedAt();
        // 从未失败过，或旧统计窗口已结束时，当前失败成为新窗口的第一次。
        boolean newWindow = windowStartedAt == null
                // 旧窗口起点加上统计时长后若已不晚于现在，则旧失败次数不再累计。
                || !windowStartedAt.plus(policy.failureWindow()).isAfter(now);
        // 新窗口从一次失败开始计数，否则在数据库保存的失败次数上加一。
        int failedCount = newWindow ? 1 : account.failedLoginCount() + 1;
        // 新窗口使用当前时刻作为起点，原窗口继续复用原起点。
        LocalDateTime effectiveWindowStart = newWindow ? now : windowStartedAt;
        // 达到或超过允许失败次数即需要锁定账号。
        boolean shouldLock = failedCount >= policy.maxFailures();

        // 按失败窗口更新错误次数，达到上限时写入锁定状态与截止时间。
        repository.recordFailure(
                // 传入登录账号或账号记录中的记录 ID，对应上方调用或结果构造中的参数。
                account.id(),
                // 传入按上限截断后的计算值，对应上方调用或结果构造中的参数。
                Math.min(failedCount, policy.maxFailures()),
                // 传入本次实际采用的窗口开始时间，对应上方调用或结果构造中的参数。
                effectiveWindowStart,
                // 达到阈值保存 LOCKED，否则保持 ACTIVE。
                shouldLock ? LOCKED : ACTIVE,
                // 需要锁定时写入当前时刻加锁定时长；未锁定时清空锁定截止时间。
                shouldLock ? now.plus(policy.lockDuration()) : null);
    }

    // 统一表示账号或密码不正确，避免暴露账号是否存在。
    private InvalidCredentialsException invalidCredentials() {
        // 构造并返回InvalidCredentialsException 异常对象，字段按下方实参组织。
        return new InvalidCredentialsException();
    }
}
