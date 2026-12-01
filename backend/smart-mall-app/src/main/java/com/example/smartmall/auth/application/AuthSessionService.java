// 声明访问令牌与刷新会话所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 AccessToken：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccessToken;
// 引入 AccessTokenIssuer：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入 AuthSessionRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AuthSessionRepository;
// 引入 RefreshSession：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.RefreshSession;
// 引入 SecureTokenGenerator：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SecureTokenGenerator;
// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 SessionAccount：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SessionAccount;
// 引入 SessionIdGenerator：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SessionIdGenerator;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Clock：处理业务时间、时区及有效期。
import java.time.Clock;
// 引入 Duration：处理业务时间、时区及有效期。
import java.time.Duration;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 ZoneOffset：处理业务时间、时区及有效期。
import java.time.ZoneOffset;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 认证会话：签发和轮换刷新令牌，仅持久化令牌摘要；发现失效、重放或轮换竞争时撤销整个令牌族。
public class AuthSessionService {

    // 约定 ACTIVE：持久化记录的有效状态编码。
    private static final String ACTIVE = "ACTIVE";

    // 声明访问令牌与刷新会话数据仓储依赖，由构造器注入后供业务使用。
    private final AuthSessionRepository repository;
    // 声明刷新会话主键生成器依赖，由构造器注入后供业务使用。
    private final SessionIdGenerator sessionIdGenerator;
    // 声明随机令牌及令牌摘要生成器依赖，由构造器注入后供业务使用。
    private final SecureTokenGenerator tokenGenerator;
    // 声明访问令牌签发器依赖，由构造器注入后供业务使用。
    private final AccessTokenIssuer accessTokenIssuer;
    // 声明带密钥的敏感值摘要组件依赖，由构造器注入后供业务使用。
    private final SensitiveValueHasher sensitiveValueHasher;
    // 声明认证令牌参数绑定配置依赖，由构造器注入后供业务使用。
    private final AuthTokenProperties properties;
    // 声明令牌族标识生成器依赖，由构造器注入后供业务使用。
    private final TraceIdGenerator familyIdGenerator;
    // 声明可注入时钟依赖，由构造器注入后供业务使用。
    private final Clock clock;

    // 通过构造器接收访问令牌与刷新会话所需依赖，并保存供后续业务调用。
    public AuthSessionService(
            // 接收访问令牌与刷新会话数据仓储，供本方法或记录组件使用。
            AuthSessionRepository repository,
            // 接收刷新会话主键生成器，供本方法或记录组件使用。
            SessionIdGenerator sessionIdGenerator,
            // 接收随机令牌及令牌摘要生成器，供本方法或记录组件使用。
            SecureTokenGenerator tokenGenerator,
            // 接收访问令牌签发器，供本方法或记录组件使用。
            AccessTokenIssuer accessTokenIssuer,
            // 接收带密钥的敏感值摘要组件，供本方法或记录组件使用。
            SensitiveValueHasher sensitiveValueHasher,
            // 接收认证令牌参数绑定配置，供本方法或记录组件使用。
            AuthTokenProperties properties,
            // 接收令牌族标识生成器，供本方法或记录组件使用。
            TraceIdGenerator familyIdGenerator,
            // 接收可注入时钟，供本方法或记录组件使用。
            Clock clock) {
        // 保存访问令牌与刷新会话数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存刷新会话主键生成器依赖或配置，供实例方法复用。
        this.sessionIdGenerator = sessionIdGenerator;
        // 保存随机令牌及令牌摘要生成器依赖或配置，供实例方法复用。
        this.tokenGenerator = tokenGenerator;
        // 保存访问令牌签发器依赖或配置，供实例方法复用。
        this.accessTokenIssuer = accessTokenIssuer;
        // 保存带密钥的敏感值摘要组件依赖或配置，供实例方法复用。
        this.sensitiveValueHasher = sensitiveValueHasher;
        // 保存认证令牌参数绑定配置依赖或配置，供实例方法复用。
        this.properties = properties;
        // 保存令牌族标识生成器依赖或配置，供实例方法复用。
        this.familyIdGenerator = familyIdGenerator;
        // 保存可注入时钟依赖或配置，供实例方法复用。
        this.clock = clock;
    }

    // 声明事务边界。
    @Transactional
    // 签发访问令牌与刷新会话。
    public IssuedAuthSession issue(
            // 接收用户数据，供本方法或记录组件使用。
            AuthenticatedUser user,
            // 接收对端连接地址，供本方法或记录组件使用。
            String clientAddress,
            // 接收客户端 User-Agent，供本方法或记录组件使用。
            String userAgent) {
        // 取得注入时钟的当前时间，保存为当前 UTC 时间供后续使用。
        Instant now = clock.instant();
        // 按当前时刻加刷新令牌 TTL 确定整个新令牌族的到期点。
        Instant refreshExpiresAt = now.plus(properties.refreshTtl());
        // 取得随机令牌及令牌摘要生成器中的nextToken，保存为刷新令牌原文供后续使用。
        String refreshToken = tokenGenerator.nextToken();
        // 创建访问令牌与刷新会话记录。
        repository.create(new RefreshSession(
                // 传入刷新会话主键生成器中的nextId，对应上方调用或结果构造中的参数。
                sessionIdGenerator.nextId(),
                // 传入用户数据中的记录 ID，对应上方调用或结果构造中的参数。
                user.id(),
                // 传入令牌族标识生成器中的next，对应上方调用或结果构造中的参数。
                familyIdGenerator.next(),
                // 传入随机令牌及令牌摘要生成器经 hash 处理得到的业务值，对应上方调用或结果构造中的参数。
                tokenGenerator.hash(refreshToken),
                // 传入空客户端信息返回空值，有值时加用途前缀后计算摘要的结果，对应上方调用或结果构造中的参数。
                optionalHash("session-ip:", clientAddress),
                // 传入空客户端信息返回空值，有值时加用途前缀后计算摘要的结果，对应上方调用或结果构造中的参数。
                optionalHash("session-user-agent:", userAgent),
                // 向上方调用传入ACTIVE。
                ACTIVE,
                // 传入按 UTC 转换的业务时间，对应上方调用或结果构造中的参数。
                LocalDateTime.ofInstant(refreshExpiresAt, ZoneOffset.UTC),
                // 传入空值，对应上方调用或结果构造中的参数。
                null,
                // 传入按 UTC 转换的业务时间，对应上方调用或结果构造中的参数。
                LocalDateTime.ofInstant(now, ZoneOffset.UTC)));
        // 返回签发访问令牌并组合刷新令牌、CSRF 值和有效期的结果。
        return issued(user, refreshToken, refreshExpiresAt);
    }

    // 声明事务边界，指定业务异常不回滚，以保留失败计数或会话撤销结果。
    @Transactional(noRollbackFor = InvalidSessionException.class)
    // 校验并轮换刷新会话，签发新访问令牌。
    public IssuedAuthSession refresh(
            // 接收刷新令牌原文，供本方法或记录组件使用。
            String refreshToken,
            // 接收对端连接地址，供本方法或记录组件使用。
            String clientAddress,
            // 接收客户端 User-Agent，供本方法或记录组件使用。
            String userAgent) {
        // 取得按刷新令牌摘要锁定会话记录的结果，保存为待处理的刷新会话记录供后续使用。
        RefreshSession current = repository.findByRefreshTokenHashForUpdate(tokenGenerator.hash(refreshToken))
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(InvalidSessionException::new);
        // 取得注入时钟的当前时间，保存为当前 UTC 时间供后续使用。
        Instant now = clock.instant();
        // 取得按 UTC 转换的业务时间，保存为当前 UTC 本地时间供后续使用。
        LocalDateTime nowUtc = LocalDateTime.ofInstant(now, ZoneOffset.UTC);

        // 旧令牌已轮换、已撤销或已过期时，视为无效使用并撤销同族所有刷新会话。
        if (!ACTIVE.equals(current.status()) || !current.expiresAt().isAfter(nowUtc)) {
            // 撤销该令牌族的刷新会话，使已复制的旧刷新令牌无法继续换取新会话。
            repository.revokeFamily(current.tokenFamilyId(), nowUtc);
            // 抛出 InvalidSessionException，阻止无效数据或失败状态继续处理。
            throw new InvalidSessionException();
        }

        // 取得读取刷新会话所属的有效账号及角色的结果，保存为登录账号或账号记录供后续使用。
        SessionAccount account = repository.findActiveAccount(current.userId())
                // 无现有值时执行下方备用逻辑。
                .orElseGet(() -> {
                    // 撤销该令牌族的刷新会话，使已复制的旧刷新令牌无法继续换取新会话。
                    repository.revokeFamily(current.tokenFamilyId(), nowUtc);
                    // 抛出 InvalidSessionException，阻止无效数据或失败状态继续处理。
                    throw new InvalidSessionException();
                });

        // 尝试把 ACTIVE 旧会话原子改为 ROTATED；失败表明其他请求已抢先轮换，随后撤销整族。
        if (!repository.markRotated(current.id(), nowUtc)) {
            // 撤销该令牌族的刷新会话，使已复制的旧刷新令牌无法继续换取新会话。
            repository.revokeFamily(current.tokenFamilyId(), nowUtc);
            // 抛出 InvalidSessionException，阻止无效数据或失败状态继续处理。
            throw new InvalidSessionException();
        }

        // 取得随机令牌及令牌摘要生成器中的nextToken，保存为轮换后的刷新令牌原文供后续使用。
        String nextRefreshToken = tokenGenerator.nextToken();
        // 创建访问令牌与刷新会话记录。
        repository.create(new RefreshSession(
                // 传入刷新会话主键生成器中的nextId，对应上方调用或结果构造中的参数。
                sessionIdGenerator.nextId(),
                // 传入登录账号或账号记录中的记录 ID，对应上方调用或结果构造中的参数。
                account.id(),
                // 传入待处理的刷新会话记录中的刷新令牌族标识，对应上方调用或结果构造中的参数。
                current.tokenFamilyId(),
                // 传入随机令牌及令牌摘要生成器经 hash 处理得到的业务值，对应上方调用或结果构造中的参数。
                tokenGenerator.hash(nextRefreshToken),
                // 传入空客户端信息返回空值，有值时加用途前缀后计算摘要的结果，对应上方调用或结果构造中的参数。
                optionalHash("session-ip:", clientAddress),
                // 传入空客户端信息返回空值，有值时加用途前缀后计算摘要的结果，对应上方调用或结果构造中的参数。
                optionalHash("session-user-agent:", userAgent),
                // 向上方调用传入ACTIVE。
                ACTIVE,
                // 轮换后继承原会话到期点，不因刷新而延长该令牌族的总寿命。
                current.expiresAt(),
                // 传入空值，对应上方调用或结果构造中的参数。
                null,
                // 传入当前 UTC 本地时间，对应上方调用或结果构造中的参数。
                nowUtc));

        // 取得认证成功的用户对象，保存为用户数据供后续使用。
        AuthenticatedUser user = new AuthenticatedUser(account.id(), account.username(), account.roles());
        // 返回签发访问令牌并组合刷新令牌、CSRF 值和有效期的结果。
        return issued(
                // 传入用户数据，对应上方调用或结果构造中的参数。
                user,
                // 传入轮换后的刷新令牌原文，对应上方调用或结果构造中的参数。
                nextRefreshToken,
                // 传入待处理的刷新会话记录经 expiresAt 处理得到的业务值，对应上方调用或结果构造中的参数。
                current.expiresAt().toInstant(ZoneOffset.UTC));
    }

    // 声明事务边界。
    @Transactional
    // 撤销刷新会话所属令牌族。
    public void logout(String refreshToken) {
        // 若刷新令牌原文为空或文本空白，进入此分支处理。
        if (refreshToken == null || refreshToken.isBlank()) {
            // 当前条件下无需后续处理，直接结束本次调用。
            return;
        }
        // 按刷新令牌摘要锁定会话记录。
        repository.findByRefreshTokenHashForUpdate(tokenGenerator.hash(refreshToken))
                // 撤销同一令牌族的刷新会话。
                .ifPresent(session -> repository.revokeFamily(
                        // 传入认证会话中的刷新令牌族标识，对应上方调用或结果构造中的参数。
                        session.tokenFamilyId(),
                        // 传入按 UTC 转换的业务时间，对应上方调用或结果构造中的参数。
                        LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)));
    }

    // 签发访问令牌并组合刷新令牌、CSRF 值和有效期。
    private IssuedAuthSession issued(
            // 接收用户数据，供本方法或记录组件使用。
            AuthenticatedUser user,
            // 接收刷新令牌原文，供本方法或记录组件使用。
            String refreshToken,
            // 接收刷新会话失效时间，供本方法或记录组件使用。
            Instant refreshExpiresAt) {
        // 取得访问令牌签发器经 issue 处理得到的业务值，保存为访问令牌供后续使用。
        AccessToken accessToken = accessTokenIssuer.issue(user.id(), user.username(), user.roles());
        // 构造并返回已签发的令牌及会话对象，字段按下方实参组织。
        return new IssuedAuthSession(
                // 传入用户数据，对应上方调用或结果构造中的参数。
                user,
                // 传入访问令牌中的当前待校验值，对应上方调用或结果构造中的参数。
                accessToken.value(),
                // 计算访问令牌剩余秒数，并把时钟边界造成的负值截为零。
                Math.max(0, Duration.between(clock.instant(), accessToken.expiresAt()).toSeconds()),
                // 传入刷新令牌原文，对应上方调用或结果构造中的参数。
                refreshToken,
                // 额外生成随机 CSRF 校验值，与新会话一起返回给 Cookie 管理器。
                tokenGenerator.nextToken(),
                // 传入刷新会话失效时间，对应上方调用或结果构造中的参数。
                refreshExpiresAt);
    }

    // 空客户端信息返回空值，有值时加用途前缀后计算摘要。
    private byte[] optionalHash(String purpose, String value) {
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return value == null || value.isBlank()
                // 条件成立时采用空值。
                ? null
                // 条件不成立时采用带用途隔离的敏感值摘要。
                : sensitiveValueHasher.hash(purpose + value);
    }
}
