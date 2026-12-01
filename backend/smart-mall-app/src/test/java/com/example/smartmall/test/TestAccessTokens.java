// 声明 com.example.smartmall.test 包，归属测试辅助对象。
package com.example.smartmall.test;

// 引入 AccessTokenIssuer，用于项目内模块类型。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 ApplicationContext，用于Spring 框架组件与集成接口。
import org.springframework.context.ApplicationContext;

/** Shared integration fixture: real token issuer; consumers need not depend on auth internals. */
// 测试辅助工具：签发不含角色声明的访问令牌，并使授权缓存失效以读取最新授权。
public final class TestAccessTokens {
    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private TestAccessTokens() { }

    // 签发供测试请求使用的访问令牌，角色和权限仍由服务端当前授权决定。
    public static String bearerWithoutRoleClaims(ApplicationContext context, long userId) {
        // 返回 `"Bearer " + context.getBean(AccessTokenIssuer.class).issue(userId, "synthetic-journey", List.of()).value()`，作为当前方法的处理结果。
        return "Bearer " + context.getBean(AccessTokenIssuer.class)
                // 通过 `.issue(userId, "synthetic-journey", List.of()).value()` 配置或转换当前链中的结果。
                .issue(userId, "synthetic-journey", List.of()).value();
    }

    // 使指定用户的 RBAC 缓存失效，促使后续请求读取更新后的授权。
    public static void invalidateAuthorization(ApplicationContext context, long userId) {
        // 从当前应用上下文取得测试所需组件。
        context.getBean(com.example.smartmall.auth.domain.RbacCache.class).invalidate(userId);
    }
}
