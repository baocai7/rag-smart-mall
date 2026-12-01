// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 引入 FulfillmentClaimRepository，用于定义仓库范围校验、待履约预占查询和认领发货单写入的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
// 引入 FulfillmentIdGenerator，用于为履约持久化记录提供全局编号的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
// 引入 FulfillmentShipmentRepository，用于定义发货单与库存锁定、库存扣减、明细已发数量与物流事件读写的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
// 引入 ShipmentEvent，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentEvent;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 ChronoUnit 表示或计算业务时间。
import java.time.temporal.ChronoUnit;
// 使用 Locale 保存集合可选结果或处理编码。
import java.util.Locale;
// 引入 DuplicateKeyException，用于数据库唯一键冲突异常，模拟并发写入或重复扣减。
import org.springframework.dao.DuplicateKeyException;
// 引入 Service，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Service;
// 使用 TransactionException 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionException;
// 使用 Isolation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Isolation;
// 使用 Propagation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Propagation;
// 使用 Transactional 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Transactional;

// 将业务编排服务交给 Spring 容器管理。
@Service
// 规范化物流事件时间，按事件内容去重，覆盖新增与重放路径的最终权限复验。
public class ShipmentEventService {

    // 保存本模块持久化访问接口依赖或数据，供本类方法复用。
    private final FulfillmentShipmentRepository repository;
    // 保存校验仓库访问范围的仓储依赖或数据，供本类方法复用。
    private final FulfillmentClaimRepository accessRepository;
    // 保存业务记录编号生成器依赖或数据，供本类方法复用。
    private final FulfillmentIdGenerator idGenerator;
    // 保存当前权限与仓库范围复验服务依赖或数据，供本类方法复用。
    private final FulfillmentManagementAuthorization authorization;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public ShipmentEventService(
            // 声明本模块持久化访问接口。
            FulfillmentShipmentRepository repository,
            // 声明校验仓库访问范围的仓储。
            FulfillmentClaimRepository accessRepository,
            // 声明业务记录编号生成器。
            FulfillmentIdGenerator idGenerator,
            // 声明当前权限与仓库范围复验服务。
            FulfillmentManagementAuthorization authorization) {
        // 保存构造注入的本模块持久化访问接口，供后续业务步骤复用。
        this.repository = repository;
        // 保存构造注入的校验仓库访问范围的仓储，供后续业务步骤复用。
        this.accessRepository = accessRepository;
        // 保存构造注入的业务记录编号生成器，供后续业务步骤复用。
        this.idGenerator = idGenerator;
        // 保存构造注入的当前权限与仓库范围复验服务，供后续业务步骤复用。
        this.authorization = authorization;
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 按指定来源校验并去重追加物流事件，返回前复验权限。
    public ShipmentEventResult append(AppendShipmentEventCommand command) {
        // 返回按指定来源校验并去重追加物流事件，返回前复验权限所得结果。
        return append(command, "MALL");
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 通过模拟物流专用授权路径追加物流事件。
    public ShipmentEventResult appendFromMockLogistics(AppendShipmentEventCommand command) {
        // 返回按指定来源校验并去重追加物流事件，返回前复验权限所得结果。
        return append(command, "MOCK_LOGISTICS");
    }

    // 按指定来源校验并去重追加物流事件，返回前复验权限。
    private ShipmentEventResult append(
            // 按调用顺序传入本次写操作的业务参数、事件来源标识。
            AppendShipmentEventCommand command, String source) {
        // 准备发货单编号：把外部编号解析为正整数并统一报告参数错误所得结果。
        long shipmentId = positiveId(command.shipmentId(), "shipmentId");
        // 准备物流事件类型：将物流事件类型规范成大写并限制为受支持类型所得结果。
        String eventType = normalizedEventType(command.eventType());
        // 准备物流事件发生时间：要求事件时间非空并截断到数据库可存储的毫秒精度所得结果。
        Instant eventTime = requireEventTime(command.eventTime());
        // 准备物流事件发生地点：将空白可选文本转为空值，其余文本按长度规则校验所得结果。
        String location = normalizeOptional(command.location(), "location", 255);
        // 准备业务补充说明：校验必填文本并限制规范化后的长度所得结果。
        String description = requireText(command.description(), "description", 500);
        // 声明本次鉴权得到的仓库访问范围。
        WarehouseAccessScope scope;
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次鉴权得到的仓库访问范围：比较记录各业务字段，字节数组按内容比较所得结果。
            scope = "MOCK_LOGISTICS".equals(source)
                    // 按当前表达式继续组合按模拟物流入口要求取得当前仓库访问范围所得结果。
                    ? authorization.requireMockLogisticsScope()
                    // 按当前表达式继续组合读取当前数据库授权，取得可访问的仓库范围所得结果。
                    : authorization.requireCurrentScope();
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (TransactionException exception) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Fulfillment authorization is temporarily unavailable.");
        }

        // 准备发货单所属订单与仓库信息：读取发货单所属订单与仓库供权限校验所得结果。
        var reference = repository.findShipment(shipmentId).orElse(null);
        // 发货单所属订单与仓库信息未找到或未提供时进入错误或缺省处理。
        if (reference == null) {
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(scope, source);
            // 发货单不存在，抛出未找到错误。
            throw missing();
        }
        // 当前仓库不在实时授权范围或已停用时拒绝，阻止跨仓访问。
        if (!accessRepository.canAccessWarehouse(scope, reference.warehouseId())) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入当前身份或权限无权访问。
                    ErrorCode.ACCESS_DENIED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Shipment warehouse is outside the current account scope.");
        }

        // 准备已取得的锁或锁定记录：锁定发货单并读取当前状态和版本所得结果。
        var locked = repository.lockShipment(shipmentId).orElse(null);
        // 已取得的锁或锁定记录未找到或未提供时进入错误或缺省处理。
        if (locked == null) {
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(scope, source);
            // 发货单不存在，抛出未找到错误。
            throw missing();
        }
        // 当比较记录各业务字段，字节数组按内容比较所得结果时处理此分支。
        if ("CREATED".equals(locked.status())) {
            // 库存数量或事件时间违反业务规则，抛出业务约束错误。
            throw businessRule("Shipment must be claimed before adding logistics events.");
        }

        // 准备完全相同的物流事件查询结果：按时间地点描述可见性与来源查找完全相同的物流事件所得结果。
        var duplicate = repository.findDuplicateShipmentEvent(
                // 按调用顺序传入发货单编号、物流事件类型、物流事件发生时间、物流事件发生地点、业务补充说明、本次写操作的业务参数中的物流事件是否向顾客展示。
                shipmentId, eventType, eventTime, location, description, command.visibleToUser(),
                // 在当前参数位置传入事件来源标识。
                source);
        // 已找到完全相同事件时优先重放原记录；仍须经过返回前的权限及仓库复验。
        if (duplicate.isPresent()) {
            // 返回按本操作的实时数据库权限确认当前操作者。
            return authorizedResult(scope, locked.warehouseId(), source, duplicate.get(), true);
        }
        // 读取该发货单时间最新的物流事件。
        repository.findLatestShipmentEvent(shipmentId).ifPresent(latest -> {
            // 规范成毫秒精度后仍早于最新事件时拒绝，防止新增物流轨迹时间倒退。
            if (eventTime.isBefore(latest.eventTime())) {
                // 库存数量或事件时间违反业务规则，抛出业务约束错误。
                throw businessRule("eventTime must not be earlier than the latest shipment event.");
            }
        });

        // 创建本次事件数据：封装带来源时间地点描述与顾客可见性的物流事件。
        ShipmentEvent event = new ShipmentEvent(
                // 按调用顺序传入生成新的业务记录编号所得结果、发货单编号、物流事件类型、物流事件发生时间、物流事件发生地点、业务补充说明。
                idGenerator.nextId(), shipmentId, eventType, eventTime, location, description,
                // 按调用顺序传入本次写操作的业务参数中的物流事件是否向顾客展示、事件来源标识。
                command.visibleToUser(), source);
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 保存物流事件及其时间来源和顾客可见性。
            repository.insertShipmentEvent(event);
        // 捕获数据库唯一键竞争；此处按流程重查匹配幂等记录或返回业务冲突。
        } catch (DuplicateKeyException exception) {
            // 准备此前已存在的记录或结果：按时间地点描述可见性与来源查找完全相同的物流事件所得结果。
            var existing = repository.findDuplicateShipmentEvent(
                            // 按调用顺序传入发货单编号、物流事件类型、物流事件发生时间、物流事件发生地点、业务补充说明。
                            shipmentId, eventType, eventTime, location, description,
                            // 按调用顺序传入本次写操作的业务参数中的物流事件是否向顾客展示、事件来源标识。
                            command.visibleToUser(), source)
                    // 缺少所需数据时抛出对应业务异常，停止继续处理。
                    .orElseThrow(() -> exception);
            // 返回按本操作的实时数据库权限确认当前操作者。
            return authorizedResult(scope, locked.warehouseId(), source, existing, true);
        }
        // 返回按本操作的实时数据库权限确认当前操作者。
        return authorizedResult(scope, locked.warehouseId(), source, event, false);
    }

    // 按本次业务操作所需的数据库权限确认当前操作者。
    private ShipmentEventResult authorizedResult(WarehouseAccessScope admitted, long warehouseId,
            // 按调用顺序传入事件来源标识、本次事件数据、是否重放此前的处理结果。
            String source, ShipmentEvent event, boolean replayed) {
        // 准备当前读取或复验得到的值：比较记录各业务字段，字节数组按内容比较所得结果。
        WarehouseAccessScope current = "MOCK_LOGISTICS".equals(source)
                // 按当前表达式继续组合在返回或写入边界重新确认身份与实时授权。
                ? authorization.recheckMockLogistics(admitted)
                // 按当前表达式继续组合在返回或写入边界重新确认身份与实时授权。
                : authorization.recheck(admitted);
        // 当前仓库不在实时授权范围或已停用时拒绝，阻止跨仓访问。
        if (!accessRepository.canAccessWarehouse(current, warehouseId)) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.ACCESS_DENIED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Shipment warehouse is outside the current account scope.");
        }
        // 组装并返回物流事件记录和幂等重放标记。
        return new ShipmentEventResult(event, replayed);
    }

    // 将物流事件类型规范成大写并限制为受支持类型。
    private static String normalizedEventType(String value) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "eventType is required.");
        }
        // 准备规范化后的输入值：输入文本清除首尾空白后的值。
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        // 当不满足“输入文本是否符合允许事件类型或编号格式的判断”时处理此分支。
        if (!normalized.matches("PICKED|SHIPPED|TRANSIT|DELIVERED|EXCEPTION")) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "eventType is not supported.");
        }
        // 返回规范化后的输入值。
        return normalized;
    }

    // 要求事件时间非空并截断到数据库可存储的毫秒精度。
    private static Instant requireEventTime(Instant value) {
        // 待处理的输入值未找到或未提供时进入错误或缺省处理。
        if (value == null) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "eventTime is required.");
        }
        // Use the same precision as event_time DATETIME(3) for lookup, ordering and response.
        // 截断到数据库 DATETIME(3) 的毫秒精度，使去重查询落库排序和响应使用同一时间。
        return value.truncatedTo(ChronoUnit.MILLIS);
    }

    // 将空白可选文本转为空值，其余文本按长度规则校验。
    private static String normalizeOptional(String value, String field, int maximum) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        }
        // 返回校验必填文本并限制规范化后的长度所得结果。
        return requireText(value, field, maximum);
    }

    // 校验必填文本并限制规范化后的长度。
    private static String requireText(String value, String field, int maximum) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, field + " is required.");
        }
        // 准备规范化后的输入值：输入文本清除首尾空白后的值。
        String normalized = value.trim();
        // 当当前文本或字节数组的长度大于允许的上限时处理此分支。
        if (normalized.length() > maximum) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入参数格式或边界校验失败。
                    ErrorCode.VALIDATION_FAILED,
                    // 将字段名与允许最大长度加入参数错误说明。
                    field + " must contain at most " + maximum + " characters.");
        }
        // 返回规范化后的输入值。
        return normalized;
    }

    // 把外部编号解析为正整数并统一报告参数错误。
    private static long positiveId(String value, String field) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备记录编号：输入文本清除首尾空白后的值。
            long id = Long.parseLong(value.trim());
            // 当记录编号不超过0 这一固定数值时处理此分支。
            if (id <= 0) {
                // 把零值负值或超界值转入统一的参数格式错误处理。
                throw new NumberFormatException();
            }
            // 返回记录编号。
            return id;
        // 捕获 RuntimeException exception，按该业务入口的失败语义处理。
        } catch (RuntimeException exception) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    // 将具体字段名加入正整数校验错误，便于调用方定位不合格的编号。
                    field + " must be a positive integer.");
        }
    }

    // 在本次操作边界重新校验当前身份和对应权限，身份变化或撤权时抛错。
    private void recheck(WarehouseAccessScope scope, String source) {
        // 当比较记录各业务字段，字节数组按内容比较所得结果时处理此分支。
        if ("MOCK_LOGISTICS".equals(source)) {
            // 再次按模拟物流权限要求复验当前访问范围。
            authorization.recheckMockLogistics(scope);
        // 前一条件未满足时处理对应的另一种业务情况。
        } else {
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            authorization.recheck(scope);
        }
    }

    // 构造发货单未找到错误。
    private static ApiException missing() {
        // 返回资源未找到异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Shipment was not found.");
    }

    // 构造数量库存或时序等业务约束被违反的错误。
    private static ApiException businessRule(String message) {
        // 返回对应业务异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
