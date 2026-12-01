// 声明访问令牌与刷新会话所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 AuthSessionRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AuthSessionRepository;
// 引入 RefreshSession：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.RefreshSession;
// 引入 SessionAccount：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SessionAccount;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 访问令牌与刷新会话：实现数据库、缓存或密码学等基础设施适配。
public class MybatisAuthSessionRepository implements AuthSessionRepository {

    // 声明刷新会话状态的数据库映射数据库映射器依赖，由构造器注入后供业务使用。
    private final AuthSessionMapper mapper;

    // 通过构造器接收访问令牌与刷新会话所需依赖，并保存供后续业务调用。
    public MybatisAuthSessionRepository(AuthSessionMapper mapper) {
        // 保存刷新会话状态的数据库映射数据库映射器依赖或配置，供实例方法复用。
        this.mapper = mapper;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 创建访问令牌与刷新会话记录。
    public void create(RefreshSession session) {
        // 若持久化新的配置版本并返回记录的结果，进入此分支处理。
        if (mapper.insert(session) != 1) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Refresh session was not created");
        }
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 按刷新令牌摘要锁定会话记录。
    public Optional<RefreshSession> findByRefreshTokenHashForUpdate(byte[] refreshTokenHash) {
        // 将查询命中或缺失转换为显式可选结果返回。
        return Optional.ofNullable(mapper.findByRefreshTokenHashForUpdate(refreshTokenHash));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 将仍有效的旧刷新会话原子标记为已轮换。
    public boolean markRotated(long sessionId, LocalDateTime rotatedAt) {
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return mapper.markRotated(sessionId, rotatedAt) == 1;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 撤销同一令牌族的刷新会话。
    public void revokeFamily(String tokenFamilyId, LocalDateTime revokedAt) {
        // 撤销同一令牌族的刷新会话。
        mapper.revokeFamily(tokenFamilyId, revokedAt);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 读取刷新会话所属的有效账号及角色。
    public Optional<SessionAccount> findActiveAccount(long userId) {
        // 取得读取刷新会话所属的有效账号及角色的结果，保存为单条查询结果供后续使用。
        AuthSessionMapper.SessionAccountRow row = mapper.findActiveAccount(userId);
        // 若单条查询结果为空，进入此分支处理。
        if (row == null) {
            // 将查询命中或缺失转换为显式可选结果返回。
            return Optional.empty();
        }
        // 将查询命中或缺失转换为显式可选结果返回。
        return Optional.of(new SessionAccount(
                // 传入单条查询结果中的记录 ID、单条查询结果中的规范化用户名、读取用户当前有效的角色编码的结果，按上方方法或记录构造器的参数顺序绑定。
                row.id(), row.username(), mapper.findActiveRoleCodes(row.id())));
    }
}
