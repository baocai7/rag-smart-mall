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
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyString;
// 使用 argThat 配置或验证测试依赖替身。
import static org.mockito.ArgumentMatchers.argThat;
// 使用 eq 配置或验证测试依赖替身。
import static org.mockito.ArgumentMatchers.eq;
// 使用 inOrder 配置或验证测试依赖替身。
import static org.mockito.Mockito.inOrder;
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

// 引入 FulfillmentManagementAuthorization，用于为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
// 引入 FulfillmentShipmentService，用于锁定订单发货单及库存，原子扣减库存并记录运单，最后一组发出时推进订单。
import com.example.smartmall.fulfillment.application.FulfillmentShipmentService;
// 引入 ShipFulfillmentCommand，用于封装发货操作的发货单版本承运商和运单资料。
import com.example.smartmall.fulfillment.application.ShipFulfillmentCommand;
// 引入 FulfillmentClaimRepository，用于定义仓库范围校验、待履约预占查询和认领发货单写入的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
// 引入 FulfillmentIdGenerator，用于为履约持久化记录提供全局编号的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
// 引入 FulfillmentManagementAccess，用于分别读取普通履约和模拟物流当前授权的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
// 引入 FulfillmentShipmentRepository，用于定义发货单与库存锁定、库存扣减、明细已发数量与物流事件读写的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
// 引入 LockedInventory，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.LockedInventory;
// 引入 LockedShipment，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.LockedShipment;
// 引入 ShipmentLine，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentLine;
// 引入 ShipmentReference，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentReference;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal，用于测试登录用户编号角色和声明权限。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 TraceIdGenerator，用于生成符合链路追踪格式的编号。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 OrderActionResult，用于封装订单操作后的状态版本原因时间及重放标记。
import com.example.smartmall.trade.application.OrderActionResult;
// 引入 OrderLifecycleService，用于协调取消确认收货拣货发货和超时取消，维护订单状态日志与预占释放。
import com.example.smartmall.trade.application.OrderLifecycleService;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 Set 保存集合可选结果或处理编码。
import java.util.Set;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 使用 ParameterizedTest 声明测试及其执行准备。
import org.junit.jupiter.params.ParameterizedTest;
// 使用 EnumSource 声明测试及其执行准备。
import org.junit.jupiter.params.provider.EnumSource;
// 引入 DuplicateKeyException，用于数据库唯一键冲突异常，模拟并发写入或重复扣减。
import org.springframework.dao.DuplicateKeyException;
// 使用 Isolation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Isolation;
// 使用 Propagation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Propagation;
// 使用 Transactional 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Transactional;

// 验证 FulfillmentShipmentAuthority 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class FulfillmentShipmentAuthorityTests {
    // 保存mock(FulfillmentShipmentRepository.class)依赖或数据，供本类方法复用。
    private final FulfillmentShipmentRepository repository = mock(FulfillmentShipmentRepository.class);
    // 保存mock(FulfillmentClaimRepository.class)依赖或数据，供本类方法复用。
    private final FulfillmentClaimRepository warehouses = mock(FulfillmentClaimRepository.class);
    // 保存mock(FulfillmentIdGenerator.class)依赖或数据，供本类方法复用。
    private final FulfillmentIdGenerator ids = mock(FulfillmentIdGenerator.class);
    // 保存mock(FulfillmentManagementAuthorization.class)依赖或数据，供本类方法复用。
    private final FulfillmentManagementAuthorization authorization = mock(FulfillmentManagementAuthorization.class);
    // 保存mock(OrderLifecycleService.class)依赖或数据，供本类方法复用。
    private final OrderLifecycleService orders = mock(OrderLifecycleService.class);
    // 保存false)依赖或数据，供本类方法复用。
    private final WarehouseAccessScope scope = new WarehouseAccessScope(7L, false);
    // 保存service(authorization)依赖或数据，供本类方法复用。
    private final FulfillmentShipmentService service = service(authorization);
    // 保存2)依赖或数据，供本类方法复用。
    private final ShipFulfillmentCommand command = new ShipFulfillmentCommand("19", " sf ", "Synthetic carrier", "SYN-19", 2);

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 按 EnumSource 声明本字段或方法的框架约束。
    @EnumSource(value = ErrorCode.class, names = {"UNAUTHORIZED", "ACCESS_DENIED", "DEPENDENCY_UNAVAILABLE"})
    // 验证入口授权失败先于所有业务读写。
    void entryAuthorizationFailurePrecedesEveryBusinessReadAndWrite(ErrorCode error) {
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，模拟依赖抛出异常。
        when(authorization.requireCurrentScope()).thenThrow(new ApiException(error, "Synthetic authorization rejection."));

        // 运行本场景并断言返回约定的业务错误。
        assertError(service, error);

        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, warehouses, orders, ids);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证入口仓库越权时不锁订单也不改库存。
    void unauthorizedInitialWarehouseDoesNotLockOrderOrMutateInventory() {
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，返回本次鉴权得到的仓库访问范围。
        when(authorization.requireCurrentScope()).thenReturn(scope);
        // 设置测试替身：读取发货单所属订单与仓库供权限校验，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findShipment(19L)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));

        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertError(service, ErrorCode.ACCESS_DENIED);

        // 核验“检查仓库是否启用且属于当前账号的授权范围”发生预期次数，确认该分支的实际副作用。
        verify(warehouses).canAccessWarehouse(scope, 31L);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(orders, ids);
        // 核验“锁定发货单并读取当前状态和版本”从未发生，确认该分支的实际副作用。
        verify(repository, never()).lockShipment(anyLong());
        // 核验“按版本条件同时扣减发货数量对应的现存量和预占量”从未发生，确认该分支的实际副作用。
        verify(repository, never()).deductInventory(anyLong(), anyInt(), anyInt());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证缓存中的管理员身份不能绕过数据库当前限定的仓库授权。
    void cachedAdministratorRoleDoesNotBypassCurrentScopedWarehouseAuthority() {
        // 为currentAccess创建 Mockito 替身，隔离真实依赖并可核验调用。
        var currentAccess = mock(FulfillmentManagementAccess.class);
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造当前测试声明的值或参数组合所得结果。
        when(currentAccess.findCurrentScope(7L)).thenReturn(Optional.of(scope));
        // 创建guard：为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
        var guard = new FulfillmentManagementAuthorization(currentAccess, () -> Optional.of(
                // 在此参数位置构造测试登录用户编号角色和声明权限。
                new CurrentPrincipal(7L, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage", "order:read-authorized"))));
        // 设置测试替身：读取发货单所属订单与仓库供权限校验，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findShipment(19L)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));

        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertError(service(guard), ErrorCode.ACCESS_DENIED);

        // 核验“检查仓库是否启用且属于当前账号的授权范围”发生预期次数，确认该分支的实际副作用。
        verify(warehouses).canAccessWarehouse(new WarehouseAccessScope(7L, false), 31L);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(orders, ids);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证全部库存发货事件与订单写入完成后再次复验授权。
    void successfulShipmentRechecksAfterAllInventoryShipmentEventAndOrderWrites() {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready();

        // 准备本次处理结果：校验仓库与版本后扣减库存，保存发货信息，全部发完时推进订单状态所得结果。
        var result = service.ship(command);

        // 准备订单数据：创建调用顺序核验器，断言授权读写与最终复验的先后边界所得结果。
        var order = inOrder(authorization, repository, warehouses, orders);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(authorization).requireCurrentScope();
        // 核验依赖调用及次数符合本场景预期。
        order.verify(repository).findShipment(19L);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(warehouses).canAccessWarehouse(scope, 31L);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(repository).deductInventory(41L, 5, 2);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(repository).insertInventoryDeduction(argThat(deduction ->
                // 在当前参数位置传入发货库存扣减流水中的操作账号编号等于7L 这一固定数值，且发货库存扣减流水中的本行商品数量等于2 这一固定数值。
                deduction.actorUserId() == 7L && deduction.quantity() == 2));
        // 核验依赖调用及次数符合本场景预期。
        order.verify(repository).addShippedQuantity(51L, 2);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(repository).markShipmentShipped(eq(19L), eq(2), eq("SF"),
                // 按调用顺序传入必须与当前样本值精确相等的测试参数匹配条件、必须与当前样本值精确相等的测试参数匹配条件、不限制具体值的测试参数匹配条件。
                eq("Synthetic carrier"), eq("SYN-19"), any());
        // 核验依赖调用及次数符合本场景预期。
        order.verify(repository).insertShipmentEvent(argThat(event -> event.shipmentId() == 19L && event.eventType().equals("SHIPPED")));
        // 核验依赖调用及次数符合本场景预期。
        order.verify(orders).markShippedByStaff(7L, 23L, 4);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(authorization).recheck(scope);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(warehouses).canAccessWarehouse(scope, 31L);
        // 断言本次处理结果中的发货状态符合本场景期望。
        assertThat(result.shipmentStatus()).isEqualTo("SHIPPED");
        // 断言本次处理结果中的发货单版本号符合本场景期望。
        assertThat(result.shipmentVersion()).isEqualTo(3);
        // 断言解析持久化订单状态，非法值视为内部数据异常所得结果符合本场景期望。
        assertThat(result.orderStatus()).isEqualTo("SHIPPED");
        // 断言本次处理结果中的订单版本号符合本场景期望。
        assertThat(result.orderVersion()).isEqualTo(5);
        // 断言由发货造成的库存变更列表、单项库存变更组成的当前调用数据符合本场景期望。
        assertThat(result.inventoryChanges()).singleElement().satisfies(change -> {
            // 断言单项库存变更中的变更前现存量符合本场景期望。
            assertThat(change.beforeOnHand()).isEqualTo(9);
            // 断言单项库存变更中的调整后现存量符合本场景期望。
            assertThat(change.afterOnHand()).isEqualTo(7);
            // 断言单项库存变更中的变更前预占量符合本场景期望。
            assertThat(change.beforeReserved()).isEqualTo(4);
            // 断言单项库存变更中的变更后预占量符合本场景期望。
            assertThat(change.afterReserved()).isEqualTo(2);
            // 断言单项库存变更中的数据版本号符合本场景期望。
            assertThat(change.version()).isEqualTo(6);
        });
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证部分仓库发货后仍复验权限且不提前修改订单状态。
    void partialOrderStillRechecksAfterShipmentEventWithoutChangingOrderStatus() {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready();
        // 设置测试替身：检查订单是否仍有尚未扣减或释放的预占量，返回真。
        when(repository.hasOutstandingReservations(23L)).thenReturn(true);

        // 准备本次处理结果：校验仓库与版本后扣减库存，保存发货信息，全部发完时推进订单状态所得结果。
        var result = service.ship(command);

        // 准备订单数据：创建调用顺序核验器，断言授权读写与最终复验的先后边界所得结果。
        var order = inOrder(repository, authorization);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(repository).insertShipmentEvent(any());
        // 核验依赖调用及次数符合本场景预期。
        order.verify(authorization).recheck(scope);
        // 核验“订单全部仓库履约完毕后按版本推进为已发货”从未发生，确认该分支的实际副作用。
        verify(orders, never()).markShippedByStaff(anyLong(), anyLong(), anyInt());
        // 断言解析持久化订单状态，非法值视为内部数据异常所得结果符合本场景期望。
        assertThat(result.orderStatus()).isEqualTo("PICKING");
        // 断言本次处理结果中的订单版本号符合本场景期望。
        assertThat(result.orderVersion()).isEqualTo(4);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证真实写入后撤权使成功返回被拒绝。
    void revocationAfterRealWorkRejectsBeforeReturningSuccess() {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready();
        // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，模拟依赖抛出异常。
        when(authorization.recheck(scope)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Synthetic revocation."));

        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertError(service, ErrorCode.ACCESS_DENIED);

        // 准备订单数据：创建调用顺序核验器，断言授权读写与最终复验的先后边界所得结果。
        var order = inOrder(repository, orders, authorization);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(repository).insertShipmentEvent(any());
        // 核验依赖调用及次数符合本场景预期。
        order.verify(orders).markShippedByStaff(7L, 23L, 4);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(authorization).recheck(scope);
        // Transaction rollback needs a database-backed gate; mocks only verify rejection and ordering.
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证写入后仓库分配变更即使权限仍在也拒绝返回。
    void warehouseReassignmentAfterWritesRejectsEvenWhenPermissionsRemain() {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready();
        // 设置测试替身：检查仓库是否启用且属于当前账号的授权范围，返回按声明顺序提供的真、假。
        when(warehouses.canAccessWarehouse(scope, 31L)).thenReturn(true, false);

        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertError(service, ErrorCode.ACCESS_DENIED);

        // 准备订单数据：创建调用顺序核验器，断言授权读写与最终复验的先后边界所得结果。
        var order = inOrder(repository, orders, authorization, warehouses);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(repository).insertShipmentEvent(any());
        // 核验依赖调用及次数符合本场景预期。
        order.verify(orders).markShippedByStaff(7L, 23L, 4);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(authorization).recheck(scope);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(warehouses).canAccessWarehouse(scope, 31L);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证发货版本冲突保持冲突响应且不改库存。
    void shipmentVersionConflictRetainsExistingConflictWithoutInventoryWrites() {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready();
        // 设置测试替身：锁定发货单并读取当前状态和版本，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.lockShipment(19L)).thenReturn(Optional.of(new LockedShipment(19, 23, 31, "PICKING", 3)));

        // 运行本场景并断言STATE_CONFLICT 业务错误码。
        assertError(service, ErrorCode.STATE_CONFLICT);

        // 核验“读取发货单商品并按规格顺序排列”从未发生，确认该分支的实际副作用。
        verify(repository, never()).findShipmentLines(anyLong());
        // 核验“按版本条件同时扣减发货数量对应的现存量和预占量”从未发生，确认该分支的实际副作用。
        verify(repository, never()).deductInventory(anyLong(), anyInt(), anyInt());
        // 核验“保存物流事件及其时间来源和顾客可见性”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertShipmentEvent(any());
        // 核验“订单全部仓库履约完毕后按版本推进为已发货”从未发生，确认该分支的实际副作用。
        verify(orders, never()).markShippedByStaff(anyLong(), anyLong(), anyInt());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证库存版本冲突保持冲突响应且不写物流事件。
    void inventoryVersionConflictRetainsExistingConflictWithoutShipmentEvent() {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready();
        // 设置测试替身：按版本条件同时扣减发货数量对应的现存量和预占量，返回假。
        when(repository.deductInventory(41L, 5, 2)).thenReturn(false);

        // 运行本场景并断言STATE_CONFLICT 业务错误码。
        assertError(service, ErrorCode.STATE_CONFLICT);

        // 核验“记录发货同时扣减现存量和预占量的审计流水”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertInventoryDeduction(any());
        // 核验“按状态和版本条件保存运单资料并标记已发货”从未发生，确认该分支的实际副作用。
        verify(repository, never()).markShipmentShipped(anyLong(), anyInt(), anyString(), anyString(), anyString(), any());
        // 核验“保存物流事件及其时间来源和顾客可见性”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertShipmentEvent(any());
        // 核验“订单全部仓库履约完毕后按版本推进为已发货”从未发生，确认该分支的实际副作用。
        verify(orders, never()).markShippedByStaff(anyLong(), anyLong(), anyInt());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证重复运单号返回冲突而不误报成功。
    void duplicateTrackingNumberRetainsConflictInsteadOfReturningSuccess() {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready();
        // 设置测试替身：按状态和版本条件保存运单资料并标记已发货。
        when(repository.markShipmentShipped(eq(19L), eq(2), anyString(), anyString(), anyString(), any()))
                // 为上方模拟调用设置依赖失败异常。
                .thenThrow(new DuplicateKeyException("Synthetic tracking conflict."));

        // 运行本场景并断言STATE_CONFLICT 业务错误码。
        assertError(service, ErrorCode.STATE_CONFLICT);

        // 核验“保存物流事件及其时间来源和顾客可见性”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertShipmentEvent(any());
        // 核验“订单全部仓库履约完毕后按版本推进为已发货”从未发生，确认该分支的实际副作用。
        verify(orders, never()).markShippedByStaff(anyLong(), anyLong(), anyInt());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证发货使用短时读已提交写事务。
    void shipUsesShortReadCommittedWriteTransaction() throws Exception {
        // 准备测试读取的方法事务注解：通过反射找到的待核验业务方法。
        var transaction = FulfillmentShipmentService.class.getMethod("ship", ShipFulfillmentCommand.class)
                // 读取目标方法的事务注解，以断言其只读传播隔离级别和超时。
                .getAnnotation(Transactional.class);

        // 断言测试读取的方法事务注解符合本场景期望。
        assertThat(transaction).isNotNull();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.readOnly()).isFalse();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证重复扣减返回冲突且不重复发货。
    void duplicateInventoryDeductionRetainsConflictInsteadOfShippingAgain() {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready();
        // 在当前参数位置传入由发货库存扣减流水组成的当前调用数据。
        org.mockito.Mockito.doThrow(new DuplicateKeyException("Synthetic deduction conflict."))
                // 把前面声明的回调或异常绑定到此依赖方法。
                .when(repository).insertInventoryDeduction(any());

        // 运行本场景并断言STATE_CONFLICT 业务错误码。
        assertError(service, ErrorCode.STATE_CONFLICT);

        // 核验“累加订单明细已发货数量并防止超过订购数量”从未发生，确认该分支的实际副作用。
        verify(repository, never()).addShippedQuantity(anyLong(), anyInt());
        // 核验“保存物流事件及其时间来源和顾客可见性”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertShipmentEvent(any());
        // 核验“订单全部仓库履约完毕后按版本推进为已发货”从未发生，确认该分支的实际副作用。
        verify(orders, never()).markShippedByStaff(anyLong(), anyLong(), anyInt());
    }

    // 验证读取业务记录y。
    private void ready() {
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，返回本次鉴权得到的仓库访问范围。
        when(authorization.requireCurrentScope()).thenReturn(scope);
        // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，返回本次鉴权得到的仓库访问范围。
        when(authorization.recheck(scope)).thenReturn(scope);
        // 设置测试替身：检查仓库是否启用且属于当前账号的授权范围，返回真。
        when(warehouses.canAccessWarehouse(scope, 31L)).thenReturn(true);
        // 设置测试替身：读取发货单所属订单与仓库供权限校验，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findShipment(19L)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));
        // 设置测试替身：锁定发货单并读取当前状态和版本，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.lockShipment(19L)).thenReturn(Optional.of(new LockedShipment(19, 23, 31, "PICKING", 2)));
        // 设置测试替身：读取发货单商品并按规格顺序排列，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findShipmentLines(19L)).thenReturn(List.of(new ShipmentLine(51, 61, 2)));
        // 设置测试替身：锁定指定仓库和规格的库存余额，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.lockInventory(31L, 61L)).thenReturn(Optional.of(new LockedInventory(41, 31, 61, 9, 4, 5)));
        // 设置测试替身：按版本条件同时扣减发货数量对应的现存量和预占量，返回真。
        when(repository.deductInventory(41L, 5, 2)).thenReturn(true);
        // 设置测试替身：累加订单明细已发货数量并防止超过订购数量，返回真。
        when(repository.addShippedQuantity(51L, 2)).thenReturn(true);
        // 设置测试替身：按状态和版本条件保存运单资料并标记已发货，返回真。
        when(repository.markShipmentShipped(eq(19L), eq(2), anyString(), anyString(), anyString(), any())).thenReturn(true);
        // 设置测试替身：锁定拣货中订单以协调仓库发货，返回封装订单操作后的状态版本原因时间及重放标记。
        when(orders.lockForShippingByStaff(23L)).thenReturn(new OrderActionResult(23, "PICKING", 4, null, null, false));
        // 设置测试替身：订单全部仓库履约完毕后按版本推进为已发货，返回封装订单操作后的状态版本原因时间及重放标记。
        when(orders.markShippedByStaff(7L, 23L, 4)).thenReturn(new OrderActionResult(23, "SHIPPED", 5, null, null, false));
        // 按调用顺序提供固定业务编号，便于核对本次写入的订单库存和事件关系。
        when(ids.nextId()).thenReturn(1001L, 1002L);
    }

    // 组装被测服务及其依赖。
    private FulfillmentShipmentService service(FulfillmentManagementAuthorization guard) {
        // 组装并返回锁定订单发货单及库存，原子扣减库存并记录运单，最后一组发出时推进订单。
        return new FulfillmentShipmentService(repository, warehouses, ids, new TraceIdGenerator(), guard, orders);
    }

    // 断言指定调用返回预期业务异常及错误码。
    private void assertError(FulfillmentShipmentService target, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> target.ship(command)).isInstanceOfSatisfying(ApiException.class,
                // 断言当前业务值符合场景预期。
                error -> assertThat(error.errorCode()).isEqualTo(code));
    }
}
