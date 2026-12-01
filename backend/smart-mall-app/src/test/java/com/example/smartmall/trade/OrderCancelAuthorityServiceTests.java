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
// 引入 TraceIdGenerator，用于生成符合链路追踪格式的编号。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 OrderLifecycleService，用于协调取消确认收货拣货发货和超时取消，维护订单状态日志与预占释放。
import com.example.smartmall.trade.application.OrderLifecycleService;
// 引入 OrderLifecycleRepository，用于定义订单状态锁定与版本更新、超时扫描、库存预占释放和状态日志的数据访问契约。
import com.example.smartmall.trade.domain.OrderLifecycleRepository;
// 引入 LockedOrder，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderLifecycleRepository.LockedOrder;
// 引入 TradeIdGenerator，用于为交易持久化记录提供全局编号的端口。
import com.example.smartmall.trade.domain.TradeIdGenerator;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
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

// 验证 OrderCancelAuthorityService 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class OrderCancelAuthorityServiceTests {
    // 为本模块持久化访问接口创建 Mockito 替身，隔离真实依赖并可核验调用。
    final OrderLifecycleRepository repository = mock(OrderLifecycleRepository.class);
    // 为业务编号生成器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    // 为链路号生成器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    // 为当前登录主体提供器创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 创建当前被测业务服务：协调取消确认收货拣货发货和超时取消，维护订单状态日志与预占释放。
    final OrderLifecycleService service = new OrderLifecycleService(
            // 按调用顺序传入本模块持久化访问接口、业务编号生成器替身、链路号生成器替身、当前登录主体提供器。
            repository, ids, traces, principals);
    // 创建pending：封装事务锁定的订单状态版本取消原因及时间。
    final LockedOrder pending = new LockedOrder(
            // 按调用顺序传入11 这一固定数值、固定文本“O11”、等待用户支付、0 这一固定数值、空值、空值。
            11, "O11", "PENDING_PAYMENT", 0, null, null,
            // 在当前参数位置传入按 ISO-8601 文本解析的固定 UTC 时刻。
            Instant.parse("2026-11-02T06:00:00Z"));
    // 创建paid：封装事务锁定的订单状态版本取消原因及时间。
    final LockedOrder paid = new LockedOrder(
            // 按调用顺序传入11 这一固定数值、固定文本“O11”、支付成功等待仓库处理、0 这一固定数值、空值、空值。
            11, "O11", "PAID", 0, null, null,
            // 在当前参数位置传入按 ISO-8601 文本解析的固定 UTC 时刻。
            Instant.parse("2026-11-02T06:00:00Z"));

    // 为当前测试准备登录主体、数据库权限和基础业务返回值。
    @BeforeEach void actor() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("CUSTOMER"), Set.of("order:cancel-own"))));
        // 设置测试替身：检查账号当前是否具有取消本人订单的权限，返回真。
        when(repository.canCancelOwnOrder(7)).thenReturn(true);
        // 设置测试替身：锁定属于当前用户的订单并读取状态和版本，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.of(pending));
        // 设置测试替身：汇总订单仍未释放或扣减的预占数量，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findOutstandingReservations(11)).thenReturn(List.of());
        // 设置测试替身：按版本条件将待支付订单改为已取消，返回真。
        when(repository.cancelOrder(anyLong(), anyInt(), any())).thenReturn(true);
        // 按调用顺序提供固定业务编号，便于核对本次写入的订单库存和事件关系。
        when(ids.nextId()).thenReturn(21L);
        // 提供固定链路追踪编号，使各审计记录可在测试中关联和断言。
        when(traces.next()).thenReturn("01M6DENCPWGNF0W56DXSTXSGG1");
    }

    // 验证没有登录主体时返回未认证错误且不执行写入。
    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        expect(() -> cancel(), ErrorCode.UNAUTHORIZED);
        // 核验“锁定属于当前用户的订单并读取状态和版本”从未发生，确认该分支的实际副作用。
        verify(repository, never()).lockOwnedOrder(anyLong(), anyLong());
        // 核验“检查账号当前是否具有取消本人订单的权限”从未发生，确认该分支的实际副作用。
        verify(repository, never()).canCancelOwnOrder(anyLong());
        // 核验“按版本条件将待支付订单改为已取消”从未发生，确认该分支的实际副作用。
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    // 验证伪造订单权限不能替代数据库当前授权。
    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        // 设置测试替身：检查账号当前是否具有取消本人订单的权限，返回假。
        when(repository.canCancelOwnOrder(7)).thenReturn(false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> cancel(), ErrorCode.ACCESS_DENIED);
        // 核验“锁定属于当前用户的订单并读取状态和版本”从未发生，确认该分支的实际副作用。
        verify(repository, never()).lockOwnedOrder(anyLong(), anyLong());
        // 核验“按版本条件将待支付订单改为已取消”从未发生，确认该分支的实际副作用。
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    // 验证传入用户与当前身份不符时拒绝访问且不执行写入。
    @Test void actorMismatchIsDeniedBeforeWrite() {
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.cancelOwned(8, 11, null), ErrorCode.ACCESS_DENIED);
        // 核验“锁定属于当前用户的订单并读取状态和版本”从未发生，确认该分支的实际副作用。
        verify(repository, never()).lockOwnedOrder(anyLong(), anyLong());
        // 核验“按版本条件将待支付订单改为已取消”从未发生，确认该分支的实际副作用。
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    // 验证当前授权仍有效时取消订单成功。
    @Test void stillGrantedCancelSucceeds() {
        // 断言校验本人取消权限并取消待支付订单和释放预占所得结果符合本场景期望。
        assertThat(service.cancelOwned(7, 11, null).status()).isEqualTo("CANCELLED");
        // 核验“检查账号当前是否具有取消本人订单的权限”发生预期次数，确认该分支的实际副作用。
        verify(repository, times(2)).canCancelOwnOrder(7);
        // 核验“按版本条件将待支付订单改为已取消”发生预期次数，确认该分支的实际副作用。
        verify(repository).cancelOrder(11, 0, "Cancelled by customer");
        // 核验“记录订单状态迁移前后状态和操作主体”发生预期次数，确认该分支的实际副作用。
        verify(repository).insertStatusTransition(any());
    }

    // 验证取消订单后实时授权撤销时拒绝操作。
    @Test void cancelThenCurrentGrantRevocationIsDenied() {
        // 创建依赖调用后是否发生状态变化的测试标记：在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
        var after = new AtomicBoolean();
        // 设置测试替身：检查账号当前是否具有取消本人订单的权限。
        when(repository.canCancelOwnOrder(7)).thenAnswer(invocation -> !after.get());
        // 设置测试替身：按版本条件将待支付订单改为已取消。
        when(repository.cancelOrder(anyLong(), anyInt(), any())).thenAnswer(invocation -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            after.set(true);
            // 本次检查或变更成功，返回真。
            return true;
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> cancel(), ErrorCode.ACCESS_DENIED);
        // 核验“按版本条件将待支付订单改为已取消”发生预期次数，确认该分支的实际副作用。
        verify(repository).cancelOrder(11, 0, "Cancelled by customer");
        // 核验“记录订单状态迁移前后状态和操作主体”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertStatusTransition(any());
    }

    // 验证取消订单后登录身份变化时拒绝操作。
    @Test void cancelThenIdentityChangeIsDenied() {
        // 创建记录编号：在测试回调之间共享可见的用户编号，模拟处理中切换身份。
        var id = new AtomicLong(7);
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入测试任务结果或当前键对应的业务值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                id.get(), Set.of("CUSTOMER"), Set.of("order:cancel-own"))));
        // 设置测试替身：检查账号当前是否具有取消本人订单的权限，返回真。
        when(repository.canCancelOwnOrder(anyLong())).thenReturn(true);
        // 设置测试替身：按版本条件将待支付订单改为已取消。
        when(repository.cancelOrder(anyLong(), anyInt(), any())).thenAnswer(invocation -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            id.set(8);
            // 本次检查或变更成功，返回真。
            return true;
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> cancel(), ErrorCode.ACCESS_DENIED);
        // 核验“记录订单状态迁移前后状态和操作主体”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertStatusTransition(any());
    }

    // 验证订单不存在后撤权时优先返回拒绝访问。
    @Test void missingOrderThenRevocationIsDeniedNotNotFound() {
        // 设置测试替身：锁定属于当前用户的订单并读取状态和版本，返回构造没有商品条目的购物车快照所得结果。
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.empty());
        // 设置测试替身：检查账号当前是否具有取消本人订单的权限，返回按声明顺序提供的真、假。
        when(repository.canCancelOwnOrder(7)).thenReturn(true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> cancel(), ErrorCode.ACCESS_DENIED);
        // 核验“按版本条件将待支付订单改为已取消”从未发生，确认该分支的实际副作用。
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    // 验证当前授权仍有效时订单缺失则返回未找到。
    @Test void stillGrantedMissingOrderIsNotFound() {
        // 设置测试替身：锁定属于当前用户的订单并读取状态和版本，返回构造没有商品条目的购物车快照所得结果。
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.empty());
        // 运行本场景并断言RESOURCE_NOT_FOUND 业务错误码。
        expect(() -> cancel(), ErrorCode.RESOURCE_NOT_FOUND);
        // 核验“按版本条件将待支付订单改为已取消”从未发生，确认该分支的实际副作用。
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    // 验证发生业务冲突后撤权时优先返回拒绝访问。
    @Test void conflictThenRevocationIsDeniedNotConflict() {
        // 设置测试替身：锁定属于当前用户的订单并读取状态和版本，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.lockOwnedOrder(7, 11)).thenReturn(Optional.of(paid));
        // 设置测试替身：检查账号当前是否具有取消本人订单的权限，返回按声明顺序提供的真、假。
        when(repository.canCancelOwnOrder(7)).thenReturn(true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> cancel(), ErrorCode.ACCESS_DENIED);
        // 核验“按版本条件将待支付订单改为已取消”从未发生，确认该分支的实际副作用。
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    // 验证鉴权数据库失败时返回依赖不可用。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 设置测试替身：检查账号当前是否具有取消本人订单的权限，模拟依赖抛出异常。
        when(repository.canCancelOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 运行本场景并断言DEPENDENCY_UNAVAILABLE 业务错误码。
        expect(() -> cancel(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核验“按版本条件将待支付订单改为已取消”从未发生，确认该分支的实际副作用。
        verify(repository, never()).cancelOrder(anyLong(), anyInt(), any());
    }

    // 验证取消订单。
    void cancel() {
        // 校验本人取消权限并取消待支付订单和释放预占。
        service.cancelOwned(7, 11, null);
    }

    // 执行传入操作并断言抛出的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 进一步断言异常或结果中的业务属性。
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
