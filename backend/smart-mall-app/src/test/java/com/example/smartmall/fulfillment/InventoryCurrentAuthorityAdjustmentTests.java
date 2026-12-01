// 本文件属于履约模块的测试或模块根包。
package com.example.smartmall.fulfillment;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 使用 * 配置或验证测试依赖替身。
import static org.mockito.Mockito.*;

// 引入 *，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.application.*;
// 引入 *，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.*;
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
// 使用 BeforeEach 声明测试及其执行准备。
import org.junit.jupiter.api.BeforeEach;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 使用 ArgumentCaptor 配置或验证测试依赖替身。
import org.mockito.ArgumentCaptor;
// 引入 DataAccessResourceFailureException，用于数据库资源访问失败异常，验证依赖故障处理。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入 DuplicateKeyException，用于数据库唯一键冲突异常，模拟并发写入或重复扣减。
import org.springframework.dao.DuplicateKeyException;
// 引入 PlatformTransactionManager，用于测试事务管理器，用提交与回滚回调核验事务行为。
import org.springframework.transaction.PlatformTransactionManager;
// 使用 TransactionDefinition 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionDefinition;
// 使用 SimpleTransactionStatus 声明或控制数据库事务边界。
import org.springframework.transaction.support.SimpleTransactionStatus;

// 验证 InventoryCurrentAuthorityAdjustment 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class InventoryCurrentAuthorityAdjustmentTests {
    // 创建SCOPE：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
    private static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(956001, false);
    // 声明COMMAND，具体对象由下方构造表达式创建。
    private static final AdjustInventoryCommand COMMAND =
            // 在此参数位置构造封装库存调整的编号数量版本原因与幂等键。
            new AdjustInventoryCommand("15", 2, 4, "Cycle count", "956001-adjust");
    // 保存mock(InventoryManagementAccess.class)依赖或数据，供本类方法复用。
    private final InventoryManagementAccess access = mock(InventoryManagementAccess.class);
    // 保存mock(CurrentPrincipalProvider.class)依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 保存mock(InventoryAdjustmentRepository.class)依赖或数据，供本类方法复用。
    private final InventoryAdjustmentRepository repository = mock(InventoryAdjustmentRepository.class);
    // 保存mock(PlatformTransactionManager.class)依赖或数据，供本类方法复用。
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    // 保存mock(FulfillmentIdGenerator.class)依赖或数据，供本类方法复用。
    private final FulfillmentIdGenerator ids = mock(FulfillmentIdGenerator.class);
    // 保存mock(TraceIdGenerator.class)依赖或数据，供本类方法复用。
    private final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    // 创建当前被测业务服务：按仓库范围与乐观版本调整现存库存，记录审计流水并校验幂等重放。
    private final InventoryAdjustmentService service = new InventoryAdjustmentService(repository,
            // 按调用顺序传入业务编号生成器替身、链路号生成器替身、从当前登录主体和数据库取得库存管理权限与仓库范围，并提供最终复验。
            ids, traces, new InventoryManagementAuthorization(access, principals),
            // 在此参数位置构造将快照事件或测试载荷转换为 JSON 的工具。
            new ObjectMapper(), transactions);

    // 在每个测试前重新准备身份依赖或数据库样本。
    @BeforeEach
    // 准备入口授权与最终复验均通过的仓库范围。
    void admit() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入956001 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                956001, Set.of("PLATFORM_ADMIN"), Set.of("inventory:manage"))));
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造当前测试声明的值或参数组合所得结果。
        when(access.findCurrentScope(956001)).thenReturn(Optional.of(SCOPE));
        // 让事务管理器返回可观察的测试事务状态，业务服务仍通过原有事务模板执行。
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        // 为上方业务依赖配置下行给出的固定样本返回值。
        when(repository.lockAccessibleInventory(SCOPE, 15)).thenReturn(
                // 构造当前测试声明的值或参数组合。
                Optional.of(new LockedInventoryBalance(15, 11, 12, 20, 3, 4)));
        // 设置测试替身：查询该幂等键对应的历史处理记录，返回构造没有商品条目的购物车快照所得结果。
        when(repository.findByIdempotencyKey(COMMAND.idempotencyKey())).thenReturn(Optional.empty());
        // 设置测试替身：按预期版本调整现存量并保证调整后能覆盖预占量，返回真。
        when(repository.updateOnHand(15, 4, 2)).thenReturn(true);
        // 按调用顺序提供固定业务编号，便于核对本次写入的订单库存和事件关系。
        when(ids.nextId()).thenReturn(956002L);
        // 提供固定链路追踪编号，使各审计记录可在测试中关联和断言。
        when(traces.next()).thenReturn("01J00000000000000000000001");
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存调整采用数据库范围及短时读已提交事务。
    void adjustmentUsesDatabaseScopeAndShortReadCommittedTransaction() {
        // 准备本次处理结果：校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放所得结果。
        var result = service.adjust(COMMAND);
        // 断言本次处理结果中的调整后现存量符合本场景期望。
        assertThat(result.adjustment().afterOnHand()).isEqualTo(22);
        // 断言本次处理结果中的操作账号编号符合本场景期望。
        assertThat(result.adjustment().actorUserId()).isEqualTo(956001);
        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(result.replayed()).isFalse();
        // 准备事务定义捕获器：指定业务对象类型的参数捕获器。
        var definition = ArgumentCaptor.forClass(TransactionDefinition.class);
        // 核验“取得本次事务定义对应的事务状态”发生预期次数，确认该分支的实际副作用。
        verify(transactions).getTransaction(definition.capture());
        // 断言由事务定义捕获器组成的当前调用数据符合本场景期望。
        assertThat(definition.getValue().getIsolationLevel())
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo(TransactionDefinition.ISOLATION_READ_COMMITTED);
        // 断言由事务定义捕获器组成的当前调用数据符合本场景期望。
        assertThat(definition.getValue().getTimeout()).isEqualTo(5);
        // 核验“在当前授权仓库范围内锁定库存余额”发生预期次数，确认该分支的实际副作用。
        verify(repository, times(2)).lockAccessibleInventory(SCOPE, 15);
        // 核验“依据有效账号角色与权限计算当前仓库访问范围”发生预期次数，确认该分支的实际副作用。
        verify(access, times(2)).findCurrentScope(956001);
        // 核验“commit”发生预期次数，确认该分支的实际副作用。
        verify(transactions).commit(any());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证撤权账号即使缓存管理员身份仍在也不能操作库存。
    void revokedActorCannotTouchInventoryDespiteCachedAdministrator() {
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
        when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository);
        // 核验“rollback”发生预期次数，确认该分支的实际副作用。
        verify(transactions).rollback(any());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证不能调整未授权仓库的库存。
    void unauthorizedWarehouseCannotBeAdjusted() {
        // 设置测试替身：在当前授权仓库范围内锁定库存余额，返回构造没有商品条目的购物车快照所得结果。
        when(repository.lockAccessibleInventory(SCOPE, 15)).thenReturn(Optional.empty());
        // 运行本场景并断言RESOURCE_NOT_FOUND 业务错误码。
        assertCode(() -> service.adjust(COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        // 核验“按预期版本调整现存量并保证调整后能覆盖预占量”从未发生，确认该分支的实际副作用。
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证写流水后撤权使事务回滚。
    void revocationAfterLedgerWriteRollsBackTransaction() {
        // 通过测试回调在指定依赖调用发生时改变授权身份或计数，模拟业务处理中发生变化。
        doAnswer(invocation -> {
            // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
            when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        // 设置测试依赖的返回结果或抛错行为。
        }).when(repository).insertAdjustment(any());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        // 核验“按预期版本调整现存量并保证调整后能覆盖预占量”发生预期次数，确认该分支的实际副作用。
        verify(repository).updateOnHand(15, 4, 2);
        // 核验“rollback”发生预期次数，确认该分支的实际副作用。
        verify(transactions).rollback(any());
        // 核验“commit”从未发生，确认该分支的实际副作用。
        verify(transactions, never()).commit(any());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证写入后仓库分配撤销使事务回滚。
    void warehouseRevocationAfterWriteRollsBackTransaction() {
        // 为上方业务依赖配置下行给出的固定样本返回值。
        when(repository.lockAccessibleInventory(SCOPE, 15)).thenReturn(
                // 按调用顺序传入构造当前测试声明的值或参数组合所得结果、构造没有商品条目的购物车快照所得结果。
                Optional.of(new LockedInventoryBalance(15, 11, 12, 20, 3, 4)), Optional.empty());
        // 运行本场景并断言RESOURCE_NOT_FOUND 业务错误码。
        assertCode(() -> service.adjust(COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        // 核验“rollback”发生预期次数，确认该分支的实际副作用。
        verify(transactions).rollback(any());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证幂等重放仍需实时权限和仓库检查。
    void replayRequiresFreshWarehouseAndAuthorityChecks() {
        // 准备第一个请求返回的结果：校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放所得结果。
        InventoryAdjustment first = service.adjust(COMMAND).adjustment();
        // 清空测试替身先前的调用记录以便核验当前场景。
        clearInvocations(repository, access, transactions);
        // 设置测试替身：查询该幂等键对应的历史处理记录，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findByIdempotencyKey(COMMAND.idempotencyKey())).thenReturn(Optional.of(first));
        // 准备replay：校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放所得结果。
        var replay = service.adjust(COMMAND);
        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(replay.replayed()).isTrue();
        // 核验“按预期版本调整现存量并保证调整后能覆盖预占量”从未发生，确认该分支的实际副作用。
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
        // 核验“在当前授权仓库范围内锁定库存余额”发生预期次数，确认该分支的实际副作用。
        verify(repository, times(2)).lockAccessibleInventory(SCOPE, 15);
        // 核验“依据有效账号角色与权限计算当前仓库访问范围”发生预期次数，确认该分支的实际副作用。
        verify(access, times(2)).findCurrentScope(956001);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证唯一键竞争后操作者被撤权时不得重放。
    void uniqueKeyRaceCannotReplayAfterActorRevocation() {
        // 通过测试回调在指定依赖调用发生时改变授权身份或计数，模拟业务处理中发生变化。
        doAnswer(invocation -> {
            // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
            when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
            // 以“数据库唯一键冲突异常，模拟并发写入或重复扣减”终止当前流程，保留对应业务错误语义。
            throw new DuplicateKeyException("raced idempotency key");
        // 设置测试依赖的返回结果或抛错行为。
        }).when(repository).insertAdjustment(any());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.adjust(COMMAND), ErrorCode.ACCESS_DENIED);
        // 核验“查询该幂等键对应的历史处理记录”发生预期次数，确认该分支的实际副作用。
        verify(repository, times(1)).findByIdempotencyKey(COMMAND.idempotencyKey());
        // 核验“rollback”发生预期次数，确认该分支的实际副作用。
        verify(transactions, times(2)).rollback(any());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证流水写入失败返回不可用且不提交事务。
    void ledgerFailureIsUnavailableAndDoesNotCommit() {
        // 让指定依赖在调用时抛出异常，验证业务错误转换和事务回滚。
        doThrow(new DataAccessResourceFailureException("driver details"))
                // 把前面声明的回调或异常绑定到此依赖方法。
                .when(repository).insertAdjustment(any());
        // 运行本场景并断言DEPENDENCY_UNAVAILABLE 业务错误码。
        assertCode(() -> service.adjust(COMMAND), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核验“rollback”发生预期次数，确认该分支的实际副作用。
        verify(transactions).rollback(any());
        // 核验“commit”从未发生，确认该分支的实际副作用。
        verify(transactions, never()).commit(any());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证现存量不得低于预占量，避免可用库存为负。
    void reservedStockFloorStillRejectsNegativeAvailability() {
        // 运行本场景并断言返回约定的业务错误。
        assertCode(() -> service.adjust(new AdjustInventoryCommand("15", -18, 4,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Damaged", "956001-floor")), ErrorCode.BUSINESS_RULE_VIOLATION);
        // 核验“按预期版本调整现存量并保证调整后能覆盖预占量”从未发生，确认该分支的实际副作用。
        verify(repository, never()).updateOnHand(anyLong(), anyInt(), anyInt());
    }

    // 断言指定调用返回预期业务异常及错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                // 断言当前业务值符合场景预期。
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
