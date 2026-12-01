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
// 引入 PaymentService，用于处理模拟支付尝试的幂等写入与本人支付记录读取，成功时原子推进订单已支付。
import com.example.smartmall.trade.application.PaymentService;
// 引入 PaymentRecord，用于保存模拟支付结果及请求摘要，供支付详情读取和幂等重放。
import com.example.smartmall.trade.domain.PaymentRecord;
// 引入 PaymentRepository，用于定义模拟支付记录、本人订单校验与已支付状态更新的数据访问契约。
import com.example.smartmall.trade.domain.PaymentRepository;
// 引入 PayableOrder，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.PaymentRepository.PayableOrder;
// 引入 TradeIdGenerator，用于为交易持久化记录提供全局编号的端口。
import com.example.smartmall.trade.domain.TradeIdGenerator;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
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
// 引入 PlatformTransactionManager，用于测试事务管理器，用提交与回滚回调核验事务行为。
import org.springframework.transaction.PlatformTransactionManager;
// 使用 TransactionStatus 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionStatus;

// 验证 OrderPayAuthorityService 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class OrderPayAuthorityServiceTests {
    // 为支付仓储替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final PaymentRepository payments = mock(PaymentRepository.class);
    // 为业务编号生成器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    // 为链路号生成器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    // 为事务管理器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    // 为当前状态创建 Mockito 替身，隔离真实依赖并可核验调用。
    final TransactionStatus status = mock(TransactionStatus.class);
    // 为当前登录主体提供器创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 创建当前被测业务服务：处理模拟支付尝试的幂等写入与本人支付记录读取，成功时原子推进订单已支付。
    final PaymentService service = new PaymentService(
            // 按调用顺序传入支付仓储替身、业务编号生成器替身、链路号生成器替身、将快照事件或测试载荷转换为 JSON 的工具、事务管理器替身、当前登录主体提供器。
            payments, ids, traces, new ObjectMapper(), transactions, principals);
    // 创建pending：封装支付事务锁定的本人订单金额状态和版本。
    final PayableOrder pending = new PayableOrder(
            // 按调用顺序传入11 这一固定数值、固定文本“O11”、等待用户支付、按指定十进制文本构造的精确金额、零金额、0 这一固定数值。
            11, "O11", "PENDING_PAYMENT", new BigDecimal("99.90"), BigDecimal.ZERO, 0);
    // 创建paid：封装支付事务锁定的本人订单金额状态和版本。
    final PayableOrder paid = new PayableOrder(
            // 按调用顺序传入11 这一固定数值、固定文本“O11”、支付成功等待仓库处理、按指定十进制文本构造的精确金额、按指定十进制文本构造的精确金额、1 这一固定数值。
            11, "O11", "PAID", new BigDecimal("99.90"), new BigDecimal("99.90"), 1);
    // 创建售后单数据：保存模拟支付结果及请求摘要，供支付详情读取和幂等重放。
    final PaymentRecord record = new PaymentRecord(
            // 按调用顺序传入21 这一固定数值、7 这一固定数值、固定文本“P21”、11 这一固定数值、固定文本“MOCK”、模拟支付成功、按指定十进制文本构造的精确金额。
            21, 7, "P21", 11, "MOCK", "SUCCESS", new BigDecimal("99.90"),
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "idem-1", "MOCK-P21", new byte[32], "MOCK_SUCCESS",
            // 在当前参数位置传入按 ISO-8601 文本解析的固定 UTC 时刻。
            Instant.parse("2026-11-02T07:00:00Z"),
            // 在当前参数位置传入按 ISO-8601 文本解析的固定 UTC 时刻。
            Instant.parse("2026-11-02T07:00:00Z"),
            // 在当前参数位置传入按 ISO-8601 文本解析的固定 UTC 时刻。
            Instant.parse("2026-11-02T07:00:00Z"));

    // 为当前测试准备登录主体、数据库权限和基础业务返回值。
    @BeforeEach void actor() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("CUSTOMER"), Set.of("order:pay-own"))));
        // 设置测试替身：检查账号当前是否具有支付本人订单的权限，返回真。
        when(payments.canPayOwnOrder(7)).thenReturn(true);
        // 设置测试替身：查询该幂等键对应的历史处理记录，返回构造没有商品条目的购物车快照所得结果。
        when(payments.findByIdempotencyKey(any())).thenReturn(Optional.empty(), Optional.empty(), Optional.of(record));
        // 设置测试替身：锁定属于当前用户的订单并读取状态和版本，返回构造当前测试声明的值或参数组合所得结果。
        when(payments.lockOwnedOrder(7, 11)).thenReturn(Optional.of(pending));
        // 设置测试替身：按预期版本将待支付订单更新为已支付，返回真。
        when(payments.markOrderPaid(anyLong(), anyInt(), any())).thenReturn(true);
        // 按调用顺序提供固定业务编号，便于核对本次写入的订单库存和事件关系。
        when(ids.nextId()).thenReturn(21L, 22L);
        // 提供固定链路追踪编号，使各审计记录可在测试中关联和断言。
        when(traces.next()).thenReturn("01M6DENCPWGNF0W56DXSTXSGG1");
        // 让事务管理器返回可观察的测试事务状态，业务服务仍通过原有事务模板执行。
        when(transactions.getTransaction(any())).thenReturn(status);
    }

    // 验证没有登录主体时返回未认证错误且不执行写入。
    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        expect(() -> pay(), ErrorCode.UNAUTHORIZED);
        // 核验“查询该幂等键对应的历史处理记录”从未发生，确认该分支的实际副作用。
        verify(payments, never()).findByIdempotencyKey(any());
        // 核验“检查账号当前是否具有支付本人订单的权限”从未发生，确认该分支的实际副作用。
        verify(payments, never()).canPayOwnOrder(anyLong());
        // 核验“保存本次模拟支付尝试及请求摘要”从未发生，确认该分支的实际副作用。
        verify(payments, never()).insertPayment(any());
    }

    // 验证伪造订单权限不能替代数据库当前授权。
    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        // 设置测试替身：检查账号当前是否具有支付本人订单的权限，返回假。
        when(payments.canPayOwnOrder(7)).thenReturn(false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> pay(), ErrorCode.ACCESS_DENIED);
        // 核验“查询该幂等键对应的历史处理记录”从未发生，确认该分支的实际副作用。
        verify(payments, never()).findByIdempotencyKey(any());
        // 核验“保存本次模拟支付尝试及请求摘要”从未发生，确认该分支的实际副作用。
        verify(payments, never()).insertPayment(any());
    }

    // 验证传入用户与当前身份不符时拒绝访问且不执行写入。
    @Test void actorMismatchIsDeniedBeforeWrite() {
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.pay(8, "idem-1", 11, "SUCCESS"), ErrorCode.ACCESS_DENIED);
        // 核验“查询该幂等键对应的历史处理记录”从未发生，确认该分支的实际副作用。
        verify(payments, never()).findByIdempotencyKey(any());
        // 核验“保存本次模拟支付尝试及请求摘要”从未发生，确认该分支的实际副作用。
        verify(payments, never()).insertPayment(any());
    }

    // 验证当前授权仍有效时模拟支付成功。
    @Test void stillGrantedPaySucceeds() {
        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(service.pay(7, "idem-1", 11, "SUCCESS").replayed()).isFalse();
        // 核验“检查账号当前是否具有支付本人订单的权限”发生预期次数，确认该分支的实际副作用。
        verify(payments, times(3)).canPayOwnOrder(7);
        // 核验“保存本次模拟支付尝试及请求摘要”发生预期次数，确认该分支的实际副作用。
        verify(payments).insertPayment(any());
        // 核验“按预期版本将待支付订单更新为已支付”发生预期次数，确认该分支的实际副作用。
        verify(payments).markOrderPaid(anyLong(), anyInt(), any());
        // 核验“保存订单状态变更的审计日志”发生预期次数，确认该分支的实际副作用。
        verify(payments).insertStatusLog(any());
    }

    // 验证模拟支付后实时授权撤销时拒绝操作。
    @Test void payThenCurrentGrantRevocationIsDenied() {
        // 创建依赖调用后是否发生状态变化的测试标记：在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
        var after = new AtomicBoolean();
        // 设置测试替身：检查账号当前是否具有支付本人订单的权限。
        when(payments.canPayOwnOrder(7)).thenAnswer(invocation -> !after.get());
        // 设置测试替身：按预期版本将待支付订单更新为已支付。
        when(payments.markOrderPaid(anyLong(), anyInt(), any())).thenAnswer(invocation -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            after.set(true);
            // 本次检查或变更成功，返回真。
            return true;
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> pay(), ErrorCode.ACCESS_DENIED);
        // 核验“保存本次模拟支付尝试及请求摘要”发生预期次数，确认该分支的实际副作用。
        verify(payments).insertPayment(any());
        // 核验“按预期版本将待支付订单更新为已支付”发生预期次数，确认该分支的实际副作用。
        verify(payments).markOrderPaid(anyLong(), anyInt(), any());
        // 核验“保存订单状态变更的审计日志”从未发生，确认该分支的实际副作用。
        verify(payments, never()).insertStatusLog(any());
    }

    // 验证模拟支付后登录身份变化时拒绝操作。
    @Test void payThenIdentityChangeIsDenied() {
        // 创建记录编号：在测试回调之间共享可见的用户编号，模拟处理中切换身份。
        var id = new AtomicLong(7);
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入测试任务结果或当前键对应的业务值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                id.get(), Set.of("CUSTOMER"), Set.of("order:pay-own"))));
        // 设置测试替身：检查账号当前是否具有支付本人订单的权限，返回真。
        when(payments.canPayOwnOrder(anyLong())).thenReturn(true);
        // 设置测试替身：按预期版本将待支付订单更新为已支付。
        when(payments.markOrderPaid(anyLong(), anyInt(), any())).thenAnswer(invocation -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            id.set(8);
            // 本次检查或变更成功，返回真。
            return true;
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> pay(), ErrorCode.ACCESS_DENIED);
        // 核验“保存订单状态变更的审计日志”从未发生，确认该分支的实际副作用。
        verify(payments, never()).insertStatusLog(any());
    }

    // 验证订单不存在后撤权时优先返回拒绝访问。
    @Test void missingOrderThenRevocationIsDeniedNotNotFound() {
        // 设置测试替身：锁定属于当前用户的订单并读取状态和版本，返回构造没有商品条目的购物车快照所得结果。
        when(payments.lockOwnedOrder(7, 11)).thenReturn(Optional.empty());
        // 设置测试替身：检查账号当前是否具有支付本人订单的权限，返回按声明顺序提供的真、真、假。
        when(payments.canPayOwnOrder(7)).thenReturn(true, true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> pay(), ErrorCode.ACCESS_DENIED);
        // 核验“保存本次模拟支付尝试及请求摘要”从未发生，确认该分支的实际副作用。
        verify(payments, never()).insertPayment(any());
    }

    // 验证当前授权仍有效时订单缺失则返回未找到。
    @Test void stillGrantedMissingOrderIsNotFound() {
        // 设置测试替身：锁定属于当前用户的订单并读取状态和版本，返回构造没有商品条目的购物车快照所得结果。
        when(payments.lockOwnedOrder(7, 11)).thenReturn(Optional.empty());
        // 运行本场景并断言RESOURCE_NOT_FOUND 业务错误码。
        expect(() -> pay(), ErrorCode.RESOURCE_NOT_FOUND);
        // 核验“保存本次模拟支付尝试及请求摘要”从未发生，确认该分支的实际副作用。
        verify(payments, never()).insertPayment(any());
    }

    // 验证发生业务冲突后撤权时优先返回拒绝访问。
    @Test void conflictThenRevocationIsDeniedNotConflict() {
        // 设置测试替身：锁定属于当前用户的订单并读取状态和版本，返回构造当前测试声明的值或参数组合所得结果。
        when(payments.lockOwnedOrder(7, 11)).thenReturn(Optional.of(paid));
        // 设置测试替身：检查账号当前是否具有支付本人订单的权限，返回按声明顺序提供的真、真、假。
        when(payments.canPayOwnOrder(7)).thenReturn(true, true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> pay(), ErrorCode.ACCESS_DENIED);
        // 核验“保存本次模拟支付尝试及请求摘要”从未发生，确认该分支的实际副作用。
        verify(payments, never()).insertPayment(any());
    }

    // 验证鉴权数据库失败时返回依赖不可用。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 设置测试替身：检查账号当前是否具有支付本人订单的权限，模拟依赖抛出异常。
        when(payments.canPayOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 运行本场景并断言DEPENDENCY_UNAVAILABLE 业务错误码。
        expect(() -> pay(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核验“保存本次模拟支付尝试及请求摘要”从未发生，确认该分支的实际副作用。
        verify(payments, never()).insertPayment(any());
    }

    // 验证模拟支付。
    void pay() {
        // 在当前参数位置传入验证模拟支付所得结果。
        service.pay(7, "idem-1", 11, "SUCCESS");
    }

    // 执行传入操作并断言抛出的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 进一步断言异常或结果中的业务属性。
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
