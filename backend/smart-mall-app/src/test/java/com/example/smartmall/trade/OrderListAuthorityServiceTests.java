// 本文件属于交易模块的测试或模块根包。
package com.example.smartmall.trade;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.any;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyInt;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyLong;
// 使用 eq 配置或验证测试依赖替身。
import static org.mockito.ArgumentMatchers.eq;
// 使用 isNull 配置或验证测试依赖替身。
import static org.mockito.ArgumentMatchers.isNull;
// 使用 mock 配置或验证测试依赖替身。
import static org.mockito.Mockito.mock;
// 使用 never 配置或验证测试依赖替身。
import static org.mockito.Mockito.never;
// 使用 times 配置或验证测试依赖替身。
import static org.mockito.Mockito.times;
// 使用 verify 配置或验证测试依赖替身。
import static org.mockito.Mockito.verify;
// 使用 when 配置或验证测试依赖替身。
import static org.mockito.Mockito.when;

// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal，用于测试登录用户编号角色和声明权限。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，用于提供当前线程登录主体的接口。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 OrderReadService，用于按本人归属分页和读取订单，在返回前复验当前顾客读取权限。
import com.example.smartmall.trade.application.OrderReadService;
// 引入 OrderPage，用于封装顾客订单分页，含当前页商品摘要总数及总页数。
import com.example.smartmall.trade.domain.OrderPage;
// 引入 OrderRepository，用于定义本人订单读写、下单地址商品复验、库存预占及订单事务消息的数据访问契约。
import com.example.smartmall.trade.domain.OrderRepository;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 Set 保存集合可选结果或处理编码。
import java.util.Set;
// 引入 AtomicBoolean，用于在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong，用于在测试回调之间共享可见的用户编号，模拟处理中切换身份。
import java.util.concurrent.atomic.AtomicLong;
// 使用 BeforeEach 声明测试及其执行准备。
import org.junit.jupiter.api.BeforeEach;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 使用 QueryTimeoutException 识别数据库故障或唯一键竞争。
import org.springframework.dao.QueryTimeoutException;

// 验证 OrderListAuthorityService 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class OrderListAuthorityServiceTests {
    // 为订单访问或状态流转依赖替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final OrderRepository orders = mock(OrderRepository.class);
    // 为当前登录主体提供器创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 创建当前被测业务服务：按本人归属分页和读取订单，在返回前复验当前顾客读取权限。
    final OrderReadService service = new OrderReadService(orders, principals);
    // 创建empty：封装顾客订单分页，含当前页商品摘要总数及总页数。
    final OrderPage empty = new OrderPage(List.of(), 0, 20, 0, 0);

    // 为当前测试准备登录主体、数据库权限和基础业务返回值。
    @BeforeEach void actor() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("CUSTOMER"), Set.of("order:read-own"))));
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限，返回真。
        when(orders.canReadOwnOrder(7)).thenReturn(true);
        // 设置测试替身：分页查询当前用户自己的订单，返回empty。
        when(orders.findOwnedPage(eq(7L), isNull(), eq(0), eq(20))).thenReturn(empty);
    }

    // 验证没有登录主体时返回未认证错误且不查询业务记录。
    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        expect(() -> list(), ErrorCode.UNAUTHORIZED);
        // 核验“分页查询当前用户自己的订单”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findOwnedPage(anyLong(), any(), anyInt(), anyInt());
        // 核验“检查账号当前是否具有读取本人订单的权限”从未发生，确认该分支的实际副作用。
        verify(orders, never()).canReadOwnOrder(anyLong());
    }

    // 验证伪造订单权限不能替代数据库当前授权。
    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限，返回假。
        when(orders.canReadOwnOrder(7)).thenReturn(false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> list(), ErrorCode.ACCESS_DENIED);
        // 核验“分页查询当前用户自己的订单”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findOwnedPage(anyLong(), any(), anyInt(), anyInt());
    }

    // 验证传入用户与当前身份不符时拒绝访问且不查询业务记录。
    @Test void actorMismatchIsDeniedBeforeFind() {
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.listOwned(8, null, null, null), ErrorCode.ACCESS_DENIED);
        // 核验“分页查询当前用户自己的订单”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findOwnedPage(anyLong(), any(), anyInt(), anyInt());
    }

    // 验证当前授权仍有效时读取列表成功。
    @Test void stillGrantedListSucceeds() {
        // 断言在当前权限下分页读取本人业务记录所得结果符合本场景期望。
        assertThat(service.listOwned(7, null, null, null).items()).isEmpty();
        // 核验“检查账号当前是否具有读取本人订单的权限”发生预期次数，确认该分支的实际副作用。
        verify(orders, times(2)).canReadOwnOrder(7);
        // 核验“分页查询当前用户自己的订单”发生预期次数，确认该分支的实际副作用。
        verify(orders).findOwnedPage(7, null, 0, 20);
    }

    // 验证读取业务记录后实时授权撤销时拒绝操作。
    @Test void readThenCurrentGrantRevocationIsDenied() {
        // 创建依赖调用后是否发生状态变化的测试标记：在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
        var after = new AtomicBoolean();
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限。
        when(orders.canReadOwnOrder(7)).thenAnswer(invocation -> !after.get());
        // 设置测试替身：分页查询当前用户自己的订单。
        when(orders.findOwnedPage(eq(7L), isNull(), eq(0), eq(20))).thenAnswer(invocation -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            after.set(true);
            // 返回empty。
            return empty;
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> list(), ErrorCode.ACCESS_DENIED);
    }

    // 验证读取业务记录后登录身份变化时拒绝操作。
    @Test void readThenIdentityChangeIsDenied() {
        // 创建记录编号：在测试回调之间共享可见的用户编号，模拟处理中切换身份。
        var id = new AtomicLong(7);
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入测试任务结果或当前键对应的业务值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                id.get(), Set.of("CUSTOMER"), Set.of("order:read-own"))));
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限，返回真。
        when(orders.canReadOwnOrder(anyLong())).thenReturn(true);
        // 设置测试替身：分页查询当前用户自己的订单。
        when(orders.findOwnedPage(eq(7L), isNull(), eq(0), eq(20))).thenAnswer(invocation -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            id.set(8);
            // 返回empty。
            return empty;
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> list(), ErrorCode.ACCESS_DENIED);
    }

    // 验证非法状态在查询前被拒绝。
    @Test void invalidStatusIsRejectedBeforeFind() {
        // 运行本场景并断言VALIDATION_FAILED 业务错误码。
        expect(() -> service.listOwned(7, "NOPE", null, null), ErrorCode.VALIDATION_FAILED);
        // 核验“检查账号当前是否具有读取本人订单的权限”从未发生，确认该分支的实际副作用。
        verify(orders, never()).canReadOwnOrder(anyLong());
        // 核验“分页查询当前用户自己的订单”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findOwnedPage(anyLong(), any(), anyInt(), anyInt());
    }

    // 验证鉴权数据库失败时返回依赖不可用。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限，模拟依赖抛出异常。
        when(orders.canReadOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 运行本场景并断言DEPENDENCY_UNAVAILABLE 业务错误码。
        expect(() -> list(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核验“分页查询当前用户自己的订单”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findOwnedPage(anyLong(), any(), anyInt(), anyInt());
    }

    // 用固定样本参数调用被测列表入口，供不同授权场景复用。
    void list() {
        // 在当前权限下分页读取本人业务记录。
        service.listOwned(7, null, null, null);
    }

    // 执行传入操作并断言抛出的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 进一步断言异常或结果中的业务属性。
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
