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
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 Set 保存集合可选结果或处理编码。
import java.util.Set;
// 使用 BeforeEach 声明测试及其执行准备。
import org.junit.jupiter.api.BeforeEach;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException，用于数据库资源访问失败异常，验证依赖故障处理。
import org.springframework.dao.DataAccessResourceFailureException;
// 使用 Isolation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Isolation;
// 使用 Propagation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Propagation;
// 使用 Transactional 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Transactional;

// 验证 InventoryCurrentAuthorityRead 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class InventoryCurrentAuthorityReadTests {
    // 创建SCOPE：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
    private static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(956001, false);
    // 保存mock(InventoryManagementAccess.class)依赖或数据，供本类方法复用。
    private final InventoryManagementAccess access = mock(InventoryManagementAccess.class);
    // 保存mock(CurrentPrincipalProvider.class)依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 保存mock(FulfillmentReadRepository.class)依赖或数据，供本类方法复用。
    private final FulfillmentReadRepository repository = mock(FulfillmentReadRepository.class);
    // 创建当前被测业务服务：按当前仓库范围查询仓库库存余额和流水，在返回前复验授权。
    private final FulfillmentReadService service = new FulfillmentReadService(repository,
            // 在此参数位置构造从当前登录主体和数据库取得库存管理权限与仓库范围，并提供最终复验。
            new InventoryManagementAuthorization(access, principals));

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
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证仓库列表读取使用短时读已提交只读事务。
    void warehouseReadUsesShortReadCommittedReadOnlyTransaction() throws Exception {
        // 准备测试读取的方法事务注解：通过反射找到的待核验业务方法。
        var transaction = FulfillmentReadService.class.getMethod("listWarehouses")
                // 读取目标方法的事务注解，以断言其只读传播隔离级别和超时。
                .getAnnotation(Transactional.class);

        // 断言测试读取的方法事务注解符合本场景期望。
        assertThat(transaction).isNotNull();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证仓库列表使用数据库当前范围并在返回前复验。
    void warehousesUseCurrentDatabaseScopeAndRecheck() {
        // 准备数据库查询结果集合：构造当前测试声明的值或参数组合所得结果。
        var rows = List.of(new WarehouseSummary(11, "A", "Warehouse A", null, "ENABLED"));
        // 设置测试替身：按当前仓库访问范围读取仓库列表，返回数据库查询结果集合。
        when(repository.findWarehouses(SCOPE)).thenReturn(rows);
        // 断言通过实时库存管理授权列出当前可访问的仓库所得结果符合本场景期望。
        assertThat(service.listWarehouses()).isEqualTo(rows);
        // 核验“依据有效账号角色与权限计算当前仓库访问范围”发生预期次数，确认该分支的实际副作用。
        verify(access, times(2)).findCurrentScope(956001);
        // 核验“按当前仓库访问范围读取仓库列表”发生预期次数，确认该分支的实际副作用。
        verify(repository).findWarehouses(SCOPE);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存列表读取使用短时读已提交只读事务。
    void inventoryReadUsesShortReadCommittedReadOnlyTransaction() throws Exception {
        // 准备测试读取的方法事务注解：通过反射找到的待核验业务方法。
        var transaction = FulfillmentReadService.class.getMethod("listInventory", InventoryListCriteria.class)
                // 读取目标方法的事务注解，以断言其只读传播隔离级别和超时。
                .getAnnotation(Transactional.class);

        // 断言测试读取的方法事务注解符合本场景期望。
        assertThat(transaction).isNotNull();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存查询保留筛选参数与当前仓库范围。
    void inventoryPreservesFiltersAndCurrentScopedQuery() {
        // 创建请求页码：封装库存余额列表及分页总数。
        var page = new InventoryBalancePage(List.of(), 0, 2, 10);
        // 设置测试替身：按仓库范围和筛选条件分页读取库存余额，返回请求页码。
        when(repository.findInventory(eq(SCOPE), any())).thenReturn(page);
        // 断言解析库存筛选分页参数并按实时仓库范围读取余额列表所得结果符合本场景期望。
        assertThat(service.listInventory(new InventoryListCriteria("11", "12", " item ", "2", "10")))
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo(page);
        // 核验“按仓库范围和筛选条件分页读取库存余额”发生预期次数，确认该分支的实际副作用。
        verify(repository).findInventory(SCOPE, new InventorySearchQuery(11L, 12L, "item", 2, 10));
        // 核验“依据有效账号角色与权限计算当前仓库访问范围”发生预期次数，确认该分支的实际副作用。
        verify(access, times(2)).findCurrentScope(956001);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证即使缓存管理员身份仍在，当前被拒绝的账号也不能读库存。
    void deniedCurrentActorDoesNotReadInventoryEvenWithCachedAdministrator() {
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
        when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(service::listWarehouses, ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证读取中被撤权时不返回先前读取的数据。
    void revokedDuringReadReturnsNoPriorRows() {
        // 设置测试替身：按当前仓库访问范围读取仓库列表。
        when(repository.findWarehouses(SCOPE)).thenAnswer(invocation -> {
            // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
            when(access.findCurrentScope(956001)).thenReturn(Optional.empty());
            // 返回构造当前测试声明的值或参数组合所得结果。
            return List.of(new WarehouseSummary(11, "A", "Private", null, "ENABLED"));
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(service::listWarehouses, ErrorCode.ACCESS_DENIED);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存流水读取使用短时读已提交只读事务。
    void ledgerReadUsesShortReadCommittedReadOnlyTransaction() throws Exception {
        // 准备测试读取的方法事务注解：通过反射找到的待核验业务方法。
        var transaction = FulfillmentReadService.class.getMethod(
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "listInventoryLedger", String.class, InventoryLedgerCriteria.class)
                // 读取目标方法的事务注解，以断言其只读传播隔离级别和超时。
                .getAnnotation(Transactional.class);

        // 断言测试读取的方法事务注解符合本场景期望。
        assertThat(transaction).isNotNull();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证流水读取后再次核验当前仓库可见性。
    void ledgerRechecksCurrentWarehouseAfterReading() {
        // 设置测试替身：检查库存余额是否位于当前账号可读的仓库范围，返回按声明顺序提供的真、假。
        when(repository.canReadInventory(SCOPE, 15)).thenReturn(true, false);
        // 设置测试替身：按仓库范围分页读取指定库存的变更流水。
        when(repository.findInventoryLedger(SCOPE, 15, 1, 20))
                // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                .thenReturn(new InventoryLedgerPage(15, List.of(), 0, 1, 20));
        // 运行本场景并断言返回约定的业务错误。
        assertCode(() -> service.listInventoryLedger("15", new InventoryLedgerCriteria(null, null)),
                // 在当前参数位置传入授权范围内未找到资源。
                ErrorCode.RESOURCE_NOT_FOUND);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证不能读取无权仓库的库存流水。
    void ledgerCannotReadAnotherWarehouse() {
        // 设置测试替身：检查库存余额是否位于当前账号可读的仓库范围，返回假。
        when(repository.canReadInventory(SCOPE, 15)).thenReturn(false);
        // 运行本场景并断言返回约定的业务错误。
        assertCode(() -> service.listInventoryLedger("15", new InventoryLedgerCriteria(null, null)),
                // 在当前参数位置传入授权范围内未找到资源。
                ErrorCode.RESOURCE_NOT_FOUND);
        // 核验“按仓库范围分页读取指定库存的变更流水”从未发生，确认该分支的实际副作用。
        verify(repository, never()).findInventoryLedger(any(), anyLong(), anyInt(), anyInt());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存依赖失败返回错误而非空分页。
    void inventoryDependencyFailureIsNotAnEmptyPage() {
        // 设置测试替身：按仓库范围和筛选条件分页读取库存余额，模拟依赖抛出异常。
        when(repository.findInventory(eq(SCOPE), any())).thenThrow(
                // 在此参数位置构造数据库资源访问失败异常，验证依赖故障处理。
                new DataAccessResourceFailureException("driver details"));
        // 运行本场景并断言返回约定的业务错误。
        assertCode(() -> service.listInventory(new InventoryListCriteria(null, null, null, null, null)),
                // 在当前参数位置传入依赖暂不可用。
                ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    // 断言指定调用返回预期业务异常及错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                // 断言当前业务值符合场景预期。
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
