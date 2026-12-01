// 本文件属于履约模块的测试或模块根包。
package com.example.smartmall.fulfillment;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyLong;
// 使用 mock 配置或验证测试依赖替身。
import static org.mockito.Mockito.mock;
// 使用 never 配置或验证测试依赖替身。
import static org.mockito.Mockito.never;
// 使用 verify 配置或验证测试依赖替身。
import static org.mockito.Mockito.verify;
// 使用 verifyNoInteractions 配置或验证测试依赖替身。
import static org.mockito.Mockito.verifyNoInteractions;
// 使用 when 配置或验证测试依赖替身。
import static org.mockito.Mockito.when;

// 引入 FulfillmentClaimService，用于在实时仓库授权下认领订单预占分组，生成发货单并推进订单拣货状态。
import com.example.smartmall.fulfillment.application.FulfillmentClaimService;
// 引入 FulfillmentManagementAuthorization，用于为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
// 引入 FulfillmentClaimRepository，用于定义仓库范围校验、待履约预占查询和认领发货单写入的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
// 引入 FulfillmentIdGenerator，用于为履约持久化记录提供全局编号的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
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
// 引入 OrderLifecycleService，用于协调取消确认收货拣货发货和超时取消，维护订单状态日志与预占释放。
import com.example.smartmall.trade.application.OrderLifecycleService;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 Set 保存集合可选结果或处理编码。
import java.util.Set;
// 引入 AtomicBoolean，用于在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong，用于在测试回调之间共享可见的用户编号，模拟处理中切换身份。
import java.util.concurrent.atomic.AtomicLong;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;

// 验证 FulfillmentClaimMissingAuthorityService 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class FulfillmentClaimMissingAuthorityServiceTests {
    // 创建SCOPE：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
    static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(7, false);
    // 准备测试订单：固定文本“19”。
    static final String ORDER = "19";
    // 准备测试仓库：固定文本“31”。
    static final String WAREHOUSE = "31";
    // 为本模块持久化访问接口创建 Mockito 替身，隔离真实依赖并可核验调用。
    final FulfillmentClaimRepository repository = mock(FulfillmentClaimRepository.class);
    // 为从数据库读取当前权限的访问接口创建 Mockito 替身，隔离真实依赖并可核验调用。
    final FulfillmentManagementAccess access = mock(FulfillmentManagementAccess.class);
    // 为当前登录主体提供器创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 为订单访问或状态流转依赖替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final OrderLifecycleService orders = mock(OrderLifecycleService.class);
    // 创建当前被测业务服务：在实时仓库授权下认领订单预占分组，生成发货单并推进订单拣货状态。
    final FulfillmentClaimService service = new FulfillmentClaimService(
            // 按调用顺序传入本模块持久化访问接口、供隔离测试使用的依赖替身。
            repository, mock(FulfillmentIdGenerator.class),
            // 在此参数位置构造为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
            new FulfillmentManagementAuthorization(access, principals), orders);

    // 为当前测试准备登录主体、数据库权限和基础业务返回值。
    void actor() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage", "order:read-authorized"))));
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造当前测试声明的值或参数组合所得结果。
        when(access.findCurrentScope(7)).thenReturn(Optional.of(SCOPE));
        // 设置测试替身：检查仓库是否启用且属于当前账号的授权范围，返回真。
        when(repository.canAccessWarehouse(SCOPE, 31)).thenReturn(true);
    }

    // 执行传入操作并断言抛出的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 进一步断言异常或结果中的业务属性。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    // 验证没有登录主体时返回未认证错误且不查询幂等记录。
    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        expect(() -> service.claim(ORDER, WAREHOUSE), ErrorCode.UNAUTHORIZED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, orders);
    }

    // 验证伪造权限不能替代数据库当前授权。
    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        // 在当前参数位置传入为当前测试准备登录主体、数据库权限和基础业务返回值所得结果。
        actor();
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
        when(access.findCurrentScope(7)).thenReturn(Optional.empty());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.claim(ORDER, WAREHOUSE), ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, orders);
    }

    // 验证非法订单编号在鉴权前被拒绝。
    @Test void invalidOrderIdIsRejectedBeforeAuthorize() {
        // 运行本场景并断言VALIDATION_FAILED 业务错误码。
        expect(() -> service.claim("not-an-id", WAREHOUSE), ErrorCode.VALIDATION_FAILED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(principals, access, repository, orders);
    }

    // 验证订单不存在但权限有效时返回未找到。
    @Test void missingOrderStillGrantedIsNotFound() {
        // 在当前参数位置传入为当前测试准备登录主体、数据库权限和基础业务返回值所得结果。
        actor();
        // 设置测试替身：锁定已支付订单并进入仓库拣货状态，模拟依赖抛出异常。
        when(orders.startPickingByStaff(7, 19)).thenThrow(
                // 在此参数位置构造带业务错误码的异常，用于中止当前流程并交给统一异常处理。
                new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
        // 运行本场景并断言RESOURCE_NOT_FOUND 业务错误码。
        expect(() -> service.claim(ORDER, WAREHOUSE), ErrorCode.RESOURCE_NOT_FOUND);
        // 核验“锁定并查询订单与仓库分组是否已被认领”从未发生，确认该分支的实际副作用。
        verify(repository, never()).findExistingClaim(anyLong(), anyLong());
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        verify(repository, never()).insertClaim(org.mockito.ArgumentMatchers.any());
    }

    // 验证订单不存在后权限撤销时优先返回拒绝访问。
    @Test void missingOrderThenCurrentGrantRevocationIsDeniedNotFound() {
        // 在当前参数位置传入为当前测试准备登录主体、数据库权限和基础业务返回值所得结果。
        actor();
        // 创建依赖调用后是否发生状态变化的测试标记：在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
        var after = new AtomicBoolean();
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围。
        when(access.findCurrentScope(7)).thenAnswer(i -> after.get() ? Optional.empty() : Optional.of(SCOPE));
        // 设置测试替身：锁定已支付订单并进入仓库拣货状态。
        when(orders.startPickingByStaff(7, 19)).thenAnswer(i -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            after.set(true);
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Order was not found.");
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.claim(ORDER, WAREHOUSE), ErrorCode.ACCESS_DENIED);
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        verify(repository, never()).insertClaim(org.mockito.ArgumentMatchers.any());
    }

    // 验证订单不存在后身份变化时优先拒绝访问。
    @Test void missingOrderThenIdentityChangeIsDeniedNotFound() {
        // 创建记录编号：在测试回调之间共享可见的用户编号，模拟处理中切换身份。
        var id = new AtomicLong(7);
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入测试任务结果或当前键对应的业务值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage", "order:read-authorized"))));
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围。
        when(access.findCurrentScope(anyLong())).thenAnswer(i -> Optional.of(
                // 在此参数位置构造表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
                new WarehouseAccessScope(i.getArgument(0), false)));
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        when(repository.canAccessWarehouse(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(31L)))
                // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                .thenReturn(true);
        // 设置测试替身：锁定已支付订单并进入仓库拣货状态。
        when(orders.startPickingByStaff(7, 19)).thenAnswer(i -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            id.set(8);
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Order was not found.");
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.claim(ORDER, WAREHOUSE), ErrorCode.ACCESS_DENIED);
        // 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
        verify(repository, never()).insertClaim(org.mockito.ArgumentMatchers.any());
    }

    // 验证非法仓库编号在鉴权前被拒绝。
    @Test void invalidWarehouseIdIsRejectedBeforeAuthorize() {
        // 运行本场景并断言VALIDATION_FAILED 业务错误码。
        expect(() -> service.claim(ORDER, "not-an-id"), ErrorCode.VALIDATION_FAILED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(principals, access, repository, orders);
    }
}
