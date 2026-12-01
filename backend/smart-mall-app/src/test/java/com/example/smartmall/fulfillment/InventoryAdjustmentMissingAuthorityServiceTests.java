// 本文件属于履约模块的测试或模块根包。
package com.example.smartmall.fulfillment;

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
// 使用 verify 配置或验证测试依赖替身。
import static org.mockito.Mockito.verify;
// 使用 verifyNoInteractions 配置或验证测试依赖替身。
import static org.mockito.Mockito.verifyNoInteractions;
// 使用 when 配置或验证测试依赖替身。
import static org.mockito.Mockito.when;

// 引入 AdjustInventoryCommand，用于封装库存调整的编号数量版本原因与幂等键。
import com.example.smartmall.fulfillment.application.AdjustInventoryCommand;
// 引入 InventoryAdjustmentService，用于按仓库范围与乐观版本调整现存库存，记录审计流水并校验幂等重放。
import com.example.smartmall.fulfillment.application.InventoryAdjustmentService;
// 引入 InventoryManagementAuthorization，用于从当前登录主体和数据库取得库存管理权限与仓库范围，并提供最终复验。
import com.example.smartmall.fulfillment.application.InventoryManagementAuthorization;
// 引入 FulfillmentIdGenerator，用于为履约持久化记录提供全局编号的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
// 引入 InventoryAdjustmentRepository，用于定义授权库存锁定、现存量版本更新及幂等调整流水读写的数据访问契约。
import com.example.smartmall.fulfillment.domain.InventoryAdjustmentRepository;
// 引入 InventoryManagementAccess，用于从数据库读取当前库存管理授权与仓库范围的端口。
import com.example.smartmall.fulfillment.domain.InventoryManagementAccess;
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
// 引入 TraceIdGenerator，用于生成符合链路追踪格式的编号。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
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
// 使用 ArgumentCaptor 配置或验证测试依赖替身。
import org.mockito.ArgumentCaptor;
// 引入 PlatformTransactionManager，用于测试事务管理器，用提交与回滚回调核验事务行为。
import org.springframework.transaction.PlatformTransactionManager;
// 使用 TransactionDefinition 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionDefinition;
// 使用 SimpleTransactionStatus 声明或控制数据库事务边界。
import org.springframework.transaction.support.SimpleTransactionStatus;

// 验证 InventoryAdjustmentMissingAuthorityService 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class InventoryAdjustmentMissingAuthorityServiceTests {
    // 创建SCOPE：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
    static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(7, true);
    // 声明COMMAND，具体对象由下方构造表达式创建。
    static final AdjustInventoryCommand COMMAND =
            // 在此参数位置构造封装库存调整的编号数量版本原因与幂等键。
            new AdjustInventoryCommand("15", 1, 1, "Synthetic count", "adj-missing");
    // 为从数据库读取当前权限的访问接口创建 Mockito 替身，隔离真实依赖并可核验调用。
    final InventoryManagementAccess access = mock(InventoryManagementAccess.class);
    // 为当前登录主体提供器创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 为本模块持久化访问接口创建 Mockito 替身，隔离真实依赖并可核验调用。
    final InventoryAdjustmentRepository repository = mock(InventoryAdjustmentRepository.class);
    // 为事务管理器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    // 创建当前被测业务服务：按仓库范围与乐观版本调整现存库存，记录审计流水并校验幂等重放。
    final InventoryAdjustmentService service = new InventoryAdjustmentService(repository,
            // 按调用顺序传入供隔离测试使用的依赖替身、供隔离测试使用的依赖替身。
            mock(FulfillmentIdGenerator.class), mock(TraceIdGenerator.class),
            // 在此参数位置构造从当前登录主体和数据库取得库存管理权限与仓库范围，并提供最终复验。
            new InventoryManagementAuthorization(access, principals), new ObjectMapper(), transactions);

    // 验证tx。
    @BeforeEach void tx() {
        // 让事务管理器返回可观察的测试事务状态，业务服务仍通过原有事务模板执行。
        when(transactions.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
    }

    // 为当前测试准备登录主体、数据库权限和基础业务返回值。
    void actor() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造当前测试声明的值或参数组合所得结果。
        when(access.findCurrentScope(7)).thenReturn(Optional.of(SCOPE));
    }

    // 执行传入操作并断言抛出的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 进一步断言异常或结果中的业务属性。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    // 验证库存调整使用短时读已提交写事务。
    @Test void adjustUsesShortReadCommittedWriteTransaction() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        expect(() -> service.adjust(COMMAND), ErrorCode.UNAUTHORIZED);
        // 准备事务定义捕获器：指定业务对象类型的参数捕获器。
        var definition = ArgumentCaptor.forClass(TransactionDefinition.class);
        // 核验“取得本次事务定义对应的事务状态”发生预期次数，确认该分支的实际副作用。
        verify(transactions).getTransaction(definition.capture());
        // 断言由事务定义捕获器组成的当前调用数据符合本场景期望。
        assertThat(definition.getValue().getPropagationBehavior())
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        // 断言由事务定义捕获器组成的当前调用数据符合本场景期望。
        assertThat(definition.getValue().getIsolationLevel())
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo(TransactionDefinition.ISOLATION_READ_COMMITTED);
        // 断言由事务定义捕获器组成的当前调用数据符合本场景期望。
        assertThat(definition.getValue().getTimeout()).isEqualTo(5);
    }

    // 验证没有登录主体时返回未认证错误且不查询幂等记录。
    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        expect(() -> service.adjust(COMMAND), ErrorCode.UNAUTHORIZED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository);
    }

    // 验证伪造权限不能替代数据库当前授权。
    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        // 在当前参数位置传入为当前测试准备登录主体、数据库权限和基础业务返回值所得结果。
        actor();
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
        when(access.findCurrentScope(7)).thenReturn(Optional.empty());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository);
    }

    // 验证非法编号在鉴权前被拒绝。
    @Test void invalidIdIsRejectedBeforeAuthorize() {
        // 运行本场景并断言返回约定的业务错误。
        expect(() -> service.adjust(new AdjustInventoryCommand("not-an-id", 1, 1, "Synthetic count", "adj-missing")),
                // 在当前参数位置传入参数格式或边界校验失败。
                ErrorCode.VALIDATION_FAILED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(principals, access, repository);
    }

    // 验证库存不存在但权限有效时返回未找到。
    @Test void missingInventoryStillGrantedIsNotFound() {
        // 在当前参数位置传入为当前测试准备登录主体、数据库权限和基础业务返回值所得结果。
        actor();
        // 设置测试替身：在当前授权仓库范围内锁定库存余额，返回构造没有商品条目的购物车快照所得结果。
        when(repository.lockAccessibleInventory(SCOPE, 15)).thenReturn(Optional.empty());
        // 运行本场景并断言RESOURCE_NOT_FOUND 业务错误码。
        expect(() -> service.adjust(COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        // 核验“按预期版本调整现存量并保证调整后能覆盖预占量”从未发生，确认该分支的实际副作用。
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
    }

    // 验证库存不存在后权限撤销时优先返回拒绝访问。
    @Test void missingInventoryThenCurrentGrantRevocationIsDeniedNotFound() {
        // 在当前参数位置传入为当前测试准备登录主体、数据库权限和基础业务返回值所得结果。
        actor();
        // 创建依赖调用后是否发生状态变化的测试标记：在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
        var after = new AtomicBoolean();
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围。
        when(access.findCurrentScope(7)).thenAnswer(i -> after.get() ? Optional.empty() : Optional.of(SCOPE));
        // 设置测试替身：在当前授权仓库范围内锁定库存余额。
        when(repository.lockAccessibleInventory(SCOPE, 15)).thenAnswer(i -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            after.set(true);
            // 没有找到符合条件的业务记录，返回空的 Optional 让上层决定缺省值或资源错误。
            return Optional.empty();
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        // 核验“按预期版本调整现存量并保证调整后能覆盖预占量”从未发生，确认该分支的实际副作用。
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
    }

    // 验证库存不存在后身份变化时优先拒绝访问。
    @Test void missingInventoryThenIdentityChangeIsDeniedNotFound() {
        // 创建记录编号：在测试回调之间共享可见的用户编号，模拟处理中切换身份。
        var id = new AtomicLong(7);
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入测试任务结果或当前键对应的业务值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围。
        when(access.findCurrentScope(anyLong())).thenAnswer(i -> Optional.of(
                // 在此参数位置构造表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
                new WarehouseAccessScope(i.getArgument(0), true)));
        // 设置测试替身：在当前授权仓库范围内锁定库存余额。
        when(repository.lockAccessibleInventory(any(), org.mockito.ArgumentMatchers.eq(15L))).thenAnswer(i -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            id.set(8);
            // 没有找到符合条件的业务记录，返回空的 Optional 让上层决定缺省值或资源错误。
            return Optional.empty();
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        // 核验“按预期版本调整现存量并保证调整后能覆盖预占量”从未发生，确认该分支的实际副作用。
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
    }

    // 验证未填幂等键时在鉴权前拒绝。
    @Test void missingIdempotencyKeyIsRejectedBeforeAuthorize() {
        // 运行本场景并断言返回约定的业务错误。
        expect(() -> service.adjust(new AdjustInventoryCommand("15", 1, 1, "Synthetic count", null)),
                // 在当前参数位置传入参数格式或边界校验失败。
                ErrorCode.VALIDATION_FAILED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(principals, access, repository);
    }
}
