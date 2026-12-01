// 本文件属于履约模块的测试或模块根包。
package com.example.smartmall.fulfillment;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.any;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyLong;
// 使用 doThrow 配置或验证测试依赖替身。
import static org.mockito.Mockito.doThrow;
// 使用 inOrder 配置或验证测试依赖替身。
import static org.mockito.Mockito.inOrder;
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

// 引入 AppendShipmentEventCommand，用于封装追加物流事件的发货单类型时间地点说明和可见性。
import com.example.smartmall.fulfillment.application.AppendShipmentEventCommand;
// 引入 FulfillmentManagementAuthorization，用于为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
// 引入 ShipmentEventResult，用于封装物流事件记录和幂等重放标记。
import com.example.smartmall.fulfillment.application.ShipmentEventResult;
// 引入 ShipmentEventService，用于规范化物流事件时间，按事件内容去重，覆盖新增与重放路径的最终权限复验。
import com.example.smartmall.fulfillment.application.ShipmentEventService;
// 引入 FulfillmentClaimRepository，用于定义仓库范围校验、待履约预占查询和认领发货单写入的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
// 引入 FulfillmentIdGenerator，用于为履约持久化记录提供全局编号的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
// 引入 FulfillmentManagementAccess，用于分别读取普通履约和模拟物流当前授权的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
// 引入 FulfillmentShipmentRepository，用于定义发货单与库存锁定、库存扣减、明细已发数量与物流事件读写的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
// 引入 LockedShipment，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.LockedShipment;
// 引入 ShipmentEvent，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentEvent;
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
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 Set 保存集合可选结果或处理编码。
import java.util.Set;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 使用 ParameterizedTest 声明测试及其执行准备。
import org.junit.jupiter.params.ParameterizedTest;
// 使用 CsvSource 声明测试及其执行准备。
import org.junit.jupiter.params.provider.CsvSource;
// 使用 ValueSource 声明测试及其执行准备。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 DuplicateKeyException，用于数据库唯一键冲突异常，模拟并发写入或重复扣减。
import org.springframework.dao.DuplicateKeyException;
// 使用 Isolation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Isolation;
// 使用 Propagation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Propagation;
// 使用 Transactional 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Transactional;

// 验证 ShipmentEventAuthority 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class ShipmentEventAuthorityTests {
    // 准备固定事件测试时间：按 ISO-8601 文本解析的固定 UTC 时刻。
    private static final Instant TIME = Instant.parse("2026-10-29T06:00:00Z");
    // 保存mock(FulfillmentShipmentRepository.class)依赖或数据，供本类方法复用。
    private final FulfillmentShipmentRepository repository = mock(FulfillmentShipmentRepository.class);
    // 保存mock(FulfillmentClaimRepository.class)依赖或数据，供本类方法复用。
    private final FulfillmentClaimRepository warehouses = mock(FulfillmentClaimRepository.class);
    // 保存mock(FulfillmentIdGenerator.class)依赖或数据，供本类方法复用。
    private final FulfillmentIdGenerator ids = mock(FulfillmentIdGenerator.class);
    // 保存mock(FulfillmentManagementAuthorization.class)依赖或数据，供本类方法复用。
    private final FulfillmentManagementAuthorization authorization = mock(FulfillmentManagementAuthorization.class);
    // 保存false)依赖或数据，供本类方法复用。
    private final WarehouseAccessScope scope = new WarehouseAccessScope(7, false);
    // 保存authorization)依赖或数据，供本类方法复用。
    private final ShipmentEventService service = new ShipmentEventService(repository, warehouses, ids, authorization);
    // 创建本次写操作的业务参数：封装追加物流事件的发货单类型时间地点说明和可见性。
    private final AppendShipmentEventCommand command = new AppendShipmentEventCommand(
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "19", " transit ", TIME, " Synthetic location ", " Synthetic parcel update ", false);

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证普通物流追加使用短时读已提交写事务。
    void mallAppendUsesShortReadCommittedWriteTransaction() throws Exception {
        // 准备测试读取的方法事务注解：通过反射找到的待核验业务方法。
        var transaction = ShipmentEventService.class.getMethod("append", AppendShipmentEventCommand.class)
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
    // 验证模拟物流追加使用短时读已提交写事务。
    void mockAppendUsesShortReadCommittedWriteTransaction() throws Exception {
        // 准备测试读取的方法事务注解：通过反射找到的待核验业务方法。
        var transaction = ShipmentEventService.class.getMethod(
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "appendFromMockLogistics", AppendShipmentEventCommand.class)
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

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试的分支模式及预期错误组合。
    @CsvSource({"false,UNAUTHORIZED", "false,ACCESS_DENIED", "false,DEPENDENCY_UNAVAILABLE",
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "true,UNAUTHORIZED", "true,ACCESS_DENIED", "true,DEPENDENCY_UNAVAILABLE"})
    // 验证当前授权失败先于业务访问。
    void currentAuthorizationFailurePrecedesBusinessAccess(boolean mockLogistics, ErrorCode code) {
        // 按本轮普通或模拟物流模式配置对应鉴权入口失败，验证业务访问被提前阻断。
        if (mockLogistics) when(authorization.requireMockLogisticsScope()).thenThrow(new ApiException(code, "Rejected."));
        // 普通物流模式配置其自身鉴权失败，不借用模拟物流授权。
        else when(authorization.requireCurrentScope()).thenThrow(new ApiException(code, "Rejected."));

        // 运行本场景并断言返回约定的业务错误。
        assertError(mockLogistics, code);

        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, warehouses, ids);
        // 在当前参数位置传入核验普通和模拟物流分别使用匹配的入口与最终鉴权路径所得结果。
        verifyModeGuard(mockLogistics);
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试的分支模式及预期错误组合。
    @CsvSource({"NEW,false", "DUPLICATE,false", "RACE_DUPLICATE,false",
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "NEW,true", "DUPLICATE,true", "RACE_DUPLICATE,true"})
    // 验证新增直接重放和竞争重放三条成功路径均复验对应授权与仓库。
    void allThreeSuccessPathsUseMatchingFinalGuardAndWarehouseCheck(String branch, boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready(branch, mockLogistics);

        // 准备本次处理结果：按测试模式调用普通或模拟物流事件写入入口所得结果。
        var result = invoke(mockLogistics);

        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(result.replayed()).isEqualTo(!branch.equals("NEW"));
        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(result.event().source()).isEqualTo(source(mockLogistics));
        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(result.event().eventType()).isEqualTo("TRANSIT");
        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(result.event().visibleToUser()).isFalse();
        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(result.event().location()).isEqualTo("Synthetic location");
        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(result.event().description()).isEqualTo("Synthetic parcel update");
        // 在当前参数位置传入核验普通和模拟物流分别使用匹配的入口与最终鉴权路径所得结果。
        verifyModeGuard(mockLogistics);
        // 准备订单数据：创建调用顺序核验器，断言授权读写与最终复验的先后边界所得结果。
        var order = inOrder(repository, authorization, warehouses);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(repository).findDuplicateShipmentEvent(19, "TRANSIT", TIME,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Synthetic location", "Synthetic parcel update", false, source(mockLogistics));
        // 仅在当前测试分支适用时核验对应的事件写入或权限复验调用。
        if (!branch.equals("DUPLICATE")) order.verify(repository).insertShipmentEvent(any());
        // 仅在当前测试分支适用时核验对应的事件写入或权限复验调用。
        if (branch.equals("RACE_DUPLICATE")) order.verify(repository).findDuplicateShipmentEvent(19, "TRANSIT", TIME,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Synthetic location", "Synthetic parcel update", false, source(mockLogistics));
        // 仅在当前测试分支适用时核验对应的事件写入或权限复验调用。
        if (mockLogistics) order.verify(authorization).recheckMockLogistics(scope);
        // 普通物流模式核验普通权限复验调用，排除调用错误授权路径。
        else order.verify(authorization).recheck(scope);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(warehouses).canAccessWarehouse(scope, 31);
        // 仅在当前测试分支适用时核验对应的事件写入或权限复验调用。
        if (branch.equals("DUPLICATE")) verify(repository, never()).insertShipmentEvent(any());
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试的分支模式及预期错误组合。
    @CsvSource({"NEW,false", "DUPLICATE,false", "RACE_DUPLICATE,false",
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "NEW,true", "DUPLICATE,true", "RACE_DUPLICATE,true"})
    // 验证授权撤销使全部返回路径均被拒绝，包括事件重放。
    void revocationRejectsEveryReturnBranchIncludingReplays(String branch, boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready(branch, mockLogistics);
        // 创建预设的拒绝访问异常：带业务错误码的异常，用于中止当前流程并交给统一异常处理。
        var rejection = new ApiException(ErrorCode.ACCESS_DENIED, "Revoked after business work.");
        // 按本轮普通或模拟物流模式配置对应鉴权入口失败，验证业务访问被提前阻断。
        if (mockLogistics) when(authorization.recheckMockLogistics(scope)).thenThrow(rejection);
        // 普通物流模式配置其自身鉴权失败，不借用模拟物流授权。
        else when(authorization.recheck(scope)).thenThrow(rejection);

        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertError(mockLogistics, ErrorCode.ACCESS_DENIED);

        // 仅在当前测试分支适用时核验对应的事件写入或权限复验调用。
        if (branch.equals("DUPLICATE")) verify(repository, never()).insertShipmentEvent(any());
        // 普通物流模式核验普通权限复验调用，排除调用错误授权路径。
        else verify(repository).insertShipmentEvent(any());
        // A mock cannot demonstrate rollback; the database gate verifies transaction facts.
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试的分支模式及预期错误组合。
    @CsvSource({"NEW,false", "DUPLICATE,false", "RACE_DUPLICATE,false",
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "NEW,true", "DUPLICATE,true", "RACE_DUPLICATE,true"})
    // 验证仓库分配或仓库状态变更后最终检查拒绝全部返回路径。
    void finalWarehouseCheckRejectsEveryReturnBranchAfterAssignmentOrWarehouseStateChange(String branch, boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready(branch, mockLogistics);
        // 设置测试替身：检查仓库是否启用且属于当前账号的授权范围，返回按声明顺序提供的真、假。
        when(warehouses.canAccessWarehouse(scope, 31)).thenReturn(true, false);

        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertError(mockLogistics, ErrorCode.ACCESS_DENIED);

        // 准备订单数据：创建调用顺序核验器，断言授权读写与最终复验的先后边界所得结果。
        var order = inOrder(authorization, warehouses);
        // 仅在当前测试分支适用时核验对应的事件写入或权限复验调用。
        if (mockLogistics) order.verify(authorization).recheckMockLogistics(scope);
        // 普通物流模式核验普通权限复验调用，排除调用错误授权路径。
        else order.verify(authorization).recheck(scope);
        // 核验依赖调用及次数符合本场景预期。
        order.verify(warehouses).canAccessWarehouse(scope, 31);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证缓存中的管理员身份不能绕过当前普通物流仓库范围。
    void cachedAdministratorCannotBypassCurrentMallWarehouseScope() {
        // 为当前读取或复验得到的值创建 Mockito 替身，隔离真实依赖并可核验调用。
        var current = mock(FulfillmentManagementAccess.class);
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造当前测试声明的值或参数组合所得结果。
        when(current.findCurrentScope(7)).thenReturn(Optional.of(scope));
        // 创建guard：为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
        var guard = new FulfillmentManagementAuthorization(current, () -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage", "order:read-authorized"))));
        // 创建actualGuardService：规范化物流事件时间，按事件内容去重，覆盖新增与重放路径的最终权限复验。
        var actualGuardService = new ShipmentEventService(repository, warehouses, ids, guard);
        // 设置测试替身：读取发货单所属订单与仓库供权限校验，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findShipment(19)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));

        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> actualGuardService.append(command)).isInstanceOfSatisfying(ApiException.class,
                // 断言当前业务值符合场景预期。
                error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        // 核验“检查仓库是否启用且属于当前账号的授权范围”发生预期次数，确认该分支的实际副作用。
        verify(warehouses).canAccessWarehouse(new WarehouseAccessScope(7, false), 31);
        // 核验“锁定发货单并读取当前状态和版本”从未发生，确认该分支的实际副作用。
        verify(repository, never()).lockShipment(anyLong());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(ids);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证普通物流事件允许拥有显式授权的非管理员角色写入。
    void normalMallEventAllowsExplicitlyGrantedNonAdministratorRole() {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready("NEW", false);
        // 为当前读取或复验得到的值创建 Mockito 替身，隔离真实依赖并可核验调用。
        var current = mock(FulfillmentManagementAccess.class);
        // 设置测试替身：依据有效账号角色与权限计算当前仓库访问范围，返回构造当前测试声明的值或参数组合所得结果。
        when(current.findCurrentScope(7)).thenReturn(Optional.of(scope));
        // 创建guard：为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
        var guard = new FulfillmentManagementAuthorization(current, () -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("SYNTHETIC_DELIVERY"), Set.of("fulfillment:manage", "order:read-authorized"))));
        // 创建actualGuardService：规范化物流事件时间，按事件内容去重，覆盖新增与重放路径的最终权限复验。
        var actualGuardService = new ShipmentEventService(repository, warehouses, ids, guard);

        // 断言按指定来源校验并去重追加物流事件，返回前复验权限所得结果符合本场景期望。
        assertThat(actualGuardService.append(command).event().source()).isEqualTo("MALL");

        // 核验“依据有效账号角色与权限计算当前仓库访问范围”发生预期次数，确认该分支的实际副作用。
        verify(current, times(2)).findCurrentScope(7);
        // 核验“依据模拟物流专用权限计算当前仓库访问范围”从未发生，确认该分支的实际副作用。
        verify(current, never()).findMockLogisticsScope(anyLong());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证模拟事件使用专属数据库授权而不额外要求订单读取权限。
    void mockEventUsesItsOwnDatabaseGrantPathWithoutOrderReadPermission() {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready("NEW", true);
        // 为当前读取或复验得到的值创建 Mockito 替身，隔离真实依赖并可核验调用。
        var current = mock(FulfillmentManagementAccess.class);
        // 创建administrator：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
        var administrator = new WarehouseAccessScope(7, true);
        // 设置测试替身：依据模拟物流专用权限计算当前仓库访问范围，返回构造当前测试声明的值或参数组合所得结果。
        when(current.findMockLogisticsScope(7)).thenReturn(Optional.of(administrator));
        // 设置测试替身：检查仓库是否启用且属于当前账号的授权范围，返回真。
        when(warehouses.canAccessWarehouse(administrator, 31)).thenReturn(true);
        // 创建guard：为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
        var guard = new FulfillmentManagementAuthorization(current, () -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage"))));
        // 创建actualGuardService：规范化物流事件时间，按事件内容去重，覆盖新增与重放路径的最终权限复验。
        var actualGuardService = new ShipmentEventService(repository, warehouses, ids, guard);

        // 断言通过模拟物流专用授权路径追加物流事件所得结果符合本场景期望。
        assertThat(actualGuardService.appendFromMockLogistics(command).event().source()).isEqualTo("MOCK_LOGISTICS");

        // 核验“依据模拟物流专用权限计算当前仓库访问范围”发生预期次数，确认该分支的实际副作用。
        verify(current, times(2)).findMockLogisticsScope(7);
        // 核验“依据有效账号角色与权限计算当前仓库访问范围”从未发生，确认该分支的实际副作用。
        verify(current, never()).findCurrentScope(anyLong());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证缓存中的管理员身份在数据库管理员权限撤销后不能进入模拟物流模式。
    void cachedAdministratorCannotEnterMockModeAfterDatabaseAdministratorRevocation() {
        // 为当前读取或复验得到的值创建 Mockito 替身，隔离真实依赖并可核验调用。
        var current = mock(FulfillmentManagementAccess.class);
        // 设置测试替身：依据模拟物流专用权限计算当前仓库访问范围，返回构造没有商品条目的购物车快照所得结果。
        when(current.findMockLogisticsScope(7)).thenReturn(Optional.empty());
        // 创建guard：为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
        var guard = new FulfillmentManagementAuthorization(current, () -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("PLATFORM_ADMIN"), Set.of("fulfillment:manage"))));
        // 创建actualGuardService：规范化物流事件时间，按事件内容去重，覆盖新增与重放路径的最终权限复验。
        var actualGuardService = new ShipmentEventService(repository, warehouses, ids, guard);

        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> actualGuardService.appendFromMockLogistics(command))
                // 同时检查异常类型及其内部错误字段。
                .isInstanceOfSatisfying(ApiException.class,
                        // 断言当前业务值符合场景预期。
                        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));

        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, warehouses, ids);
        // 核验“依据有效账号角色与权限计算当前仓库访问范围”从未发生，确认该分支的实际副作用。
        verify(current, never()).findCurrentScope(anyLong());
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证尚未认领的 CREATED 发货单不能接收物流事件。
    void createdShipmentCannotReceiveAnEvent(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready("NEW", mockLogistics);
        // 设置测试替身：锁定发货单并读取当前状态和版本，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.lockShipment(19)).thenReturn(Optional.of(new LockedShipment(19, 23, 31, "CREATED", 0)));

        // 运行本场景并断言BUSINESS_RULE_VIOLATION 业务错误码。
        assertError(mockLogistics, ErrorCode.BUSINESS_RULE_VIOLATION);

        // 核验“读取该发货单时间最新的物流事件”从未发生，确认该分支的实际副作用。
        verify(repository, never()).findLatestShipmentEvent(anyLong());
        // 核验“保存物流事件及其时间来源和顾客可见性”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertShipmentEvent(any());
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证早于最新事件的新事件被拒绝。
    void newEventEarlierThanLatestRemainsRejected(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready("NEW", mockLogistics);
        // 设置测试替身：读取该发货单时间最新的物流事件，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findLatestShipmentEvent(19)).thenReturn(Optional.of(event(12, TIME.plusSeconds(1), source(mockLogistics))));

        // 运行本场景并断言BUSINESS_RULE_VIOLATION 业务错误码。
        assertError(mockLogistics, ErrorCode.BUSINESS_RULE_VIOLATION);

        // 核验“保存物流事件及其时间来源和顾客可见性”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertShipmentEvent(any());
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证重复事件优先重放且不被后续时间校验误拒绝。
    void duplicateReplayKeepsItsOriginalPositionBeforeLatestTimeValidation(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready("DUPLICATE", mockLogistics);
        // 设置测试替身：读取该发货单时间最新的物流事件，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findLatestShipmentEvent(19)).thenReturn(Optional.of(event(12, TIME.plusSeconds(1), source(mockLogistics))));

        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(invoke(mockLogistics).replayed()).isTrue();

        // 核验“读取该发货单时间最新的物流事件”从未发生，确认该分支的实际副作用。
        verify(repository, never()).findLatestShipmentEvent(anyLong());
        // 核验“保存物流事件及其时间来源和顾客可见性”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertShipmentEvent(any());
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证唯一键冲突但找不到匹配事件时保留原始异常。
    void duplicateKeyWithoutMatchingEventRetainsOriginalFailure(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready("NEW", mockLogistics);
        // 创建捕获的底层异常：数据库唯一键冲突异常，模拟并发写入或重复扣减。
        var failure = new DuplicateKeyException("Synthetic event constraint violation.");
        // 让指定依赖在调用时抛出异常，验证业务错误转换和事务回滚。
        doThrow(failure).when(repository).insertShipmentEvent(any());

        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> invoke(mockLogistics)).isSameAs(failure);

        // 仅在当前测试分支适用时核验对应的事件写入或权限复验调用。
        if (mockLogistics) verify(authorization, never()).recheckMockLogistics(any());
        // 普通物流模式核验普通权限复验调用，排除调用错误授权路径。
        else verify(authorization, never()).recheck(any());
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证与最新事件时间相同的新事件仍允许追加。
    void equalLatestTimestampRemainsAllowed(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready("NEW", mockLogistics);
        // 设置测试替身：读取该发货单时间最新的物流事件，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findLatestShipmentEvent(19)).thenReturn(Optional.of(event(12, TIME, source(mockLogistics))));

        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(invoke(mockLogistics).replayed()).isFalse();

        // 核验“保存物流事件及其时间来源和顾客可见性”发生预期次数，确认该分支的实际副作用。
        verify(repository).insertShipmentEvent(any());
    }

    // 验证读取业务记录y。
    private void ready(String branch, boolean mockLogistics) {
        // 当是否使用模拟物流授权路径时处理此分支。
        if (mockLogistics) {
            // 设置测试替身：按模拟物流入口要求取得当前仓库访问范围，返回本次鉴权得到的仓库访问范围。
            when(authorization.requireMockLogisticsScope()).thenReturn(scope);
            // 设置测试替身：再次按模拟物流权限要求复验当前访问范围，返回本次鉴权得到的仓库访问范围。
            when(authorization.recheckMockLogistics(scope)).thenReturn(scope);
        // 前一条件未满足时处理对应的另一种业务情况。
        } else {
            // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，返回本次鉴权得到的仓库访问范围。
            when(authorization.requireCurrentScope()).thenReturn(scope);
            // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，返回本次鉴权得到的仓库访问范围。
            when(authorization.recheck(scope)).thenReturn(scope);
        }
        // 设置测试替身：检查仓库是否启用且属于当前账号的授权范围，返回真。
        when(warehouses.canAccessWarehouse(scope, 31)).thenReturn(true);
        // 设置测试替身：读取发货单所属订单与仓库供权限校验，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findShipment(19)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));
        // 设置测试替身：锁定发货单并读取当前状态和版本，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.lockShipment(19)).thenReturn(Optional.of(new LockedShipment(19, 23, 31, "SHIPPED", 0)));
        // 按调用顺序提供固定业务编号，便于核对本次写入的订单库存和事件关系。
        when(ids.nextId()).thenReturn(1001L);
        // 当比较记录各业务字段，字节数组按内容比较所得结果时处理此分支。
        if (branch.equals("DUPLICATE")) {
            // 设置测试替身：按时间地点描述可见性与来源查找完全相同的物流事件。
            when(repository.findDuplicateShipmentEvent(19, "TRANSIT", TIME,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Synthetic location", "Synthetic parcel update", false, source(mockLogistics)))
                    // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                    .thenReturn(Optional.of(event(11, TIME, source(mockLogistics))));
        // 当比较记录各业务字段，字节数组按内容比较所得结果时处理此分支。
        } else if (branch.equals("RACE_DUPLICATE")) {
            // 设置测试替身：按时间地点描述可见性与来源查找完全相同的物流事件。
            when(repository.findDuplicateShipmentEvent(19, "TRANSIT", TIME,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Synthetic location", "Synthetic parcel update", false, source(mockLogistics)))
                    // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                    .thenReturn(Optional.empty(), Optional.of(event(11, TIME, source(mockLogistics))));
            // 让指定依赖在调用时抛出异常，验证业务错误转换和事务回滚。
            doThrow(new DuplicateKeyException("Synthetic concurrent event insert."))
                    // 把前面声明的回调或异常绑定到此依赖方法。
                    .when(repository).insertShipmentEvent(any());
        // 前一条件未满足时处理对应的另一种业务情况。
        } else {
            // 设置测试替身：按时间地点描述可见性与来源查找完全相同的物流事件。
            when(repository.findDuplicateShipmentEvent(19, "TRANSIT", TIME,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Synthetic location", "Synthetic parcel update", false, source(mockLogistics)))
                    // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                    .thenReturn(Optional.empty());
        }
    }

    // 构造固定发货单与可见性来源的测试物流事件。
    private ShipmentEvent event(long id, Instant time, String source) {
        // 组装并返回带来源时间地点描述与顾客可见性的物流事件。
        return new ShipmentEvent(id, 19, "TRANSIT", time, "Synthetic location", "Synthetic parcel update", false, source);
    }

    // 核验普通和模拟物流分别使用匹配的入口与最终鉴权路径。
    private void verifyModeGuard(boolean mockLogistics) {
        // 当是否使用模拟物流授权路径时处理此分支。
        if (mockLogistics) {
            // 核验“读取当前数据库授权，取得可访问的仓库范围”从未发生，确认该分支的实际副作用。
            verify(authorization, never()).requireCurrentScope();
            // 核验“重新读取当前身份和权限，阻止权限撤销后返回先前结果”从未发生，确认该分支的实际副作用。
            verify(authorization, never()).recheck(any());
        // 前一条件未满足时处理对应的另一种业务情况。
        } else {
            // 核验“按模拟物流入口要求取得当前仓库访问范围”从未发生，确认该分支的实际副作用。
            verify(authorization, never()).requireMockLogisticsScope();
            // 核验“再次按模拟物流权限要求复验当前访问范围”从未发生，确认该分支的实际副作用。
            verify(authorization, never()).recheckMockLogistics(any());
        }
    }

    // 按测试模式调用普通或模拟物流事件写入入口。
    private ShipmentEventResult invoke(boolean mockLogistics) {
        // 返回按“是否使用模拟物流授权路径”选择通过模拟物流专用授权路径追加物流事件所得结果或按指定来源校验并去重追加物流事件，返回前复验权限所得结果。
        return mockLogistics ? service.appendFromMockLogistics(command) : service.append(command);
    }

    // 断言指定调用返回预期业务异常及错误码。
    private void assertError(boolean mockLogistics, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> invoke(mockLogistics)).isInstanceOfSatisfying(ApiException.class,
                // 断言当前业务值符合场景预期。
                error -> assertThat(error.errorCode()).isEqualTo(code));
    }

    // 选择本测试模式对应的 MALL 或 MOCK_LOGISTICS 来源。
    private String source(boolean mockLogistics) { return mockLogistics ? "MOCK_LOGISTICS" : "MALL"; }
}
