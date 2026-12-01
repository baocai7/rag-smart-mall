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

// 验证 FulfillmentMockLogisticsAuthorization 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class FulfillmentMockLogisticsAuthorizationTests {
    // 保存access=mock(FulfillmentManagementAccess.class)依赖或数据，供本类方法复用。
    private final FulfillmentManagementAccess access=mock(FulfillmentManagementAccess.class);
    // 保存principals=mock(CurrentPrincipalProvider.class)依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 保存FulfillmentManagementAuthorization(access,principals)依赖或数据，供本类方法复用。
    private final FulfillmentManagementAuthorization guard=new FulfillmentManagementAuthorization(access,principals);
    // 保存WarehouseAccessScope(7,true)依赖或数据，供本类方法复用。
    private final WarehouseAccessScope admin=new WarehouseAccessScope(7,true);

    // 构造带指定身份角色和权限的测试主体。
    @BeforeEach void principal() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,
                // 按调用顺序传入构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                Set.of("PLATFORM_ADMIN"),Set.of("fulfillment:manage"))));
    }

    // 验证模拟物流入口校验专属管理员授权而不要求订单读取权限。
    @Test void mockAdmissionUsesItsOwnAdministratorGrantWithoutRequiringOrderRead() {
        // 设置测试替身：依据模拟物流专用权限计算当前仓库访问范围，返回构造当前测试声明的值或参数组合所得结果。
        when(access.findMockLogisticsScope(7)).thenReturn(Optional.of(admin));
        // 断言按模拟物流入口要求取得当前仓库访问范围所得结果符合本场景期望。
        assertThat(guard.requireMockLogisticsScope()).isEqualTo(admin);
        // 核验“依据有效账号角色与权限计算当前仓库访问范围”从未发生，确认该分支的实际副作用。
        verify(access,never()).findCurrentScope(anyLong());
    }

    // 验证缓存中的管理员身份不能替代已撤销的当前管理员授权。
    @Test void cachedAdministratorCannotReplaceAbsentCurrentAdministratorGrant() {
        // 设置测试替身：依据模拟物流专用权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
        when(access.findMockLogisticsScope(7)).thenReturn(Optional.empty());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(guard::requireMockLogisticsScope,ErrorCode.ACCESS_DENIED);
    }

    // 验证没有身份时不查询任一授权路径。
    @Test void missingIdentityDoesNotQueryEitherGrant() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        assertCode(guard::requireMockLogisticsScope,ErrorCode.UNAUTHORIZED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(access);
    }

    // 验证模拟物流鉴权依赖失败返回固定 503 错误。
    @Test void mockAuthorizationDependencyFailureIsFixed503() {
        // 设置测试替身：依据模拟物流专用权限计算当前仓库访问范围，模拟依赖抛出异常。
        when(access.findMockLogisticsScope(7)).thenThrow(new DataAccessResourceFailureException("private driver detail"));
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(guard::requireMockLogisticsScope).isInstanceOfSatisfying(ApiException.class,e -> {
            // 断言抛出的业务异常使用本场景要求的错误码。
            assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
            // 断言断言对外响应不包含底层驱动详情或未脱敏的用户信息所得结果符合本场景期望。
            assertThat(e.getMessage()).doesNotContain("private driver");
        });
    }

    // 验证模拟物流最终复验不降级使用普通履约双权限。
    @Test void finalMockCheckDoesNotFallBackToOrdinaryDualGrant() {
        // 设置测试替身：依据模拟物流专用权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
        when(access.findMockLogisticsScope(7)).thenReturn(Optional.empty());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> guard.recheckMockLogistics(admin),ErrorCode.ACCESS_DENIED);
        // 核验“依据有效账号角色与权限计算当前仓库访问范围”从未发生，确认该分支的实际副作用。
        verify(access,never()).findCurrentScope(anyLong());
    }

    // 验证模拟物流最终复验拒绝操作者范围变化。
    @Test void finalMockCheckRejectsChangedActorScope() {
        // 设置测试替身：依据模拟物流专用权限计算当前仓库访问范围，返回构造当前测试声明的值或参数组合所得结果。
        when(access.findMockLogisticsScope(7)).thenReturn(Optional.of(new WarehouseAccessScope(8,true)));
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> guard.recheckMockLogistics(admin),ErrorCode.ACCESS_DENIED);
    }

    // 断言指定调用返回预期业务异常及错误码。
    private void assertCode(Runnable action,ErrorCode expected) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                // 断言当前业务值符合场景预期。
                e -> assertThat(e.errorCode()).isEqualTo(expected));
    }
}
