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
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 ParameterizedTest 声明测试及其执行准备。
import org.junit.jupiter.params.ParameterizedTest;
// 使用 ValueSource 声明测试及其执行准备。
import org.junit.jupiter.params.provider.ValueSource;
// 使用 ArgumentCaptor 配置或验证测试依赖替身。
import org.mockito.ArgumentCaptor;
// 引入 DuplicateKeyException，用于数据库唯一键冲突异常，模拟并发写入或重复扣减。
import org.springframework.dao.DuplicateKeyException;

// 验证 ShipmentEventPrecision 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class ShipmentEventPrecisionTests {
    // 准备数据库可存储的毫秒时间样本：按 ISO-8601 文本解析的固定 UTC 时刻。
    private static final Instant MILLISECOND = Instant.parse("2026-10-30T06:00:00.123Z");
    // 准备带纳秒尾数的输入时间样本：按 ISO-8601 文本解析的固定 UTC 时刻。
    private static final Instant NANOSECOND = Instant.parse("2026-10-30T06:00:00.123456789Z");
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

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证去重查询插入和首个响应共用数据库可保存的毫秒时间。
    void lookupInsertAndFirstResponseShareTheSamePersistableMillisecond(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready(mockLogistics);

        // 准备本次处理结果：按测试模式调用普通或模拟物流事件写入入口所得结果。
        var result = invoke(mockLogistics, NANOSECOND);

        // 准备实际插入的记录数：指定业务对象类型的参数捕获器。
        var inserted = ArgumentCaptor.forClass(ShipmentEvent.class);
        // 核验“保存物流事件及其时间来源和顾客可见性”发生预期次数，确认该分支的实际副作用。
        verify(repository).insertShipmentEvent(inserted.capture());
        // 断言物流事件时间已对齐数据库可存储的毫秒精度，并符合时间先后规则。
        assertThat(inserted.getValue().eventTime()).isEqualTo(MILLISECOND);
        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(result.event()).isEqualTo(inserted.getValue());
        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(result.replayed()).isFalse();
        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(result.event().source()).isEqualTo(source(mockLogistics));
        // 在当前参数位置传入核验去重查找使用指定来源和规范化时间，且调用次数正确所得结果。
        verifyLookup(mockLogistics, MILLISECOND, 1);
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证原请求及同毫秒不同纳秒尾数重试只重放同一已存事件。
    void originalRequestAndDifferentFractionsWithinItsMillisecondReplayOneStoredEvent(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready(mockLogistics);
        // 准备第一个请求返回的结果：按测试模式调用普通或模拟物流事件写入入口所得结果。
        var first = invoke(mockLogistics, NANOSECOND);
        // A repository read models the DATETIME(3) value, not the incoming nanoseconds.
        // 准备stored：构造固定发货单与可见性来源的测试物流事件所得结果。
        var stored = event(91, MILLISECOND, source(mockLogistics));
        // 设置测试替身：按时间地点描述可见性与来源查找完全相同的物流事件。
        when(repository.findDuplicateShipmentEvent(19, "TRANSIT", MILLISECOND,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Synthetic depot", "Synthetic parcel update", true, source(mockLogistics)))
                // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                .thenReturn(Optional.of(stored));

        // 准备originalRetry：按测试模式调用普通或模拟物流事件写入入口所得结果。
        var originalRetry = invoke(mockLogistics, NANOSECOND);
        // 准备sameMillisecondRetry：按测试模式调用普通或模拟物流事件写入入口所得结果。
        var sameMillisecondRetry = invoke(mockLogistics, Instant.parse("2026-10-30T06:00:00.123999999Z"));

        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(first.event()).isEqualTo(stored);
        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(originalRetry.event()).isEqualTo(stored);
        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(sameMillisecondRetry.event()).isEqualTo(stored);
        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(originalRetry.replayed()).isTrue();
        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(sameMillisecondRetry.replayed()).isTrue();
        // 核验“保存物流事件及其时间来源和顾客可见性”发生预期次数，确认该分支的实际副作用。
        verify(repository, times(1)).insertShipmentEvent(any());
        // 核验“生成新的业务记录编号”发生预期次数，确认该分支的实际副作用。
        verify(ids, times(1)).nextId();
        // 在当前参数位置传入核验去重查找使用指定来源和规范化时间，且调用次数正确所得结果。
        verifyLookup(mockLogistics, MILLISECOND, 3);
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证已经对齐毫秒的输入时间保持不变。
    void millisecondAlignedInputRemainsUnchanged(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready(mockLogistics);

        // 准备本次处理结果：按测试模式调用普通或模拟物流事件写入入口所得结果。
        var result = invoke(mockLogistics, MILLISECOND);

        // 断言物流事件时间已对齐数据库可存储的毫秒精度，并符合时间先后规则。
        assertThat(result.event().eventTime()).isEqualTo(MILLISECOND);
        // 在当前参数位置传入核验去重查找使用指定来源和规范化时间，且调用次数正确所得结果。
        verifyLookup(mockLogistics, MILLISECOND, 1);
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证截断秒尾小数而不四舍五入到下一秒。
    void endOfSecondFractionIsTruncatedWithoutRoundingIntoTheNextSecond(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready(mockLogistics);
        // 准备incoming：按 ISO-8601 文本解析的固定 UTC 时刻。
        var incoming = Instant.parse("2026-10-30T06:00:00.999999999Z");
        // 准备expected：按 ISO-8601 文本解析的固定 UTC 时刻。
        var expected = Instant.parse("2026-10-30T06:00:00.999Z");

        // 准备本次处理结果：按测试模式调用普通或模拟物流事件写入入口所得结果。
        var result = invoke(mockLogistics, incoming);

        // 断言物流事件时间已对齐数据库可存储的毫秒精度，并符合时间先后规则。
        assertThat(result.event().eventTime()).isEqualTo(expected);
        // 在当前参数位置传入核验去重查找使用指定来源和规范化时间，且调用次数正确所得结果。
        verifyLookup(mockLogistics, expected, 1);
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证同一已存毫秒内的新事件不会被误判为时间倒退。
    void distinctEventWithinTheLatestStoredMillisecondDoesNotMoveBackwards(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready(mockLogistics);
        // 设置测试替身：读取该发货单时间最新的物流事件。
        when(repository.findLatestShipmentEvent(19))
                // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                .thenReturn(Optional.of(previousEvent(source(mockLogistics))));

        // 准备本次处理结果：按测试模式调用普通或模拟物流事件写入入口所得结果。
        var result = invoke(mockLogistics, Instant.parse("2026-10-30T06:00:00.123000001Z"));

        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(result.replayed()).isFalse();
        // 断言物流事件时间已对齐数据库可存储的毫秒精度，并符合时间先后规则。
        assertThat(result.event().eventTime()).isEqualTo(MILLISECOND);
        // 核验“保存物流事件及其时间来源和顾客可见性”发生预期次数，确认该分支的实际副作用。
        verify(repository).insertShipmentEvent(result.event());
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证落在前一毫秒的小数时间仍被时序校验拒绝。
    void fractionInPreviousMillisecondStillFailsChronologicalValidation(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready(mockLogistics);
        // 设置测试替身：读取该发货单时间最新的物流事件。
        when(repository.findLatestShipmentEvent(19))
                // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                .thenReturn(Optional.of(previousEvent(source(mockLogistics))));

        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> invoke(mockLogistics, Instant.parse("2026-10-30T06:00:00.122999999Z")))
                // 同时检查异常类型及其内部错误字段。
                .isInstanceOfSatisfying(ApiException.class,
                        // 断言当前业务值符合场景预期。
                        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.BUSINESS_RULE_VIOLATION));

        // 在当前参数位置传入核验去重查找使用指定来源和规范化时间，且调用次数正确所得结果。
        verifyLookup(mockLogistics, Instant.parse("2026-10-30T06:00:00.122Z"), 1);
        // 核验“保存物流事件及其时间来源和顾客可见性”从未发生，确认该分支的实际副作用。
        verify(repository, never()).insertShipmentEvent(any());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(ids);
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证唯一键竞争后的重查使用同一规范化毫秒时间。
    void duplicateKeyFallbackUsesTheSameCanonicalTimestamp(boolean mockLogistics) {
        // 在当前参数位置传入验证读取业务记录y所得结果。
        ready(mockLogistics);
        // 准备此前已存在的记录或结果：构造固定发货单与可见性来源的测试物流事件所得结果。
        var existing = event(91, MILLISECOND, source(mockLogistics));
        // 设置测试替身：按时间地点描述可见性与来源查找完全相同的物流事件。
        when(repository.findDuplicateShipmentEvent(19, "TRANSIT", MILLISECOND,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Synthetic depot", "Synthetic parcel update", true, source(mockLogistics)))
                // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                .thenReturn(Optional.empty(), Optional.of(existing));
        // 让指定依赖在调用时抛出异常，验证业务错误转换和事务回滚。
        doThrow(new DuplicateKeyException("Synthetic event ID collision."))
                // 把前面声明的回调或异常绑定到此依赖方法。
                .when(repository).insertShipmentEvent(any());

        // 准备本次处理结果：按测试模式调用普通或模拟物流事件写入入口所得结果。
        var result = invoke(mockLogistics, NANOSECOND);

        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(result.replayed()).isTrue();
        // 断言构造固定发货单与可见性来源的测试物流事件所得结果符合本场景期望。
        assertThat(result.event()).isEqualTo(existing);
        // 在当前参数位置传入核验去重查找使用指定来源和规范化时间，且调用次数正确所得结果。
        verifyLookup(mockLogistics, MILLISECOND, 2);
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest
    // 提供参数化测试所需的多组基本类型输入。
    @ValueSource(booleans = {false, true})
    // 验证缺少事件时间时在授权和持久化前拒绝请求。
    void nullTimeIsRejectedBeforeAuthorizationOrPersistence(boolean mockLogistics) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> invoke(mockLogistics, null))
                // 同时检查异常类型及其内部错误字段。
                .isInstanceOfSatisfying(ApiException.class,
                        // 断言当前业务值符合场景预期。
                        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));

        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, warehouses, ids, authorization);
    }

    // 验证读取业务记录y。
    private void ready(boolean mockLogistics) {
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
        when(repository.lockShipment(19)).thenReturn(Optional.of(new LockedShipment(19, 23, 31, "SHIPPED", 1)));
        // 设置测试替身：读取该发货单时间最新的物流事件，返回构造没有商品条目的购物车快照所得结果。
        when(repository.findLatestShipmentEvent(anyLong())).thenReturn(Optional.empty());
        // 按调用顺序提供固定业务编号，便于核对本次写入的订单库存和事件关系。
        when(ids.nextId()).thenReturn(91L);
    }

    // 按测试模式调用普通或模拟物流事件写入入口。
    private ShipmentEventResult invoke(boolean mockLogistics, Instant eventTime) {
        // 创建本次写操作的业务参数：封装追加物流事件的发货单类型时间地点说明和可见性。
        var command = new AppendShipmentEventCommand("19", "TRANSIT", eventTime,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Synthetic depot", "Synthetic parcel update", true);
        // 返回按“是否使用模拟物流授权路径”选择通过模拟物流专用授权路径追加物流事件所得结果或按指定来源校验并去重追加物流事件，返回前复验权限所得结果。
        return mockLogistics ? service.appendFromMockLogistics(command) : service.append(command);
    }

    // 核验去重查找使用指定来源和规范化时间，且调用次数正确。
    private void verifyLookup(boolean mockLogistics, Instant eventTime, int count) {
        // 核验“按时间地点描述可见性与来源查找完全相同的物流事件”发生预期次数，确认该分支的实际副作用。
        verify(repository, times(count)).findDuplicateShipmentEvent(19, "TRANSIT", eventTime,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Synthetic depot", "Synthetic parcel update", true, source(mockLogistics));
    }

    // 构造固定发货单与可见性来源的测试物流事件。
    private static ShipmentEvent event(long id, Instant eventTime, String source) {
        // 组装并返回带来源时间地点描述与顾客可见性的物流事件。
        return new ShipmentEvent(id, 19, "TRANSIT", eventTime,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Synthetic depot", "Synthetic parcel update", true, source);
    }

    // 构造用于时间先后比较的已有物流事件。
    private static ShipmentEvent previousEvent(String source) {
        // 组装并返回带来源时间地点描述与顾客可见性的物流事件。
        return new ShipmentEvent(90, 19, "SHIPPED", MILLISECOND,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Synthetic dispatch", "Synthetic parcel dispatched", true, source);
    }

    // 选择本测试模式对应的 MALL 或 MOCK_LOGISTICS 来源。
    private static String source(boolean mockLogistics) {
        // 返回按“是否使用模拟物流授权路径”选择固定文本“MOCK_LOGISTICS”或固定文本“MALL”。
        return mockLogistics ? "MOCK_LOGISTICS" : "MALL";
    }
}
