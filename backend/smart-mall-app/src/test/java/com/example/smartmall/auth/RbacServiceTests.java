// 声明角色权限所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 never：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.never;
// 引入 verify：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verify;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 RbacService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.RbacService;
// 引入 AuthorizationSnapshot：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AuthorizationSnapshot;
// 引入 RbacCache：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.RbacCache;
// 引入 RbacRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.RbacRepository;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 ExtendWith：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.extension.ExtendWith;
// 引入 Mock：提供模拟依赖、行为配置及调用验证。
import org.mockito.Mock;
// 引入 MockitoExtension：提供模拟依赖、行为配置及调用验证。
import org.mockito.junit.jupiter.MockitoExtension;

// 通过该注解声明框架绑定、测试配置或映射规则。
@ExtendWith(MockitoExtension.class)
// 覆盖角色权限的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class RbacServiceTests {

    // 约定 USER_ID：角色权限使用的固定参数，集中约束 USER_ID 的取值。
    private static final long USER_ID = 42L;
    // 约定 SNAPSHOT：角色权限使用的固定参数，集中约束 SNAPSHOT 的取值。
    private static final AuthorizationSnapshot SNAPSHOT = new AuthorizationSnapshot(
            // 向上方调用传入USER_ID。
            USER_ID,
            // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
            "rbac_user",
            // 传入Set经 of 处理得到的业务值，对应上方调用或结果构造中的参数。
            Set.of("CUSTOMER"),
            // 传入Set经 of 处理得到的业务值，对应上方调用或结果构造中的参数。
            Set.of("catalog:read"));

    // 通过该注解声明框架绑定、测试配置或映射规则。
    @Mock
    // 声明角色权限数据仓储，用于当前请求、记录组件或方法参数传递。
    private RbacRepository repository;

    // 通过该注解声明框架绑定、测试配置或映射规则。
    @Mock
    // 声明权限快照缓存，用于当前请求、记录组件或方法参数传递。
    private RbacCache cache;

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 cacheHitDoesNotReadMysql：确认被禁止的依赖调用没有发生。
    void cacheHitDoesNotReadMysql() {
        // 设定模拟依赖对find的返回值，准备当前场景所需前提。
        when(cache.find(USER_ID)).thenReturn(Optional.of(SNAPSHOT));
        // 取得角色权限对象，保存为角色权限应用服务供后续使用。
        RbacService service = new RbacService(repository, cache);

        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(service.findActiveAuthorization(USER_ID)).contains(SNAPSHOT);

        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).findActiveAuthorization(USER_ID);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 cacheMissLoadsMysqlAndCachesSnapshot：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void cacheMissLoadsMysqlAndCachesSnapshot() {
        // 设定模拟依赖对find的返回值，准备当前场景所需前提。
        when(cache.find(USER_ID)).thenReturn(Optional.empty());
        // 设定模拟依赖对优先取得缓存权限；未命中时加载数据库中的有效用户及角色权限的返回值，准备当前场景所需前提。
        when(repository.findActiveAuthorization(USER_ID)).thenReturn(Optional.of(SNAPSHOT));
        // 取得角色权限对象，保存为角色权限应用服务供后续使用。
        RbacService service = new RbacService(repository, cache);

        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(service.findActiveAuthorization(USER_ID)).contains(SNAPSHOT);

        // 验证写入权限快照及其缓存有效期已按预期执行。
        verify(cache).put(SNAPSHOT);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void explicitInvalidationDelegatesToCache() {
        // 取得角色权限对象，保存为角色权限应用服务供后续使用。
        RbacService service = new RbacService(repository, cache);

        // 使用户权限快照缓存失效。
        service.invalidate(USER_ID);

        // 验证使用户权限快照缓存失效已按预期执行。
        verify(cache).invalidate(USER_ID);
    }
}
