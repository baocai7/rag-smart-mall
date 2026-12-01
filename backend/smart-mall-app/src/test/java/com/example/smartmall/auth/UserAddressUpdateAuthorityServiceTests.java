// 声明UserAddressUpdate所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 any：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 eq：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 nullable：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.nullable;
// 引入 doAnswer：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.doAnswer;
// 引入 mock：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.mock;
// 引入 never：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.never;
// 引入 times：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.times;
// 引入 verify：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verify;
// 引入 verifyNoInteractions：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 UpdateUserAddressCommand：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UpdateUserAddressCommand;
// 引入 UserAddressService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UserAddressService;
// 引入 SensitiveTextProtector：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveTextProtector;
// 引入 SensitiveTextPurpose：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 UserAddressIdGenerator：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserAddressIdGenerator;
// 引入 UserAddressRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserAddressRepository;
// 引入 StoredUserAddress：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserAddressRepository.StoredUserAddress;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 AtomicBoolean：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicLong;
// 引入 BeforeEach：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 QueryTimeoutException：识别数据库访问失败与约束冲突。
import org.springframework.dao.QueryTimeoutException;

// 覆盖UserAddressUpdate的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class UserAddressUpdateAuthorityServiceTests {
    // 创建用户收货地址数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final UserAddressRepository repository = mock(UserAddressRepository.class);
    // 创建标识生成器的模拟对象，用于隔离依赖并控制测试输入。
    final UserAddressIdGenerator ids = mock(UserAddressIdGenerator.class);
    // 创建被测加解密组件的模拟对象，用于隔离依赖并控制测试输入。
    final SensitiveTextProtector protector = mock(SensitiveTextProtector.class);
    // 创建敏感值摘要组件的模拟对象，用于隔离依赖并控制测试输入。
    final SensitiveValueHasher hasher = mock(SensitiveValueHasher.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 取得用户收货地址对象，保存为用户收货地址应用服务供后续使用。
    final UserAddressService service = new UserAddressService(repository, ids, protector, hasher, principals);
    // 取得StoredUserAddress对象，保存为当前已存在的记录供后续使用。
    final StoredUserAddress existing = new StoredUserAddress(
            // 传入11、7、按所需长度新分配的字节缓冲区、按所需长度新分配的字节缓冲区、按所需长度新分配的字节缓冲区，按上方方法或记录构造器的参数顺序绑定。
            11, 7, new byte[] {1}, new byte[] {2}, new byte[] {3},
            // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、按所需长度新分配的字节缓冲区、约定的文本或状态常量、真，按上方方法或记录构造器的参数顺序绑定。
            "110000", "110100", "110105", new byte[] {4}, "家", true);
    // 取得用户收货地址对象，保存为应用层操作命令供后续使用。
    final UpdateUserAddressCommand command = new UpdateUserAddressCommand(
            // 传入7、11、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
            7, 11, "李四", "13900139000", "310000", "310100", "310115", "世纪大道100号", "公司");

    // 准备UserAddressUpdate测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    @BeforeEach void actor() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 传入7、Set经 of 处理得到的业务值、空的不可变集合，按上方方法或记录构造器的参数顺序绑定。
                7, Set.of("CUSTOMER"), Set.of())));
        // 设定模拟依赖对从实时角色权限关系核实用户能否管理自己的地址的返回值，准备当前场景所需前提。
        when(repository.canAccessOwnAddresses(7)).thenReturn(true);
        // 设定模拟依赖对锁定有效用户行，以串行化同一用户的地址写入的返回值，准备当前场景所需前提。
        when(repository.lockActiveUser(7)).thenReturn(true);
        // 设定模拟依赖对同时限定所属用户和地址 ID，并锁定未删除地址的返回值，准备当前场景所需前提。
        when(repository.lockActiveByOwner(7, 11)).thenReturn(Optional.of(existing));
        // 设定模拟依赖对thenReturn的返回值，准备当前场景所需前提。
        when(protector.protect(any(), any())).thenReturn(new byte[] {5});
        // 设定模拟依赖对thenReturn的返回值，准备当前场景所需前提。
        when(hasher.hash(any())).thenReturn(new byte[] {6});
        // 设定模拟依赖对thenReturn的返回值，准备当前场景所需前提。
        when(protector.reveal(eq(SensitiveTextPurpose.ADDRESS_RECEIVER), any())).thenReturn("李四");
        // 设定模拟依赖对thenReturn的返回值，准备当前场景所需前提。
        when(protector.reveal(eq(SensitiveTextPurpose.ADDRESS_PHONE), any())).thenReturn("13900139000");
        // 设定模拟依赖对thenReturn的返回值，准备当前场景所需前提。
        when(protector.reveal(eq(SensitiveTextPurpose.ADDRESS_DETAIL), any())).thenReturn("世纪大道100号");
    }

    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(ids, hasher);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).update(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any(), nullable(String.class));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).lockActiveUser(anyLong());
    }

    // 验证伪造的角色或权限声明不能替代当前数据库授权。
    @Test void forgedCustomerRoleCannotReplaceFreshDatabaseGrant() {
        // 设定模拟依赖对从实时角色权限关系核实用户能否管理自己的地址的返回值，准备当前场景所需前提。
        when(repository.canAccessOwnAddresses(7)).thenReturn(false);
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).update(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any(), nullable(String.class));
    }

    // 验证传入操作者与当前认证身份不一致时立即拒绝。
    @Test void actorMismatchIsDeniedBeforeWrite() {
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(new UpdateUserAddressCommand(
                // 传入8、11、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                8, 11, "李四", "13900139000", "310000", "310100", "310115", "世纪大道100号", "公司")),
                // 传入权限不足错误，对应上方调用或结果构造中的参数。
                ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).lockActiveUser(anyLong());
    }

    // 验证当前权限持续有效时，按实际资源状态返回成功或资源不存在。
    @Test void stillGrantedUpdateSucceeds() {
        // 断言实际值等于预期 11，核对当前场景的业务结果。
        assertThat(service.update(command).id()).isEqualTo(11);
        // 核对依赖的调用次数，验证前置授权与返回前复核等流程均已执行。
        verify(repository, times(2)).canAccessOwnAddresses(7);
        // 验证更新UserAddressUpdate记录已按预期执行。
        verify(repository).update(eq(7L), eq(11L), any(), any(), any(), eq("310000"), eq("310100"),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                eq("310115"), any(), eq("公司"));
    }

    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void updateThenCurrentGrantRevocationIsDenied() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.canAccessOwnAddresses(7)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对UserAddressUpdate依赖交互的返回值，准备当前场景所需前提。
        doAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回空值。
            return null;
        // 传入目标 Java 类型，供数据库列转换、反射检查或模拟依赖匹配使用。
        }).when(repository).update(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any(), nullable(String.class));
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        // 验证更新UserAddressUpdate记录已按预期执行。
        verify(repository).update(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any(), nullable(String.class));
    }

    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    @Test void updateThenIdentityChangeIsDenied() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                // 传入记录 ID中的get、Set经 of 处理得到的业务值、空的不可变集合，按上方方法或记录构造器的参数顺序绑定。
                id.get(), Set.of("CUSTOMER"), Set.of())));
        // 设定模拟依赖对从实时角色权限关系核实用户能否管理自己的地址的返回值，准备当前场景所需前提。
        when(repository.canAccessOwnAddresses(anyLong())).thenReturn(true);
        // 设定模拟依赖对UserAddressUpdate依赖交互的返回值，准备当前场景所需前提。
        doAnswer(i -> {
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 返回空值。
            return null;
        // 传入目标 Java 类型，供数据库列转换、反射检查或模拟依赖匹配使用。
        }).when(repository).update(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any(), nullable(String.class));
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
    }

    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void missingUserThenRevocationIsDeniedNotNotFound() {
        // 设定模拟依赖对锁定有效用户行，以串行化同一用户的地址写入的返回值，准备当前场景所需前提。
        when(repository.lockActiveUser(7)).thenReturn(false);
        // 设定模拟依赖对从实时角色权限关系核实用户能否管理自己的地址的返回值，准备当前场景所需前提。
        when(repository.canAccessOwnAddresses(7)).thenReturn(true, false);
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).update(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any(), nullable(String.class));
    }

    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void missingAddressThenRevocationIsDeniedNotNotFound() {
        // 设定模拟依赖对同时限定所属用户和地址 ID，并锁定未删除地址的返回值，准备当前场景所需前提。
        when(repository.lockActiveByOwner(7, 11)).thenReturn(Optional.empty());
        // 设定模拟依赖对从实时角色权限关系核实用户能否管理自己的地址的返回值，准备当前场景所需前提。
        when(repository.canAccessOwnAddresses(7)).thenReturn(true, false);
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).update(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any(), nullable(String.class));
    }

    // 验证当前权限持续有效时，按实际资源状态返回成功或资源不存在。
    @Test void missingAddressWhenStillAuthorizedIsNotFound() {
        // 设定模拟依赖对同时限定所属用户和地址 ID，并锁定未删除地址的返回值，准备当前场景所需前提。
        when(repository.lockActiveByOwner(7, 11)).thenReturn(Optional.empty());
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).update(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any(), nullable(String.class));
    }

    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(repository.canAccessOwnAddresses(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).update(anyLong(), anyLong(), any(), any(), any(), any(), any(), any(), any(), nullable(String.class));
    }

    // 执行被测操作并核对 API 异常类型与业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 断言实际值等于预期 code)，核对当前场景的业务结果。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
