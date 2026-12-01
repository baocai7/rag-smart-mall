// 本文件属于履约模块的测试或模块根包。
package com.example.smartmall.fulfillment;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 使用 * 配置或验证测试依赖替身。
import static org.mockito.Mockito.*;

// 引入 FulfillmentManagementAuthorization，用于为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
// 引入 FulfillmentManagementAccess，用于分别读取普通履约和模拟物流当前授权的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal，用于测试登录用户编号角色和声明权限。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，用于提供当前线程登录主体的接口。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 Set 保存集合可选结果或处理编码。
import java.util.Set;
// 使用 BeforeEach 声明测试及其执行准备。
import org.junit.jupiter.api.BeforeEach;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException，用于数据库资源访问失败异常，验证依赖故障处理。
import org.springframework.dao.DataAccessResourceFailureException;

// 验证 FulfillmentManagementAuthorization 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class FulfillmentManagementAuthorizationTests {
    // 保存mock(FulfillmentManagementAccess.class)依赖或数据，供本类方法复用。
    private final FulfillmentManagementAccess access = mock(FulfillmentManagementAccess.class);
    // 保存mock(CurrentPrincipalProvider.class)依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 声明当前权限与仓库范围复验服务，具体对象由下方构造表达式创建。
    private final FulfillmentManagementAuthorization authorization =
            // 在此参数位置构造为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
            new FulfillmentManagementAuthorization(access, principals);

    // 在每个测试前重新准备身份依赖或数据库样本。
    @BeforeEach
    // 构造带指定身份角色和权限的测试主体。
    void principal() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入956001 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                956001, Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证缓存中的管理员身份不能扩大数据库当前仓库范围。
    void cachedAdministratorCannotExpandCurrentDatabaseWarehouseScope() {
        // 创建scoped：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
        WarehouseAccessScope scoped = new WarehouseAccessScope(956001, false);
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造当前测试声明的值或参数组合所得结果。
        when(access.findCurrentScope(956001)).thenReturn(Optional.of(scoped));
        // 断言读取当前数据库授权，取得可访问的仓库范围所得结果符合本场景期望。
        assertThat(authorization.requireCurrentScope()).isEqualTo(scoped);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证数据库中的管理员获得全仓范围而不依赖缓存角色。
    void databaseAdministratorGetsGlobalScopeWithoutTrustingCachedRoles() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入956001 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                956001, Set.of("FULFILLMENT_OPERATOR"), Set.of("inventory:manage"))));
        // 为上方业务依赖配置下行给出的固定样本返回值。
        when(access.findCurrentScope(956001)).thenReturn(
                // 构造当前测试声明的值或参数组合。
                Optional.of(new WarehouseAccessScope(956001, true)));
        // 断言读取当前数据库授权，取得可访问的仓库范围所得结果符合本场景期望。
        assertThat(authorization.requireCurrentScope().allWarehouses()).isTrue();
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证缓存中的权限不能替代已失效的数据库授权。
    void cachedPermissionCannotOverrideAbsentCurrentDatabaseAuthorization() {
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
        when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(authorization::requireCurrentScope, ErrorCode.ACCESS_DENIED);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证没有登录主体时返回未认证错误且不查询数据库。
    void missingPrincipalIsUnauthorizedWithoutQueryingDatabase() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        assertCode(authorization::requireCurrentScope, ErrorCode.UNAUTHORIZED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(access);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证数据库失败返回固定说明的依赖不可用。
    void databaseFailureIsUnavailableWithFixedMessage() {
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，模拟依赖抛出异常。
        when(access.findCurrentScope(956001)).thenThrow(
                // 在此参数位置构造数据库资源访问失败异常，验证依赖故障处理。
                new DataAccessResourceFailureException("driver connection secret"));
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(authorization::requireCurrentScope)
                // 同时检查异常类型及其内部错误字段。
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    // 断言抛出的业务异常使用本场景要求的错误码。
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
                    // 断言断言对外响应不包含底层驱动详情或未脱敏的用户信息所得结果符合本场景期望。
                    assertThat(exception.getMessage()).doesNotContain("secret");
                });
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证最终复验拒绝数据库已撤销的授权。
    void recheckRejectsDatabaseRevocation() {
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
        when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
        // 运行本场景并断言返回约定的业务错误。
        assertCode(() -> authorization.recheck(new WarehouseAccessScope(956001, false)),
                // 在当前参数位置传入当前身份或权限无权访问。
                ErrorCode.ACCESS_DENIED);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证返回既有数据前复验并拒绝全仓范围变化。
    void recheckRejectsGlobalScopeChangeBeforeReturningPriorData() {
        // 为上方业务依赖配置下行给出的固定样本返回值。
        when(access.findCurrentScope(956001)).thenReturn(
                // 构造当前测试声明的值或参数组合。
                Optional.of(new WarehouseAccessScope(956001, false)));
        // 运行本场景并断言返回约定的业务错误。
        assertCode(() -> authorization.recheck(new WarehouseAccessScope(956001, true)),
                // 在当前参数位置传入当前身份或权限无权访问。
                ErrorCode.ACCESS_DENIED);
    }

    // 断言指定调用返回预期业务异常及错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                // 断言当前业务值符合场景预期。
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
