// 声明UserProfileUpdate所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 anyString：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyString;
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

// 引入 UpdateUserProfileCommand：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UpdateUserProfileCommand;
// 引入 UserProfileService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UserProfileService;
// 引入 MobileProtector：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.MobileProtector;
// 引入 UserProfileRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserProfileRepository;
// 引入 StoredUserProfile：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserProfileRepository.StoredUserProfile;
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

// 覆盖UserProfileUpdate的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class UserProfileUpdateAuthorityServiceTests {
    // 创建用户个人资料数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final UserProfileRepository repository = mock(UserProfileRepository.class);
    // 创建被测加解密组件的模拟对象，用于隔离依赖并控制测试输入。
    final MobileProtector protector = mock(MobileProtector.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 取得用户个人资料对象，保存为用户个人资料应用服务供后续使用。
    final UserProfileService service = new UserProfileService(repository, protector, principals);
    // 取得StoredUserProfile对象，保存为仓储用户资料供后续使用。
    final StoredUserProfile current = new StoredUserProfile(7, "customer", null, "张三", "ACTIVE", 1);
    // 取得StoredUserProfile对象，保存为updated供后续使用。
    final StoredUserProfile updated = new StoredUserProfile(7, "customer", null, "李四", "ACTIVE", 2);
    // 取得用户个人资料对象，保存为应用层操作命令供后续使用。
    final UpdateUserProfileCommand command = new UpdateUserProfileCommand(7, "李四", 1);

    // 准备UserProfileUpdate测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    @BeforeEach void actor() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 传入7、Set经 of 处理得到的业务值、空的不可变集合，按上方方法或记录构造器的参数顺序绑定。
                7, Set.of("CUSTOMER"), Set.of())));
        // 设定模拟依赖对从实时角色权限关系核实用户能否访问自己的资料的返回值，准备当前场景所需前提。
        when(repository.canAccessOwnProfile(7)).thenReturn(true);
        // 设定模拟依赖对按 ID 查询仍有效的用户资料的返回值，准备当前场景所需前提。
        when(repository.findActiveById(7)).thenReturn(Optional.of(current), Optional.of(updated));
        // 设定模拟依赖对按用户 ID 和预期版本更新昵称，并递增资料版本的返回值，准备当前场景所需前提。
        when(repository.updateNickname(7, "李四", 1)).thenReturn(true);
    }

    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(protector);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).findActiveById(anyLong());
    }

    // 验证伪造的角色或权限声明不能替代当前数据库授权。
    @Test void forgedCustomerRoleCannotReplaceFreshDatabaseGrant() {
        // 设定模拟依赖对从实时角色权限关系核实用户能否访问自己的资料的返回值，准备当前场景所需前提。
        when(repository.canAccessOwnProfile(7)).thenReturn(false);
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
    }

    // 验证传入操作者与当前认证身份不一致时立即拒绝。
    @Test void actorMismatchIsDeniedBeforeWrite() {
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(new UpdateUserProfileCommand(8, "李四", 1)), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).findActiveById(anyLong());
    }

    // 验证当前权限持续有效时，按实际资源状态返回成功或资源不存在。
    @Test void stillGrantedUpdateSucceeds() {
        // 断言实际值等于预期 "李四"，核对当前场景的业务结果。
        assertThat(service.update(command).nickname()).isEqualTo("李四");
        // 核对依赖的调用次数，验证前置授权与返回前复核等流程均已执行。
        verify(repository, times(2)).canAccessOwnProfile(7);
        // 验证按用户 ID 和预期版本更新昵称，并递增资料版本已按预期执行。
        verify(repository).updateNickname(7L, "李四", 1L);
    }

    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void updateThenCurrentGrantRevocationIsDenied() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.canAccessOwnProfile(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.updateNickname(7, "李四", 1)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回当前格式、状态、成员或数量检查的布尔判定。
            return true;
        });
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        // 验证按用户 ID 和预期版本更新昵称，并递增资料版本已按预期执行。
        verify(repository).updateNickname(7L, "李四", 1L);
    }

    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    @Test void updateThenIdentityChangeIsDenied() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                // 传入记录 ID中的get、Set经 of 处理得到的业务值、空的不可变集合，按上方方法或记录构造器的参数顺序绑定。
                id.get(), Set.of("CUSTOMER"), Set.of())));
        // 设定模拟依赖对从实时角色权限关系核实用户能否访问自己的资料的返回值，准备当前场景所需前提。
        when(repository.canAccessOwnProfile(anyLong())).thenReturn(true);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.updateNickname(7, "李四", 1)).thenAnswer(i -> {
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 返回当前格式、状态、成员或数量检查的布尔判定。
            return true;
        });
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
    }

    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void missingProfileThenRevocationIsDeniedNotNotFound() {
        // 设定模拟依赖对按 ID 查询仍有效的用户资料的返回值，准备当前场景所需前提。
        when(repository.findActiveById(7)).thenReturn(Optional.empty());
        // 设定模拟依赖对从实时角色权限关系核实用户能否访问自己的资料的返回值，准备当前场景所需前提。
        when(repository.canAccessOwnProfile(7)).thenReturn(true, false);
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
    }

    // 验证当前权限持续有效时，按实际资源状态返回成功或资源不存在。
    @Test void missingProfileWhenStillAuthorizedIsNotFound() {
        // 设定模拟依赖对按 ID 查询仍有效的用户资料的返回值，准备当前场景所需前提。
        when(repository.findActiveById(7)).thenReturn(Optional.empty());
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
    }

    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void staleVersionThenRevocationIsDeniedNotConflict() {
        // 设定模拟依赖对按 ID 查询仍有效的用户资料的返回值，准备当前场景所需前提。
        when(repository.findActiveById(7)).thenReturn(Optional.of(
                // 传入StoredUserProfile对象，对应上方调用或结果构造中的参数。
                new StoredUserProfile(7, "customer", null, "张三", "ACTIVE", 2)));
        // 设定模拟依赖对从实时角色权限关系核实用户能否访问自己的资料的返回值，准备当前场景所需前提。
        when(repository.canAccessOwnProfile(7)).thenReturn(true, false);
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
    }

    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(repository.canAccessOwnProfile(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.update(command), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).updateNickname(anyLong(), anyString(), anyLong());
    }

    // 执行被测操作并核对 API 异常类型与业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 断言实际值等于预期 code)，核对当前场景的业务结果。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
