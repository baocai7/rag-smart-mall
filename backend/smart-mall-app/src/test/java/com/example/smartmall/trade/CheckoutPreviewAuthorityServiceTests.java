// 本文件属于交易模块的测试或模块根包。
package com.example.smartmall.trade;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.any;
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
// 引入 CheckoutPreviewService，用于从勾选购物车生成有时效的结算快照，供下单复验金额商品和地址版本。
import com.example.smartmall.trade.application.CheckoutPreviewService;
// 引入 CartItemValidity，用于列出购物车行有效下架规格禁用缺货和库存不足等判定结果。
import com.example.smartmall.trade.domain.CartItemValidity;
// 引入 CartLine，用于保存购物车行的商品展示数据购买数量实时价格库存与有效性。
import com.example.smartmall.trade.domain.CartLine;
// 引入 CartRepository，用于定义有效购物车和条目写入、实时商品库存查询以及顾客权限校验的数据访问契约。
import com.example.smartmall.trade.domain.CartRepository;
// 引入 CartSnapshot，用于保存购物车商品行及重新汇总后的数量金额和勾选状态。
import com.example.smartmall.trade.domain.CartSnapshot;
// 引入 CheckoutAddressRevision，用于封装结算地址版本与密文，供下单发现预览后发生的地址变化。
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
// 引入 CheckoutPreviewStore，用于结算预览快照的限时保存查找与失效端口。
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
// 引入 CheckoutPreviewTokenGenerator，用于生成随机结算预览凭证的端口。
import com.example.smartmall.trade.domain.CheckoutPreviewTokenGenerator;
// 引入 CheckoutRepository，用于定义本人收货地址版本与当前下单权限查询的数据访问契约。
import com.example.smartmall.trade.domain.CheckoutRepository;
// 引入 CheckoutPreviewProperties，用于绑定结算预览的有效期配置并拒绝超出支持范围的时长。
import com.example.smartmall.trade.infrastructure.CheckoutPreviewProperties;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Clock 表示或计算业务时间。
import java.time.Clock;
// 使用 Duration 表示或计算业务时间。
import java.time.Duration;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 ZoneOffset 表示或计算业务时间。
import java.time.ZoneOffset;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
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

// 验证 CheckoutPreviewAuthorityService 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class CheckoutPreviewAuthorityServiceTests {
    // 为购物车数据访问替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CartRepository carts = mock(CartRepository.class);
    // 为结算权限和地址访问替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CheckoutRepository checkout = mock(CheckoutRepository.class);
    // 为结算预览存储替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CheckoutPreviewStore store = mock(CheckoutPreviewStore.class);
    // 为随机预览凭证生成器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CheckoutPreviewTokenGenerator tokens = mock(CheckoutPreviewTokenGenerator.class);
    // 创建当前模块配置参数：绑定结算预览的有效期配置并拒绝超出支持范围的时长。
    final CheckoutPreviewProperties properties = new CheckoutPreviewProperties(Duration.ofMinutes(10));
    // 准备可注入的时间来源：固定 UTC 时钟，使预览有效期与超时边界可重复验证。
    final Clock clock = Clock.fixed(Instant.parse("2026-11-02T06:00:00Z"), ZoneOffset.UTC);
    // 为当前登录主体提供器创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 创建当前被测业务服务：从勾选购物车生成有时效的结算快照，供下单复验金额商品和地址版本。
    final CheckoutPreviewService service = new CheckoutPreviewService(
            // 按调用顺序传入购物车数据访问替身、结算权限和地址访问替身、结算预览存储替身、随机预览凭证生成器替身、当前模块配置参数、可注入的时间来源、当前登录主体提供器。
            carts, checkout, store, tokens, properties, clock, principals);
    // 创建收货地址数据：封装结算地址版本与密文，供下单发现预览后发生的地址变化。
    final CheckoutAddressRevision address = new CheckoutAddressRevision(
            // 按调用顺序传入11 这一固定数值、按 ISO-8601 文本解析的固定 UTC 时刻。
            11, Instant.parse("2026-11-02T05:00:00Z"),
            // 在此参数位置构造固定长度字节数组，存放随机凭证原料或测试密文。
            new byte[] {1}, new byte[] {2}, new byte[] {3},
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "110000", "110100", "110105", new byte[] {4});
    // 创建是否可参与结算：保存购物车行的商品展示数据购买数量实时价格库存与有效性。
    final CartLine valid = new CartLine(
            // 按调用顺序传入1 这一固定数值、21 这一固定数值、固定文本“Item”、固定文本“SKU”、构造当前测试声明的值或参数组合所得结果、空值。
            1, 21, "Item", "SKU", Map.of("Color", "Black"), null,
            // 按调用顺序传入1 这一固定数值、真、按指定十进制文本构造的精确金额、10 这一固定数值、商品行可正常结算。
            1, true, new BigDecimal("89.90"), 10, CartItemValidity.VALID);

    // 为当前测试准备登录主体、数据库权限和基础业务返回值。
    @BeforeEach void actor() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("CUSTOMER"), Set.of("order:create"))));
        // 设置测试替身：检查账号当前是否具有顾客下单权限，返回真。
        when(checkout.canCreateOwnOrder(7)).thenReturn(true);
        // 设置测试替身：查询属于该用户且未删除的地址版本与密文，返回构造当前测试声明的值或参数组合所得结果。
        when(checkout.findOwnedAddressRevision(7, 11)).thenReturn(Optional.of(address));
        // 设置测试替身：读取有效购物车并重新计算商品有效性和金额，返回构造当前测试声明的值或参数组合所得结果。
        when(carts.findActiveCart(7)).thenReturn(new CartSnapshot(List.of(valid)));
        // 设置测试替身：以安全随机字节生成 URL 安全的结算预览凭证，返回固定文本“preview-token”。
        when(tokens.nextToken()).thenReturn("preview-token");
    }

    // 验证没有登录主体时返回未认证错误且不查询业务记录。
    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        expect(() -> service.create(7, 11), ErrorCode.UNAUTHORIZED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(store, tokens);
        // 核验“查询属于该用户且未删除的地址版本与密文”从未发生，确认该分支的实际副作用。
        verify(checkout, never()).findOwnedAddressRevision(anyLong(), anyLong());
        // 核验“检查账号当前是否具有顾客下单权限”从未发生，确认该分支的实际副作用。
        verify(checkout, never()).canCreateOwnOrder(anyLong());
    }

    // 验证伪造订单权限不能替代数据库当前授权。
    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        // 设置测试替身：检查账号当前是否具有顾客下单权限，返回假。
        when(checkout.canCreateOwnOrder(7)).thenReturn(false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.create(7, 11), ErrorCode.ACCESS_DENIED);
        // 核验“查询属于该用户且未删除的地址版本与密文”从未发生，确认该分支的实际副作用。
        verify(checkout, never()).findOwnedAddressRevision(anyLong(), anyLong());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(store);
    }

    // 验证传入用户与当前身份不符时拒绝访问且不查询业务记录。
    @Test void actorMismatchIsDeniedBeforeFind() {
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.create(8, 11), ErrorCode.ACCESS_DENIED);
        // 核验“查询属于该用户且未删除的地址版本与密文”从未发生，确认该分支的实际副作用。
        verify(checkout, never()).findOwnedAddressRevision(anyLong(), anyLong());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(store);
    }

    // 验证当前授权仍有效时结算预览成功。
    @Test void stillGrantedPreviewSucceeds() {
        // 断言当前被测业务服务中的预览是否可用于下单符合本场景期望。
        assertThat(service.create(7, 11).ready()).isTrue();
        // 核验“检查账号当前是否具有顾客下单权限”发生预期次数，确认该分支的实际副作用。
        verify(checkout, times(2)).canCreateOwnOrder(7);
        // 核验“将结算预览快照序列化并设置限时存储”发生预期次数，确认该分支的实际副作用。
        verify(store).save(any(), any(), any());
    }

    // 验证读取业务记录后实时授权撤销时拒绝操作。
    @Test void readThenCurrentGrantRevocationIsDenied() {
        // 创建依赖调用后是否发生状态变化的测试标记：在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
        var after = new AtomicBoolean();
        // 设置测试替身：检查账号当前是否具有顾客下单权限。
        when(checkout.canCreateOwnOrder(7)).thenAnswer(i -> !after.get());
        // 设置测试替身：读取有效购物车并重新计算商品有效性和金额。
        when(carts.findActiveCart(7)).thenAnswer(i -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            after.set(true);
            // 组装并返回保存购物车商品行及重新汇总后的数量金额和勾选状态。
            return new CartSnapshot(List.of(valid));
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.create(7, 11), ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(store);
    }

    // 验证读取业务记录后登录身份变化时拒绝操作。
    @Test void readThenIdentityChangeIsDenied() {
        // 创建记录编号：在测试回调之间共享可见的用户编号，模拟处理中切换身份。
        var id = new AtomicLong(7);
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入测试任务结果或当前键对应的业务值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                id.get(), Set.of("CUSTOMER"), Set.of("order:create"))));
        // 设置测试替身：检查账号当前是否具有顾客下单权限，返回真。
        when(checkout.canCreateOwnOrder(anyLong())).thenReturn(true);
        // 设置测试替身：读取有效购物车并重新计算商品有效性和金额。
        when(carts.findActiveCart(7)).thenAnswer(i -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            id.set(8);
            // 组装并返回保存购物车商品行及重新汇总后的数量金额和勾选状态。
            return new CartSnapshot(List.of(valid));
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.create(7, 11), ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(store);
    }

    // 验证地址不存在后撤权时优先返回拒绝访问。
    @Test void missingAddressThenRevocationIsDeniedNotNotFound() {
        // 设置测试替身：查询属于该用户且未删除的地址版本与密文，返回构造没有商品条目的购物车快照所得结果。
        when(checkout.findOwnedAddressRevision(7, 11)).thenReturn(Optional.empty());
        // 设置测试替身：检查账号当前是否具有顾客下单权限，返回按声明顺序提供的真、假。
        when(checkout.canCreateOwnOrder(7)).thenReturn(true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.create(7, 11), ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(store);
    }

    // 验证当前授权仍有效时地址缺失则返回未找到。
    @Test void stillGrantedMissingAddressIsNotFound() {
        // 设置测试替身：查询属于该用户且未删除的地址版本与密文，返回构造没有商品条目的购物车快照所得结果。
        when(checkout.findOwnedAddressRevision(7, 11)).thenReturn(Optional.empty());
        // 运行本场景并断言RESOURCE_NOT_FOUND 业务错误码。
        expect(() -> service.create(7, 11), ErrorCode.RESOURCE_NOT_FOUND);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(store);
    }

    // 验证购物车为空后撤权时优先返回拒绝访问。
    @Test void emptyCartThenRevocationIsDeniedNotConflict() {
        // 设置测试替身：读取有效购物车并重新计算商品有效性和金额，返回构造没有商品条目的购物车快照所得结果。
        when(carts.findActiveCart(7)).thenReturn(CartSnapshot.empty());
        // 设置测试替身：检查账号当前是否具有顾客下单权限，返回按声明顺序提供的真、假。
        when(checkout.canCreateOwnOrder(7)).thenReturn(true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.create(7, 11), ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(store);
    }

    // 验证鉴权数据库失败时返回依赖不可用。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 设置测试替身：检查账号当前是否具有顾客下单权限，模拟依赖抛出异常。
        when(checkout.canCreateOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 运行本场景并断言DEPENDENCY_UNAVAILABLE 业务错误码。
        expect(() -> service.create(7, 11), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(store);
    }

    // 执行传入操作并断言抛出的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 进一步断言异常或结果中的业务属性。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
