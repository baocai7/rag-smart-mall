// 本文件属于交易模块的测试或模块根包。
package com.example.smartmall.trade;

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
// 引入 OrderAddressCiphers，用于封装订单固化的收货地址密文和摘要，以字节副本保护快照不被外部修改。
import com.example.smartmall.trade.domain.OrderAddressCiphers;
// 引入 OrderRepository，用于定义本人订单读写、下单地址商品复验、库存预占及订单事务消息的数据访问契约。
import com.example.smartmall.trade.domain.OrderRepository;
// 引入 PlacedOrder，用于汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
import com.example.smartmall.trade.domain.PlacedOrder;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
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

// 验证 OrderDetailAuthorityService 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class OrderDetailAuthorityServiceTests {
    // 为订单访问或状态流转依赖替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final OrderRepository orders = mock(OrderRepository.class);
    // 为当前登录主体提供器创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 创建当前被测业务服务：按本人归属分页和读取订单，在返回前复验当前顾客读取权限。
    final OrderReadService service = new OrderReadService(orders, principals);
    // 创建已创建订单的测试样本：汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
    final PlacedOrder placed = new PlacedOrder(
            // 按调用顺序传入11 这一固定数值、固定文本“O11”、7 这一固定数值、等待用户支付。
            11, "O11", 7, "PENDING_PAYMENT",
            // 按调用顺序传入按 ISO-8601 文本解析的固定 UTC 时刻、按 ISO-8601 文本解析的固定 UTC 时刻。
            Instant.parse("2026-11-02T06:00:00Z"), Instant.parse("2026-11-02T06:00:00Z"),
            // 按调用顺序传入空值、按指定十进制文本构造的精确金额、零金额、按指定十进制文本构造的精确金额。
            null, new BigDecimal("89.90"), BigDecimal.ZERO, new BigDecimal("89.90"),
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "idem-1", new byte[32],
            // 在此参数位置构造封装订单固化的收货地址密文和摘要，以字节副本保护快照不被外部修改。
            new OrderAddressCiphers(
                    // 在此参数位置构造固定长度字节数组，存放随机凭证原料或测试密文。
                    new byte[] {1}, new byte[] {2}, new byte[] {3},
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "110000", "110100", "110105", new byte[] {4}, new byte[32]),
            // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
            List.of(), List.of());

    // 为当前测试准备登录主体、数据库权限和基础业务返回值。
    @BeforeEach void actor() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("CUSTOMER"), Set.of("order:read-own"))));
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限，返回真。
        when(orders.canReadOwnOrder(7)).thenReturn(true);
        // 设置测试替身：按编号读取当前用户拥有的业务记录，返回构造当前测试声明的值或参数组合所得结果。
        when(orders.findOwnedById(7, 11)).thenReturn(Optional.of(placed));
    }

    // 验证没有登录主体时返回未认证错误且不查询业务记录。
    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        expect(() -> detail(), ErrorCode.UNAUTHORIZED);
        // 核验“按编号读取当前用户拥有的业务记录”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findOwnedById(anyLong(), anyLong());
        // 核验“检查账号当前是否具有读取本人订单的权限”从未发生，确认该分支的实际副作用。
        verify(orders, never()).canReadOwnOrder(anyLong());
    }

    // 验证伪造订单权限不能替代数据库当前授权。
    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限，返回假。
        when(orders.canReadOwnOrder(7)).thenReturn(false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> detail(), ErrorCode.ACCESS_DENIED);
        // 核验“按编号读取当前用户拥有的业务记录”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findOwnedById(anyLong(), anyLong());
    }

    // 验证传入用户与当前身份不符时拒绝访问且不查询业务记录。
    @Test void actorMismatchIsDeniedBeforeFind() {
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.getOwned(8, 11), ErrorCode.ACCESS_DENIED);
        // 核验“按编号读取当前用户拥有的业务记录”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findOwnedById(anyLong(), anyLong());
    }

    // 验证当前授权仍有效时读取记录成功。
    @Test void stillGrantedReadSucceeds() {
        // 断言校验归属与当前权限后读取本人业务记录所得结果符合本场景期望。
        assertThat(service.getOwned(7, 11).id()).isEqualTo(11);
        // 核验“检查账号当前是否具有读取本人订单的权限”发生预期次数，确认该分支的实际副作用。
        verify(orders, times(2)).canReadOwnOrder(7);
        // 核验“按编号读取当前用户拥有的业务记录”发生预期次数，确认该分支的实际副作用。
        verify(orders).findOwnedById(7, 11);
    }

    // 验证读取业务记录后实时授权撤销时拒绝操作。
    @Test void readThenCurrentGrantRevocationIsDenied() {
        // 创建依赖调用后是否发生状态变化的测试标记：在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
        var after = new AtomicBoolean();
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限。
        when(orders.canReadOwnOrder(7)).thenAnswer(invocation -> !after.get());
        // 设置测试替身：按编号读取当前用户拥有的业务记录。
        when(orders.findOwnedById(7, 11)).thenAnswer(invocation -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            after.set(true);
            // 返回构造当前测试声明的值或参数组合所得结果。
            return Optional.of(placed);
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> detail(), ErrorCode.ACCESS_DENIED);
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
        // 设置测试替身：按编号读取当前用户拥有的业务记录。
        when(orders.findOwnedById(7, 11)).thenAnswer(invocation -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            id.set(8);
            // 返回构造当前测试声明的值或参数组合所得结果。
            return Optional.of(placed);
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> detail(), ErrorCode.ACCESS_DENIED);
    }

    // 验证订单不存在后撤权时优先返回拒绝访问。
    @Test void missingOrderThenRevocationIsDeniedNotNotFound() {
        // 设置测试替身：按编号读取当前用户拥有的业务记录，返回构造没有商品条目的购物车快照所得结果。
        when(orders.findOwnedById(7, 11)).thenReturn(Optional.empty());
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限，返回按声明顺序提供的真、假。
        when(orders.canReadOwnOrder(7)).thenReturn(true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> detail(), ErrorCode.ACCESS_DENIED);
    }

    // 验证当前授权仍有效时订单缺失则返回未找到。
    @Test void stillGrantedMissingOrderIsNotFound() {
        // 设置测试替身：按编号读取当前用户拥有的业务记录，返回构造没有商品条目的购物车快照所得结果。
        when(orders.findOwnedById(7, 11)).thenReturn(Optional.empty());
        // 运行本场景并断言RESOURCE_NOT_FOUND 业务错误码。
        expect(() -> detail(), ErrorCode.RESOURCE_NOT_FOUND);
    }

    // 验证鉴权数据库失败时返回依赖不可用。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限，模拟依赖抛出异常。
        when(orders.canReadOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 运行本场景并断言DEPENDENCY_UNAVAILABLE 业务错误码。
        expect(() -> detail(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核验“按编号读取当前用户拥有的业务记录”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findOwnedById(anyLong(), anyLong());
    }

    // 用固定样本参数调用被测订单详情入口，供不同授权场景复用。
    void detail() {
        // 校验归属与当前权限后读取本人业务记录。
        service.getOwned(7, 11);
    }

    // 执行传入操作并断言抛出的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 进一步断言异常或结果中的业务属性。
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
