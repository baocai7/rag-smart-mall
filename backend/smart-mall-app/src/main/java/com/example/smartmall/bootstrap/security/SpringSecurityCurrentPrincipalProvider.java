// 声明 com.example.smartmall.bootstrap.security 包，归属安全配置与认证适配。
package com.example.smartmall.bootstrap.security;

// 引入 CurrentPrincipal，用于项目内模块类型。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，用于项目内模块类型。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 LinkedHashSet，用于集合、空值包装或通用工具。
import java.util.LinkedHashSet;
// 引入 Optional，用于集合、空值包装或通用工具。
import java.util.Optional;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 Authentication，用于Spring 框架组件与集成接口。
import org.springframework.security.core.Authentication;
// 引入 GrantedAuthority，用于Spring 框架组件与集成接口。
import org.springframework.security.core.GrantedAuthority;
// 引入 SecurityContextHolder，用于Spring 框架组件与集成接口。
import org.springframework.security.core.context.SecurityContextHolder;
// 引入 JwtAuthenticationToken，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
// 引入 Component，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Component;

// 将当前类型注册为 Spring 管理的组件。
@Component
// 从当前 Spring Security 上下文提取用户身份、角色和权限，供业务层通过共享接口读取。
public class SpringSecurityCurrentPrincipalProvider implements CurrentPrincipalProvider {

    // 定义 ROLE_PREFIX 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String ROLE_PREFIX = "ROLE_";

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 从认证上下文读取有效 JWT 身份，将角色前缀与普通权限分开，转换为业务层共享身份对象。
    public Optional<CurrentPrincipal> current() {
        // 计算认证对象（Authentication）：`SecurityContextHolder.getContext().getAuthentication()`。
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        // 根据 `!(authentication instanceof JwtAuthenticationToken token) || !authentication.isAuthenticated()` 决定是否执行此分支。
        if (!(authentication instanceof JwtAuthenticationToken token)
                // 将当前条件作为另一种可接受情况：!authentication.isAuthenticated()) {。
                || !authentication.isAuthenticated()) {
            // 返回 `Optional.empty()`，作为当前方法的处理结果。
            return Optional.empty();
        }

        // 声明用户ID（long），稍后根据实际执行结果赋值。
        long userId;
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 把 `Long.parseUnsignedLong(token.getToken().getSubject())` 保存到用户ID。
            userId = Long.parseUnsignedLong(token.getToken().getSubject());
        // 捕获 RuntimeException exception，进入下方统一转换或资源处理逻辑。
        } catch (RuntimeException exception) {
            // 返回 `Optional.empty()`，作为当前方法的处理结果。
            return Optional.empty();
        }

        // 创建角色集合（Set<String>），初始化参数见当前表达式。
        Set<String> roles = new LinkedHashSet<>();
        // 创建权限集合（Set<String>），初始化参数见当前表达式。
        Set<String> permissions = new LinkedHashSet<>();
        // 逐个处理 `token.getAuthorities()` 中的 authority。
        for (GrantedAuthority authority : token.getAuthorities()) {
            // 计算值（String）：`authority.getAuthority()`。
            String value = authority.getAuthority();
            // 根据 `value.startsWith(ROLE_PREFIX)` 决定是否执行此分支。
            if (value.startsWith(ROLE_PREFIX)) {
                // 向当前集合加入元素：roles.add(value.substring(ROLE_PREFIX.length()))。
                roles.add(value.substring(ROLE_PREFIX.length()));
            // 前一条件未满足时进入此分支，按下方逻辑处理剩余情况。
            } else {
                // 向当前集合加入元素：permissions.add(value)。
                permissions.add(value);
            }
        }
        // 返回 `Optional.of(new CurrentPrincipal(userId, roles, permissions))`，作为当前方法的处理结果。
        return Optional.of(new CurrentPrincipal(userId, roles, permissions));
    }
}
