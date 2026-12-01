// 本文件属于履约模块的测试或模块根包。
package com.example.smartmall.fulfillment;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 使用 * 配置或验证测试依赖替身。
import static org.mockito.Mockito.*;

// 引入 FulfillmentClaimService，用于在实时仓库授权下认领订单预占分组，生成发货单并推进订单拣货状态。
import com.example.smartmall.fulfillment.application.FulfillmentClaimService;
// 引入 FulfillmentManagementAuthorization，用于为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
// 引入 FulfillmentClaim，用于封装仓库认领得到的发货单及其待履约商品明细。
import com.example.smartmall.fulfillment.domain.FulfillmentClaim;
// 引入 FulfillmentClaimRepository，用于定义仓库范围校验、待履约预占查询和认领发货单写入的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
// 引入 FulfillmentIdGenerator，用于为履约持久化记录提供全局编号的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 OrderActionResult，用于封装订单操作后的状态版本原因时间及重放标记。
import com.example.smartmall.trade.application.OrderActionResult;
// 引入 OrderLifecycleService，用于协调取消确认收货拣货发货和超时取消，维护订单状态日志与预占释放。
import com.example.smartmall.trade.application.OrderLifecycleService;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 BeforeEach 声明测试及其执行准备。
import org.junit.jupiter.api.BeforeEach;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 使用 ArgumentCaptor 配置或验证测试依赖替身。
import org.mockito.ArgumentCaptor;
// 引入 DataAccessResourceFailureException，用于数据库资源访问失败异常，验证依赖故障处理。
import org.springframework.dao.DataAccessResourceFailureException;
// 使用 Isolation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Isolation;
// 使用 Propagation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Propagation;
// 使用 Transactional 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Transactional;

// 验证 FulfillmentClaimAuthority 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class FulfillmentClaimAuthorityTests {
    // 为本测试固定操作者订单仓库和发货单编号，使依赖调用与结果断言可以精确对应。
    private static final long ACTOR = 957001, ORDER = 957010, WAREHOUSE = 957020, SHIPMENT = 957030;
    // 创建SCOPE：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
    private static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(ACTOR, false);
    // 保存mock(FulfillmentClaimRepository.class)依赖或数据，供本类方法复用。
    private final FulfillmentClaimRepository repository = mock(FulfillmentClaimRepository.class);
    // 保存mock(FulfillmentIdGenerator.class)依赖或数据，供本类方法复用。
    private final FulfillmentIdGenerator ids = mock(FulfillmentIdGenerator.class);
    // 保存mock(FulfillmentManagementAuthorization.class)依赖或数据，供本类方法复用。
    private final FulfillmentManagementAuthorization authorization = mock(FulfillmentManagementAuthorization.class);
    // 保存mock(OrderLifecycleService.class)依赖或数据，供本类方法复用。
    private final OrderLifecycleService orders = mock(OrderLifecycleService.class);
    // 保存orders)依赖或数据，供本类方法复用。
    private final FulfillmentClaimService service = new FulfillmentClaimService(repository, ids, authorization, orders);

    // 在每个测试前重新准备身份依赖或数据库样本。
    @BeforeEach
    // 准备入口授权与最终复验均通过的仓库范围。
    void admit() {
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，返回SCOPE。
        when(authorization.requireCurrentScope()).thenReturn(SCOPE);
        // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，返回SCOPE。
        when(authorization.recheck(SCOPE)).thenReturn(SCOPE);
        // 设置测试替身：检查仓库是否启用且属于当前账号的授权范围，返回真。
        when(repository.canAccessWarehouse(SCOPE, WAREHOUSE)).thenReturn(true);
        // 设置测试替身：锁定并查询订单与仓库分组是否已被认领，返回构造没有商品条目的购物车快照所得结果。
        when(repository.findExistingClaim(ORDER, WAREHOUSE)).thenReturn(Optional.empty());
        // 为上方业务依赖配置下行给出的固定样本返回值。
        when(repository.findOutstandingLines(ORDER, WAREHOUSE)).thenReturn(
                // 构造当前测试声明的值或参数组合。
                List.of(new FulfillmentClaim.Line(957011, 2), new FulfillmentClaim.Line(957012, 1)));
        // 为上方业务依赖配置下行给出的固定样本返回值。
        when(orders.startPickingByStaff(ACTOR, ORDER)).thenReturn(
                // 在此参数位置构造封装订单操作后的状态版本原因时间及重放标记。
                new OrderActionResult(ORDER, "PICKING", 8, null, null, false));
        // 按调用顺序提供固定业务编号，便于核对本次写入的订单库存和事件关系。
        when(ids.nextId()).thenReturn(SHIPMENT);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证认领使用当前操作者并保留订单状态版本与认领明细。
    void usesCurrentActorAndPreservesOrderStatusVersionAndClaimLines() {
        // 准备本次处理结果：校验仓库授权并认领订单预占分组，建立拣货发货单所得结果。
        var result = service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE));
        // 断言本次处理结果中的发货单编号符合本场景期望。
        assertThat(result.shipmentId()).isEqualTo(SHIPMENT);
        // 断言本次处理结果中的订单编号符合本场景期望。
        assertThat(result.orderId()).isEqualTo(ORDER);
        // 断言本次处理结果中的仓库编号符合本场景期望。
        assertThat(result.warehouseId()).isEqualTo(WAREHOUSE);
        // 断言本次处理结果中的发货状态符合本场景期望。
        assertThat(result.shipmentStatus()).isEqualTo("PICKING");
        // 断言解析持久化订单状态，非法值视为内部数据异常所得结果符合本场景期望。
        assertThat(result.orderStatus()).isEqualTo("PICKING");
        // 断言本次处理结果中的订单版本号符合本场景期望。
        assertThat(result.orderVersion()).isEqualTo(8);
        // 断言本次处理结果中的仓库认领时间符合本场景期望。
        assertThat(result.claimedAt()).isNotNull();
        // 断言本次处理结果中的商品明细集合符合本场景期望。
        assertThat(result.lines()).hasSize(2);
        // 断言本次处理结果中的订单明细编号符合本场景期望。
        assertThat(result.lines().getFirst().orderItemId()).isEqualTo(957011);
        // 断言本次处理结果中的本行商品数量符合本场景期望。
        assertThat(result.lines().getFirst().quantity()).isEqualTo(2);
        // 准备实际插入的记录数：指定业务对象类型的参数捕获器。
        var inserted = ArgumentCaptor.forClass(FulfillmentClaim.class);
        // 核验“保存认领发货单及其商品明细”发生预期次数，确认该分支的实际副作用。
        verify(repository).insertClaim(inserted.capture());
        // 断言按发货单编号生成可读业务号所得结果符合本场景期望。
        assertThat(inserted.getValue().shipmentNo()).isEqualTo(result.shipmentNo());
        // 断言实际插入的记录数中的仓库认领时间符合本场景期望。
        assertThat(inserted.getValue().claimedAt()).isEqualTo(result.claimedAt());
        // 核验“锁定已支付订单并进入仓库拣货状态”发生预期次数，确认该分支的实际副作用。
        verify(orders).startPickingByStaff(ACTOR, ORDER);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证使用鉴权给定的仓库范围且缓存管理员不能扩大访问。
    void usesGuardScopedWarehouseDecisionWithoutCachedAdministratorExpansion() {
        // 校验仓库授权并认领订单预占分组，建立拣货发货单。
        service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE));
        // 核验“检查仓库是否启用且属于当前账号的授权范围”发生预期次数，确认该分支的实际副作用。
        verify(repository, times(2)).canAccessWarehouse(SCOPE, WAREHOUSE);
        // 核验“检查仓库是否启用且属于当前账号的授权范围”从未发生，确认该分支的实际副作用。
        verify(repository, never()).canAccessWarehouse(new WarehouseAccessScope(ACTOR, true), WAREHOUSE);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证实时授权被拒绝时不触发订单或仓储操作。
    void currentAuthorityDeniedBeforeOrderOrRepositoryWork() {
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，模拟依赖抛出异常。
        when(authorization.requireCurrentScope()).thenThrow(denied());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, orders, ids);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证没有身份时沿用鉴权服务的未认证错误。
    void missingIdentityUsesGuardUnauthorizedResult() {
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，模拟依赖抛出异常。
        when(authorization.requireCurrentScope()).thenThrow(
                // 在此参数位置构造带业务错误码的异常，用于中止当前流程并交给统一异常处理。
                new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.UNAUTHORIZED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, orders, ids);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证仓库越权在订单状态迁移前被拒绝。
    void warehouseDeniedBeforeOrderTransition() {
        // 设置测试替身：检查仓库是否启用且属于当前账号的授权范围，返回假。
        when(repository.canAccessWarehouse(SCOPE, WAREHOUSE)).thenReturn(false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(orders, ids);
        // 核验“锁定并查询订单与仓库分组是否已被认领”从未发生，确认该分支的实际副作用。
        verify(repository, never()).findExistingClaim(anyLong(), anyLong());
        // 核验“保存认领发货单及其商品明细”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertClaim(any());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证插入后撤权使事务方法抛出运行时拒绝异常。
    void revocationAfterInsertRaisesRuntimeDenialInsideTransactionalMethod() {
        // 通过测试回调在指定依赖调用发生时改变授权身份或计数，模拟业务处理中发生变化。
        doAnswer(invocation -> {
            // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，模拟依赖抛出异常。
            when(authorization.recheck(SCOPE)).thenThrow(denied());
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        // 设置测试依赖的返回结果或抛错行为。
        }).when(repository).insertClaim(any());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.ACCESS_DENIED);
        // 核验“保存认领发货单及其商品明细”发生预期次数，确认该分支的实际副作用。
        verify(repository).insertClaim(any());
        // 核验“重新读取当前身份和权限，阻止权限撤销后返回先前结果”发生预期次数，确认该分支的实际副作用。
        verify(authorization).recheck(SCOPE);
        // Direct invocation verifies refusal; SQL rollback belongs to the integration gate.
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证插入后撤销仓库分配使事务抛出运行时拒绝异常。
    void warehouseRevocationAfterInsertRaisesRuntimeDenial() {
        // 设置测试替身：检查仓库是否启用且属于当前账号的授权范围，返回按声明顺序提供的真、假。
        when(repository.canAccessWarehouse(SCOPE, WAREHOUSE)).thenReturn(true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.ACCESS_DENIED);
        // 核验“保存认领发货单及其商品明细”发生预期次数，确认该分支的实际副作用。
        verify(repository).insertClaim(any());
        // 核验“重新读取当前身份和权限，阻止权限撤销后返回先前结果”发生预期次数，确认该分支的实际副作用。
        verify(authorization).recheck(SCOPE);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证认领写入后依次复验授权和仓库范围。
    void authorizationThenWarehouseAreRecheckedAfterClaimInsertBoundary() {
        // 校验仓库授权并认领订单预占分组，建立拣货发货单。
        service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE));
        // 准备sequence：创建调用顺序核验器，断言授权读写与最终复验的先后边界所得结果。
        var sequence = inOrder(authorization, repository, orders);
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(authorization).requireCurrentScope();
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(repository).canAccessWarehouse(SCOPE, WAREHOUSE);
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(orders).startPickingByStaff(ACTOR, ORDER);
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(repository).findExistingClaim(ORDER, WAREHOUSE);
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(repository).findOutstandingLines(ORDER, WAREHOUSE);
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(repository).insertClaim(any());
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(authorization).recheck(SCOPE);
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(repository).canAccessWarehouse(SCOPE, WAREHOUSE);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证已认领分组保持冲突且不重复插入。
    void alreadyClaimedGroupStillConflictsWithoutAnotherInsert() {
        // 设置测试替身：锁定并查询订单与仓库分组是否已被认领，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findExistingClaim(ORDER, WAREHOUSE)).thenReturn(Optional.of(SHIPMENT));
        // 运行本场景并断言STATE_CONFLICT 业务错误码。
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.STATE_CONFLICT);
        // 核验“保存认领发货单及其商品明细”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertClaim(any());
        // 核验“按订单仓库分组汇总仍待发货的预占商品明细”从未发生，确认该分支的实际副作用。
        verify(repository, never()).findOutstandingLines(anyLong(), anyLong());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(ids);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证没有剩余预占时拒绝且不创建认领单。
    void emptyReservationsStillRejectWithoutClaimInsert() {
        // 设置测试替身：按订单仓库分组汇总仍待发货的预占商品明细，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findOutstandingLines(ORDER, WAREHOUSE)).thenReturn(List.of());
        // 运行本场景并断言返回约定的业务错误。
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)),
                // 在当前参数位置传入违反数量库存或时序业务约束。
                ErrorCode.BUSINESS_RULE_VIOLATION);
        // 核验“保存认领发货单及其商品明细”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertClaim(any());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(ids);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证订单状态冲突时不写入认领记录。
    void orderStateConflictPreventsClaimRepositoryWrites() {
        // 设置测试替身：锁定已支付订单并进入仓库拣货状态，模拟依赖抛出异常。
        when(orders.startPickingByStaff(ACTOR, ORDER)).thenThrow(
                // 在此参数位置构造带业务错误码的异常，用于中止当前流程并交给统一异常处理。
                new ApiException(ErrorCode.STATE_CONFLICT, "Order status changed."));
        // 运行本场景并断言STATE_CONFLICT 业务错误码。
        assertCode(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)), ErrorCode.STATE_CONFLICT);
        // 核验“锁定并查询订单与仓库分组是否已被认领”从未发生，确认该分支的实际副作用。
        verify(repository, never()).findExistingClaim(anyLong(), anyLong());
        // 核验“保存认领发货单及其商品明细”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertClaim(any());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证数据库管理员无需单独仓库映射即可操作全仓。
    void databaseAdministratorScopeCanBeUsedWithoutSeparateWarehouseMapping() {
        // 创建administrator：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
        var administrator = new WarehouseAccessScope(ACTOR, true);
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，返回administrator。
        when(authorization.requireCurrentScope()).thenReturn(administrator);
        // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，返回administrator。
        when(authorization.recheck(administrator)).thenReturn(administrator);
        // 设置测试替身：检查仓库是否启用且属于当前账号的授权范围，返回真。
        when(repository.canAccessWarehouse(administrator, WAREHOUSE)).thenReturn(true);
        // 断言校验仓库授权并认领订单预占分组，建立拣货发货单所得结果符合本场景期望。
        assertThat(service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)).shipmentId()).isEqualTo(SHIPMENT);
        // 核验“检查仓库是否启用且属于当前账号的授权范围”发生预期次数，确认该分支的实际副作用。
        verify(repository, times(2)).canAccessWarehouse(administrator, WAREHOUSE);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证非法订单编号先触发参数错误且不查数据库授权。
    void invalidOrderIdStillFailsValidationWithoutDatabaseAuthorization() {
        // 运行本场景并断言VALIDATION_FAILED 业务错误码。
        assertCode(() -> service.claim("0", Long.toString(WAREHOUSE)), ErrorCode.VALIDATION_FAILED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(authorization, repository, orders, ids);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证仓库编号溢出时仍返回参数校验错误。
    void overflowingWarehouseIdStillFailsValidation() {
        // 运行本场景并断言VALIDATION_FAILED 业务错误码。
        assertCode(() -> service.claim(Long.toString(ORDER), "9223372036854775808"), ErrorCode.VALIDATION_FAILED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(authorization, repository, orders, ids);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证数据库失败沿用全局异常处理路径。
    void databaseFailureKeepsOriginalGlobalErrorHandlingPath() {
        // 创建预设的依赖不可用异常：数据库资源访问失败异常，验证依赖故障处理。
        var unavailable = new DataAccessResourceFailureException("synthetic database unavailable");
        // 让指定依赖在调用时抛出异常，验证业务错误转换和事务回滚。
        doThrow(unavailable).when(repository).insertClaim(any());
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> service.claim(Long.toString(ORDER), Long.toString(WAREHOUSE)))
                // 断言异常或结果与预设对象是同一个实例。
                .isSameAs(unavailable);
        // 核验“重新读取当前身份和权限，阻止权限撤销后返回先前结果”从未发生，确认该分支的实际副作用。
        verify(authorization, never()).recheck(any());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证认领使用短时读已提交事务并保留运行时异常回滚规则。
    void claimRetainsRuntimeRollbackWithShortReadCommittedTransaction() throws Exception {
        // 准备测试读取的方法事务注解：通过反射找到的待核验业务方法。
        var transaction = FulfillmentClaimService.class.getMethod("claim", String.class, String.class)
                // 读取目标方法的事务注解，以断言其只读传播隔离级别和超时。
                .getAnnotation(Transactional.class);
        // 断言测试读取的方法事务注解符合本场景期望。
        assertThat(transaction).isNotNull();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.timeout()).isEqualTo(5);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.readOnly()).isFalse();
    }

    // 构造供授权替身返回的拒绝访问异常。
    private ApiException denied() {
        // 构造本测试期望的业务异常，供依赖替身在指定边界抛出。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current fulfillment authority is required.");
    }

    // 断言指定调用返回预期业务异常及错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                // 断言当前业务值符合场景预期。
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
