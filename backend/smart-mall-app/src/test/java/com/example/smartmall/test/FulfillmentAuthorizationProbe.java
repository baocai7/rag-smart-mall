// 声明 com.example.smartmall.test 包，归属测试辅助对象。
package com.example.smartmall.test;

// 引入 RbacCache，用于项目内模块类型。
import com.example.smartmall.auth.domain.RbacCache;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 ApplicationContext，用于Spring 框架组件与集成接口。
import org.springframework.context.ApplicationContext;

/** Observes synthetic authorization cache state without coupling business-module tests to auth internals. */
// 测试辅助工具：读取 RBAC 缓存中的角色或权限，检查授权缓存行为。
public final class FulfillmentAuthorizationProbe {
    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private FulfillmentAuthorizationProbe() { }

    // 取得指定测试用户缓存中的角色集合并返回防御性副本。
    public static Set<String> roles(ApplicationContext context,long userId) {
        // 返回集合的防御性副本，避免调用方修改内部状态。
        return Set.copyOf(context.getBean(RbacCache.class).find(userId).orElseThrow().roles());
    }

    // 取得指定测试用户缓存中的权限集合并返回防御性副本。
    public static Set<String> permissions(ApplicationContext context,long userId) {
        // 返回集合的防御性副本，避免调用方修改内部状态。
        return Set.copyOf(context.getBean(RbacCache.class).find(userId).orElseThrow().permissions());
    }
}
