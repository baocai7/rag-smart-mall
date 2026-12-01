// 本文件属于交易模块的测试或模块根包。
package com.example.smartmall.trade;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyInt;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyLong;
// 使用 doAnswer 配置或验证测试依赖替身。
import static org.mockito.Mockito.doAnswer;
// 使用 mock 配置或验证测试依赖替身。
import static org.mockito.Mockito.mock;
// 使用 never 配置或验证测试依赖替身。
import static org.mockito.Mockito.never;
// 使用 times 配置或验证测试依赖替身。
import static org.mockito.Mockito.times;
// 使用 verify 配置或验证测试依赖替身。
import static org.mockito.Mockito.verify;
// 使用 verifyNoInteractions 配置或验证测试依赖替身。
import static org.mockito.Mockito.verifyNoInteractions;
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
// 引入 CartService，用于协调本人购物车读写，复验实时顾客权限与商品库存，返回重新计算的购物车。
import com.example.smartmall.trade.application.CartService;
// 引入 CartRepository，用于定义有效购物车和条目写入、实时商品库存查询以及顾客权限校验的数据访问契约。
import com.example.smartmall.trade.domain.CartRepository;
// 引入 CartSkuAvailability，用于封装购物车写入前检查的商品规格可售状态与当前可用数量。
import com.example.smartmall.trade.domain.CartSkuAvailability;
// 引入 CartSnapshot，用于保存购物车商品行及重新汇总后的数量金额和勾选状态。
import com.example.smartmall.trade.domain.CartSnapshot;
// 引入 TradeIdGenerator，用于为交易持久化记录提供全局编号的端口。
import com.example.smartmall.trade.domain.TradeIdGenerator;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 OptionalInt 保存集合可选结果或处理编码。
import java.util.OptionalInt;
// 使用 OptionalLong 保存集合可选结果或处理编码。
import java.util.OptionalLong;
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

// 验证 CartAddAuthorityService 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class CartAddAuthorityServiceTests {
    // 为本模块持久化访问接口创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CartRepository repository = mock(CartRepository.class);
    // 为业务编号生成器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    // 为当前登录主体提供器创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 创建当前被测业务服务：协调本人购物车读写，复验实时顾客权限与商品库存，返回重新计算的购物车。
    final CartService service = new CartService(repository, ids, principals);
    // 创建available：封装购物车写入前检查的商品规格可售状态与当前可用数量。
    final CartSkuAvailability available = new CartSkuAvailability(
            // 按调用顺序传入11 这一固定数值、按指定十进制文本构造的精确金额、120 这一固定数值、真、真。
            11, new BigDecimal("89.90"), 120, true, true);

    // 为当前测试准备登录主体、数据库权限和基础业务返回值。
    @BeforeEach void actor() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("CUSTOMER"), Set.of("cart:manage-own"))));
        // 设置测试替身：检查账号当前是否具有顾客购物车权限，返回真。
        when(repository.canAccessOwnCart(7)).thenReturn(true);
        // 设置测试替身：锁定有效用户记录，协调同一用户的购物车和下单写入，返回真。
        when(repository.lockActiveUser(7)).thenReturn(true);
        // 设置测试替身：读取规格当前可售状态与启用仓库中的可用库存，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findSkuAvailability(11)).thenReturn(Optional.of(available));
        // 设置测试替身：查找该用户当前有效购物车的编号，返回构造没有商品条目的购物车快照所得结果。
        when(repository.findActiveCartId(7)).thenReturn(OptionalLong.empty());
        // 按调用顺序提供固定业务编号，便于核对本次写入的订单库存和事件关系。
        when(ids.nextId()).thenReturn(21L, 31L);
        // 设置测试替身：锁定购物车商品条目并读取当前数量，返回构造没有商品条目的购物车快照所得结果。
        when(repository.lockItemQuantity(21, 11)).thenReturn(OptionalInt.empty());
        // 设置测试替身：读取有效购物车并重新计算商品有效性和金额，返回构造没有商品条目的购物车快照所得结果。
        when(repository.findActiveCart(7)).thenReturn(CartSnapshot.empty());
    }

    // 验证没有登录主体时返回未认证错误且不执行写入。
    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        expect(() -> service.add(7, 11, 1), ErrorCode.UNAUTHORIZED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(ids);
        // 核验“锁定有效用户记录，协调同一用户的购物车和下单写入”从未发生，确认该分支的实际副作用。
        verify(repository, never()).lockActiveUser(anyLong());
        // 核验“新建购物车商品条目”从未发生，确认该分支的实际副作用。
        verify(repository, never()).createItem(anyLong(), anyLong(), anyLong(), anyInt());
        // 核验“检查账号当前是否具有顾客购物车权限”从未发生，确认该分支的实际副作用。
        verify(repository, never()).canAccessOwnCart(anyLong());
    }

    // 验证伪造购物车权限不能替代数据库当前授权。
    @Test void forgedCartGrantCannotReplaceFreshDatabaseGrant() {
        // 设置测试替身：检查账号当前是否具有顾客购物车权限，返回假。
        when(repository.canAccessOwnCart(7)).thenReturn(false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.add(7, 11, 1), ErrorCode.ACCESS_DENIED);
        // 核验“锁定有效用户记录，协调同一用户的购物车和下单写入”从未发生，确认该分支的实际副作用。
        verify(repository, never()).lockActiveUser(anyLong());
        // 核验“新建购物车商品条目”从未发生，确认该分支的实际副作用。
        verify(repository, never()).createItem(anyLong(), anyLong(), anyLong(), anyInt());
    }

    // 验证传入用户与当前身份不符时拒绝访问且不执行写入。
    @Test void actorMismatchIsDeniedBeforeWrite() {
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.add(8, 11, 1), ErrorCode.ACCESS_DENIED);
        // 核验“锁定有效用户记录，协调同一用户的购物车和下单写入”从未发生，确认该分支的实际副作用。
        verify(repository, never()).lockActiveUser(anyLong());
        // 核验“新建购物车商品条目”从未发生，确认该分支的实际副作用。
        verify(repository, never()).createItem(anyLong(), anyLong(), anyLong(), anyInt());
    }

    // 验证当前授权仍有效时创建记录成功。
    @Test void stillGrantedCreateSucceeds() {
        // 断言当前被测业务服务中的事务中新创建的业务结果符合本场景期望。
        assertThat(service.add(7, 11, 2).created()).isTrue();
        // 核验“检查账号当前是否具有顾客购物车权限”发生预期次数，确认该分支的实际副作用。
        verify(repository, times(2)).canAccessOwnCart(7);
        // 核验“为用户创建有效购物车主记录”发生预期次数，确认该分支的实际副作用。
        verify(repository).createActiveCart(21, 7);
        // 核验“新建购物车商品条目”发生预期次数，确认该分支的实际副作用。
        verify(repository).createItem(31, 21, 11, 2);
    }

    // 验证当前授权仍有效时合并条目成功。
    @Test void stillGrantedMergeSucceeds() {
        // 设置测试替身：查找该用户当前有效购物车的编号，返回包含已存在条目数量或购物车编号的可选数值。
        when(repository.findActiveCartId(7)).thenReturn(OptionalLong.of(21));
        // 设置测试替身：锁定购物车商品条目并读取当前数量，返回包含已存在条目数量或购物车编号的可选数值。
        when(repository.lockItemQuantity(21, 11)).thenReturn(OptionalInt.of(2));
        // 断言当前被测业务服务中的事务中新创建的业务结果符合本场景期望。
        assertThat(service.add(7, 11, 1).created()).isFalse();
        // 核验“修改购物车商品数量”发生预期次数，确认该分支的实际副作用。
        verify(repository).updateItemQuantity(21, 11, 3);
        // 核验“新建购物车商品条目”从未发生，确认该分支的实际副作用。
        verify(repository, never()).createItem(anyLong(), anyLong(), anyLong(), anyInt());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(ids);
    }

    // 验证创建业务记录后实时授权撤销时拒绝操作。
    @Test void createThenCurrentGrantRevocationIsDenied() {
        // 创建依赖调用后是否发生状态变化的测试标记：在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
        var after = new AtomicBoolean();
        // 设置测试替身：检查账号当前是否具有顾客购物车权限。
        when(repository.canAccessOwnCart(7)).thenAnswer(i -> !after.get());
        // 通过测试回调在指定依赖调用发生时改变授权身份或计数，模拟业务处理中发生变化。
        doAnswer(i -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            after.set(true);
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        // 设置测试依赖的返回结果或抛错行为。
        }).when(repository).createItem(anyLong(), anyLong(), anyLong(), anyInt());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.add(7, 11, 1), ErrorCode.ACCESS_DENIED);
        // 核验“新建购物车商品条目”发生预期次数，确认该分支的实际副作用。
        verify(repository).createItem(31, 21, 11, 1);
    }

    // 验证创建业务记录后登录身份变化时拒绝操作。
    @Test void createThenIdentityChangeIsDenied() {
        // 创建记录编号：在测试回调之间共享可见的用户编号，模拟处理中切换身份。
        var id = new AtomicLong(7);
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入测试任务结果或当前键对应的业务值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                id.get(), Set.of("CUSTOMER"), Set.of("cart:manage-own"))));
        // 设置测试替身：检查账号当前是否具有顾客购物车权限，返回真。
        when(repository.canAccessOwnCart(anyLong())).thenReturn(true);
        // 通过测试回调在指定依赖调用发生时改变授权身份或计数，模拟业务处理中发生变化。
        doAnswer(i -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            id.set(8);
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        // 设置测试依赖的返回结果或抛错行为。
        }).when(repository).createItem(anyLong(), anyLong(), anyLong(), anyInt());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.add(7, 11, 1), ErrorCode.ACCESS_DENIED);
    }

    // 验证用户不存在后撤权时优先返回拒绝访问。
    @Test void missingUserThenRevocationIsDeniedNotNotFound() {
        // 设置测试替身：锁定有效用户记录，协调同一用户的购物车和下单写入，返回假。
        when(repository.lockActiveUser(7)).thenReturn(false);
        // 设置测试替身：检查账号当前是否具有顾客购物车权限，返回按声明顺序提供的真、假。
        when(repository.canAccessOwnCart(7)).thenReturn(true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.add(7, 11, 1), ErrorCode.ACCESS_DENIED);
        // 核验“新建购物车商品条目”从未发生，确认该分支的实际副作用。
        verify(repository, never()).createItem(anyLong(), anyLong(), anyLong(), anyInt());
    }

    // 验证规格不存在后撤权时优先返回拒绝访问。
    @Test void missingSkuThenRevocationIsDeniedNotNotFound() {
        // 设置测试替身：读取规格当前可售状态与启用仓库中的可用库存，返回构造没有商品条目的购物车快照所得结果。
        when(repository.findSkuAvailability(11)).thenReturn(Optional.empty());
        // 设置测试替身：检查账号当前是否具有顾客购物车权限，返回按声明顺序提供的真、假。
        when(repository.canAccessOwnCart(7)).thenReturn(true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.add(7, 11, 1), ErrorCode.ACCESS_DENIED);
        // 核验“新建购物车商品条目”从未发生，确认该分支的实际副作用。
        verify(repository, never()).createItem(anyLong(), anyLong(), anyLong(), anyInt());
    }

    // 验证鉴权数据库失败时返回依赖不可用。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 设置测试替身：检查账号当前是否具有顾客购物车权限，模拟依赖抛出异常。
        when(repository.canAccessOwnCart(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 运行本场景并断言DEPENDENCY_UNAVAILABLE 业务错误码。
        expect(() -> service.add(7, 11, 1), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核验“新建购物车商品条目”从未发生，确认该分支的实际副作用。
        verify(repository, never()).createItem(anyLong(), anyLong(), anyLong(), anyInt());
    }

    // 执行传入操作并断言抛出的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 进一步断言异常或结果中的业务属性。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
