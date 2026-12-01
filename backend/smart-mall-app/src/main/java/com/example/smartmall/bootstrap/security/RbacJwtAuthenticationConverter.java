// 声明 com.example.smartmall.bootstrap.security 包，归属安全配置与认证适配。
package com.example.smartmall.bootstrap.security;

// 引入 RbacService，用于项目内模块类型。
import com.example.smartmall.auth.application.RbacService;
// 引入 AuthorizationSnapshot，用于项目内模块类型。
import com.example.smartmall.auth.domain.AuthorizationSnapshot;
// 引入 LinkedHashSet，用于集合、空值包装或通用工具。
import java.util.LinkedHashSet;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 Converter，用于Spring 框架组件与集成接口。
import org.springframework.core.convert.converter.Converter;
// 引入 BadCredentialsException，用于Spring 框架组件与集成接口。
import org.springframework.security.authentication.BadCredentialsException;
// 引入 GrantedAuthority，用于Spring 框架组件与集成接口。
import org.springframework.security.core.GrantedAuthority;
// 引入 SimpleGrantedAuthority，用于Spring 框架组件与集成接口。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 引入 Jwt，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.jwt.Jwt;
// 引入 JwtAuthenticationToken，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
// 引入 Component，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Component;
// 引入 DataAccessResourceFailureException，用于Spring 框架组件与集成接口。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入 RecoverableDataAccessException，用于Spring 框架组件与集成接口。
import org.springframework.dao.RecoverableDataAccessException;
// 引入 CannotCreateTransactionException，用于Spring 框架组件与集成接口。
import org.springframework.transaction.CannotCreateTransactionException;

// 将当前类型注册为 Spring 管理的组件。
@Component
// 从 JWT 主体识别用户，再读取当前有效的角色权限生成认证对象；数据库故障转换为脱敏依赖异常。
public class RbacJwtAuthenticationConverter implements Converter<Jwt, JwtAuthenticationToken> {

    // 保存当前角色权限服务（RbacService）；由构造器或依赖注入提供。
    private final RbacService rbacService;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public RbacJwtAuthenticationConverter(RbacService rbacService) {
        // 保存当前角色权限服务，供当前对象后续方法使用。
        this.rbacService = rbacService;
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 解析 JWT 用户 ID，再从当前 RBAC 授权快照生成角色和权限；授权依赖故障与凭证错误分别处理。
    public JwtAuthenticationToken convert(Jwt jwt) {
        // 计算用户ID（long）：`parseUserId(jwt.getSubject())`。
        long userId = parseUserId(jwt.getSubject());
        // 声明快照（AuthorizationSnapshot），稍后根据实际执行结果赋值。
        AuthorizationSnapshot snapshot;
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 把 `rbacService.findActiveAuthorization(userId)` 保存到快照。
            snapshot = rbacService.findActiveAuthorization(userId)
                    // 没有可用结果时抛出当前约定异常，拒绝继续使用缺失值。
                    .orElseThrow(() -> new BadCredentialsException("Account is unavailable"));
        // 捕获 当前分支异常，进入下方统一转换或资源处理逻辑。
        } catch (DataAccessResourceFailureException | RecoverableDataAccessException
                // 将 `| CannotCreateTransactionException unavailable) {` 作为当前调用的后续参数传入。
                | CannotCreateTransactionException unavailable) {
            // Security failures bypass MVC advice. Do not turn a DB outage into invalid credentials,
            // or retain driver messages/causes containing connection details in the auth failure.
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new AuthorizationDependencyUnavailableException();
        }

        // 创建授权集合（Set<GrantedAuthority>），初始化参数见当前表达式。
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        // 读取角色集合，用于当前调用的参数或返回值。
        snapshot.roles().stream()
                // 按当前比较规则对结果排序，未指定比较器时使用自然顺序。
                .sorted()
                // 将每个元素转换为 lambda 或方法引用指定的新结构。
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                // 对流中每个元素执行指定动作。
                .forEach(authorities::add);
        // 读取权限集合，用于当前调用的参数或返回值。
        snapshot.permissions().stream()
                // 按当前比较规则对结果排序，未指定比较器时使用自然顺序。
                .sorted()
                // 将每个元素转换为 lambda 或方法引用指定的新结构。
                .map(SimpleGrantedAuthority::new)
                // 对流中每个元素执行指定动作。
                .forEach(authorities::add);
        // 创建并返回 JwtAuthenticationToken 结果，字段值由当前表达式给出。
        return new JwtAuthenticationToken(jwt, authorities, snapshot.username());
    }

    // 将 JWT subject 解析为无符号用户 ID；解析失败按非法凭证处理。
    private long parseUserId(String subject) {
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 返回 `Long.parseUnsignedLong(subject)`，作为当前方法的处理结果。
            return Long.parseUnsignedLong(subject);
        // 捕获 RuntimeException exception，进入下方统一转换或资源处理逻辑。
        } catch (RuntimeException exception) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new BadCredentialsException("JWT subject is invalid", exception);
        }
    }
}
