// 声明角色替换中的身份与缺失资源检查所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 any：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 mock：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.mock;
// 引入 never：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.never;
// 引入 verify：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verify;
// 引入 verifyNoInteractions：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 ReplaceUserRolesCommand：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.ReplaceUserRolesCommand;
// 引入 RbacService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.RbacService;
// 引入 UserRoleAdministrationService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UserRoleAdministrationService;
// 引入 UserRoleAdministrationRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository;
// 引入 ManagedUser：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.ManagedUser;
// 引入 RoleDefinition：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserRoleAdministrationRepository.RoleDefinition;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Clock：处理业务时间、时区及有效期。
import java.time.Clock;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 ZoneOffset：处理业务时间、时区及有效期。
import java.time.ZoneOffset;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 OptionalLong：使用集合、可选值、编码及文本工具。
import java.util.OptionalLong;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 AtomicBoolean：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicLong;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 Isolation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 覆盖角色替换中的身份与缺失资源检查的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class UserRoleReplaceMissingAuthorityServiceTests {
    // 约定 COMMAND：角色替换中的身份与缺失资源检查使用的固定参数，集中约束 COMMAND 的取值。
    static final ReplaceUserRolesCommand COMMAND = new ReplaceUserRolesCommand(
            // 传入19、Set经 of 处理得到的业务值、7、Set经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
            19, Set.of("CUSTOMER_SERVICE"), 7, Set.of("PLATFORM_ADMIN"));
    // 创建用户角色管理数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final UserRoleAdministrationRepository repository = mock(UserRoleAdministrationRepository.class);
    // 创建角色权限服务的模拟对象，用于隔离依赖并控制测试输入。
    final RbacService rbac = mock(RbacService.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 取得用户角色管理对象，保存为用户角色管理应用服务供后续使用。
    final UserRoleAdministrationService service = new UserRoleAdministrationService(
            // 传入用户角色管理数据仓储、角色权限服务、当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
            repository, rbac, mock(TraceIdGenerator.class),
            // 传入按当前业务参数计算或拼接得到的值、当前请求身份提供器，按上方方法或记录构造器的参数顺序绑定。
            Clock.fixed(Instant.parse("2026-11-02T02:00:00Z"), ZoneOffset.UTC), principals);

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 replaceRolesUsesShortReadCommittedWriteTransaction：核对事务传播及隔离属性。
    void replaceRolesUsesShortReadCommittedWriteTransaction() throws Exception {
        // 取得当前表达式确定的业务值，保存为transaction供后续使用。
        var transaction = UserRoleAdministrationService.class
                // 通过反射定位接口或服务方法，核对权限与事务元数据。
                .getMethod("replaceRoles", ReplaceUserRolesCommand.class)
                // 读取方法上的框架注解，核对权限或事务配置。
                .getAnnotation(Transactional.class);

        // 断言所需结果或字段已生成。
        assertThat(transaction).isNotNull();
        // 断言当前业务条件不成立。
        assertThat(transaction.readOnly()).isFalse();
        // 断言实际值等于预期 Propagation.REQUIRES_NEW，核对当前场景的业务结果。
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        // 断言实际值等于预期 Isolation.READ_COMMITTED，核对当前场景的业务结果。
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // 断言实际值等于预期 10，核对当前场景的业务结果。
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    // 准备角色替换中的身份与缺失资源检查测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    void actor() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 传入7、Set经 of 处理得到的业务值、Set经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                7, Set.of("PLATFORM_ADMIN"), Set.of("rbac:manage"))));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(true);
        // 设定模拟依赖对加锁读取platformAdminRole的返回值，准备当前场景所需前提。
        when(repository.lockPlatformAdminRole()).thenReturn(OptionalLong.of(5));
    }

    // 执行被测操作并核对 API 异常类型与业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 断言实际值等于预期 code)，核对当前场景的业务结果。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.replaceRoles(COMMAND), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).lockUser(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(rbac);
    }

    // 验证伪造的角色或权限声明不能替代当前数据库授权。
    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        // 构造或设置当前测试身份。
        actor();
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.replaceRoles(COMMAND), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).lockUser(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(rbac);
    }

    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void emptyRoleCodesAreRejectedBeforeAuthorize() {
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.replaceRoles(new ReplaceUserRolesCommand(
                // 传入19、空的不可变集合、7、Set经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                19, Set.of(), 7, Set.of("PLATFORM_ADMIN"))), ErrorCode.VALIDATION_FAILED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(principals, repository, rbac);
    }

    // 验证当前权限持续有效时，按实际资源状态返回成功或资源不存在。
    @Test void missingUserStillGrantedIsNotFound() {
        // 构造或设置当前测试身份。
        actor();
        // 设定模拟依赖对加锁读取用户数据的返回值，准备当前场景所需前提。
        when(repository.lockUser(19)).thenReturn(Optional.empty());
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.replaceRoles(COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).replaceRoles(anyLong(), any(), anyLong(), any());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(rbac);
    }

    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void missingUserThenCurrentGrantRevocationIsDeniedNotFound() {
        // 构造或设置当前测试身份。
        actor();
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.lockUser(19)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 将查询命中或缺失转换为显式可选结果返回。
            return Optional.empty();
        });
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.replaceRoles(COMMAND), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).replaceRoles(anyLong(), any(), anyLong(), any());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(rbac);
    }

    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    @Test void missingUserThenIdentityChangeIsDeniedNotFound() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                // 传入记录 ID中的get、Set经 of 处理得到的业务值、Set经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("rbac:manage"))));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 设定模拟依赖对加锁读取platformAdminRole的返回值，准备当前场景所需前提。
        when(repository.lockPlatformAdminRole()).thenReturn(OptionalLong.of(5));
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.lockUser(19)).thenAnswer(i -> {
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 将查询命中或缺失转换为显式可选结果返回。
            return Optional.empty();
        });
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.replaceRoles(COMMAND), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).replaceRoles(anyLong(), any(), anyLong(), any());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(rbac);
    }

    // 验证传入操作者与当前认证身份不一致时立即拒绝。
    @Test void actorMismatchIsDeniedBeforeLookup() {
        // 构造或设置当前测试身份。
        actor();
        // 执行被测操作并核对 API 异常类型与业务错误码。
        expect(() -> service.replaceRoles(new ReplaceUserRolesCommand(
                // 传入19、Set经 of 处理得到的业务值、8、Set经 of 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                19, Set.of("CUSTOMER_SERVICE"), 8, Set.of("PLATFORM_ADMIN"))), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).lockUser(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(rbac);
    }

    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    @Test void successfulReplaceRechecksThenInvalidates() {
        // 构造或设置当前测试身份。
        actor();
        // 设定模拟依赖对加锁读取用户数据的返回值，准备当前场景所需前提。
        when(repository.lockUser(19)).thenReturn(Optional.of(new ManagedUser(19, "ACTIVE")));
        // 设定模拟依赖对查询有效角色编码到 ID 的映射的返回值，准备当前场景所需前提。
        when(repository.findActiveRoles()).thenReturn(List.of(
                // 传入RoleDefinition对象，对应上方调用或结果构造中的参数。
                new RoleDefinition(1, "CUSTOMER"),
                // 传入RoleDefinition对象，对应上方调用或结果构造中的参数。
                new RoleDefinition(2, "CUSTOMER_SERVICE"),
                // 传入RoleDefinition对象，对应上方调用或结果构造中的参数。
                new RoleDefinition(5, "PLATFORM_ADMIN")));
        // 设定模拟依赖对查询assignedRoleCodes的返回值，准备当前场景所需前提。
        when(repository.findAssignedRoleCodes(19)).thenReturn(Set.of("CUSTOMER"));
        // 取得替换角色集合的结果，保存为本次处理结果供后续使用。
        var result = service.replaceRoles(COMMAND);
        // 断言当前业务条件成立。
        assertThat(result.changed()).isTrue();
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(result.roleCodes()).containsExactly("CUSTOMER_SERVICE");
        // 验证替换角色集合已按预期执行。
        verify(repository).replaceRoles(anyLong(), any(), anyLong(), any());
        // 验证先失效权限缓存，再注册提交后回调以处理事务期间的旧值回填已按预期执行。
        verify(rbac).invalidateForCommittedChange(19);
    }
}
