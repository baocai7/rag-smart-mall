// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 引入 FulfillmentIdGenerator，用于为履约持久化记录提供全局编号的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
// 引入 FulfillmentClaimRepository，用于定义仓库范围校验、待履约预占查询和认领发货单写入的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
// 引入 FulfillmentShipmentRepository，用于定义发货单与库存锁定、库存扣减、明细已发数量与物流事件读写的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
// 引入 InventoryDeduction，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.InventoryDeduction;
// 引入 LockedInventory，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.LockedInventory;
// 引入 ShipmentEvent，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentEvent;
// 引入 ShipmentLine，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentLine;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 TraceContext，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator，用于生成符合链路追踪格式的编号。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 OrderActionResult，用于封装订单操作后的状态版本原因时间及重放标记。
import com.example.smartmall.trade.application.OrderActionResult;
// 引入 OrderLifecycleService，用于协调取消确认收货拣货发货和超时取消，维护订单状态日志与预占释放。
import com.example.smartmall.trade.application.OrderLifecycleService;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 引入 ArrayList，用于按顺序收集测试请求或业务明细的列表。
import java.util.ArrayList;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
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
// 锁定订单发货单及库存，原子扣减库存并记录运单，最后一组发出时推进订单。
public class FulfillmentShipmentService {

    // 保存本模块持久化访问接口依赖或数据，供本类方法复用。
    private final FulfillmentShipmentRepository repository;
    // 保存校验仓库访问范围的仓储依赖或数据，供本类方法复用。
    private final FulfillmentClaimRepository accessRepository;
    // 保存业务记录编号生成器依赖或数据，供本类方法复用。
    private final FulfillmentIdGenerator idGenerator;
    // 保存链路追踪编号生成器依赖或数据，供本类方法复用。
    private final TraceIdGenerator traceIdGenerator;
    // 保存当前权限与仓库范围复验服务依赖或数据，供本类方法复用。
    private final FulfillmentManagementAuthorization authorization;
    // 保存订单状态与库存释放服务依赖或数据，供本类方法复用。
    private final OrderLifecycleService orderLifecycleService;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public FulfillmentShipmentService(
            // 声明本模块持久化访问接口。
            FulfillmentShipmentRepository repository,
            // 声明校验仓库访问范围的仓储。
            FulfillmentClaimRepository accessRepository,
            // 声明业务记录编号生成器。
            FulfillmentIdGenerator idGenerator,
            // 声明链路追踪编号生成器。
            TraceIdGenerator traceIdGenerator,
            // 声明当前权限与仓库范围复验服务。
            FulfillmentManagementAuthorization authorization,
            // 声明订单状态与库存释放服务。
            OrderLifecycleService orderLifecycleService) {
        // 保存构造注入的本模块持久化访问接口，供后续业务步骤复用。
        this.repository = repository;
        // 保存构造注入的校验仓库访问范围的仓储，供后续业务步骤复用。
        this.accessRepository = accessRepository;
        // 保存构造注入的业务记录编号生成器，供后续业务步骤复用。
        this.idGenerator = idGenerator;
        // 保存构造注入的链路追踪编号生成器，供后续业务步骤复用。
        this.traceIdGenerator = traceIdGenerator;
        // 保存构造注入的当前权限与仓库范围复验服务，供后续业务步骤复用。
        this.authorization = authorization;
        // 保存构造注入的订单状态与库存释放服务，供后续业务步骤复用。
        this.orderLifecycleService = orderLifecycleService;
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 校验仓库与版本后扣减库存，保存发货信息，全部发完时推进订单状态。
    public FulfillmentShipmentView ship(ShipFulfillmentCommand command) {
        // 准备发货单编号：把外部编号解析为正整数并统一报告参数错误所得结果。
        long shipmentId = positiveId(command.shipmentId(), "shipmentId");
        // 准备调用方期望的数据版本号：要求非负且可安全递增的版本号所得结果。
        int expectedVersion = requireVersion(command.version());
        // 准备承运商编码：校验必填文本并限制规范化后的长度所得结果。
        String carrierCode = requireText(
                // 按调用顺序传入本次写操作的业务参数中的承运商编码、固定文本“carrierCode”、去除大小写差异后的大写业务编码。
                command.carrierCode(), "carrierCode", 32).toUpperCase(Locale.ROOT);
        // 准备承运商名称：校验必填文本并限制规范化后的长度所得结果。
        String carrierName = requireText(command.carrierName(), "carrierName", 64);
        // 准备物流运单号：校验必填文本并限制规范化后的长度所得结果。
        String trackingNo = requireText(command.trackingNo(), "trackingNo", 64);
        // 声明本次鉴权得到的仓库访问范围。
        WarehouseAccessScope scope;
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次鉴权得到的仓库访问范围：读取当前数据库授权，取得可访问的仓库范围所得结果。
            scope = authorization.requireCurrentScope();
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
            authorization.recheck(scope);
            // 当前范围内未找到资源，抛出未找到错误。
            throw notFound("Shipment was not found.");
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

        // 准备锁定后的订单状态与版本：锁定拣货中订单以协调仓库发货所得结果。
        OrderActionResult lockedOrder = orderLifecycleService.lockForShippingByStaff(
                // 在当前参数位置传入发货单所属订单与仓库信息中的订单编号。
                reference.orderId());
        // 准备发货单数据：锁定发货单并读取当前状态和版本所得结果。
        var shipment = repository.lockShipment(shipmentId).orElse(null);
        // 发货单数据未找到或未提供时进入错误或缺省处理。
        if (shipment == null) {
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            authorization.recheck(scope);
            // 当前范围内未找到资源，抛出未找到错误。
            throw notFound("Shipment was not found.");
        }
        // 版本或状态已不符合调用方预期时拒绝过期操作，避免覆盖并发修改。
        if (!"PICKING".equals(shipment.status()) || shipment.version() != expectedVersion) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Shipment state or version changed before shipping.");
        }
        // 准备商品明细集合：读取发货单商品并按规格顺序排列所得结果。
        List<ShipmentLine> lines = repository.findShipmentLines(shipmentId);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (lines.isEmpty()) {
            // 库存数量或事件时间违反业务规则，抛出业务约束错误。
            throw businessRule("Shipment does not contain any items.");
        }

        // 准备本次操作的链路追踪编号：优先复用格式合格的当前链路号，否则生成新编号所得结果。
        String traceId = currentTraceId();
        // 初始化发货造成的库存变更列表，用于按顺序收集本次数据。
        List<FulfillmentShipmentView.InventoryChange> changes = new ArrayList<>();
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 逐项处理商品明细集合，每次取出一个当前商品明细。
            for (ShipmentLine line : lines) {
                // 准备库存余额数据：锁定指定仓库和规格的库存余额所得结果。
                LockedInventory inventory = repository.lockInventory(
                                // 按调用顺序传入发货单数据中的仓库编号、当前商品明细中的规格商品编号。
                                shipment.warehouseId(), line.skuId())
                        // 缺少所需数据时抛出对应业务异常，停止继续处理。
                        .orElseThrow(() -> businessRule(
                                // 传入本分支使用的固定文本说明或测试载荷片段。
                                "Inventory balance is missing for a shipment item."));
                // 库存数量无法覆盖预占或本次发货，或调整值越界时拒绝变更。
                if (inventory.onHandQuantity() < line.quantity()
                        // 同时要求当前库存预占量能够覆盖这条明细的发货数量。
                        || inventory.reservedQuantity() < line.quantity()) {
                    // 库存数量或事件时间违反业务规则，抛出业务约束错误。
                    throw businessRule(
                            // 传入本分支使用的固定文本说明或测试载荷片段。
                            "On-hand and reserved inventory must cover the shipment quantity.");
                }
                // 使用“按版本条件同时扣减发货数量对应的现存量和预占量”的判断结果决定是否进入下方错误分支。
                if (!repository.deductInventory(
                        // 使用锁定库存编号与版本执行本行数量扣减，后续检查是否恰好更新一行。
                        inventory.id(), inventory.version(), line.quantity())) {
                    // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                    throw conflict("Inventory version changed before shipping.");
                }
                // 记录发货同时扣减现存量和预占量的审计流水。
                repository.insertInventoryDeduction(new InventoryDeduction(
                        // 生成新的业务记录编号。
                        idGenerator.nextId(),
                        // 在当前参数位置传入库存余额数据中的记录编号。
                        inventory.id(),
                        // 在当前参数位置传入库存余额数据中的仓库编号。
                        inventory.warehouseId(),
                        // 在当前参数位置传入库存余额数据中的规格商品编号。
                        inventory.skuId(),
                        // 在当前参数位置传入发货单数据中的订单编号。
                        shipment.orderId(),
                        // 在当前参数位置传入当前商品明细中的本行商品数量。
                        line.quantity(),
                        // 在当前参数位置传入库存余额数据中的现存库存数量。
                        inventory.onHandQuantity(),
                        // 在当前参数位置传入库存余额数据中的预占库存数量。
                        inventory.reservedQuantity(),
                        // 在当前参数位置传入本次鉴权得到的仓库访问范围中的用户编号。
                        scope.userId(),
                        // 在当前参数位置传入本次操作的链路追踪编号。
                        traceId,
                        // 按发货单与库存记录生成扣减幂等键。
                        inventoryKey(shipment.id(), inventory.id())));
                // 累加已发货数量不能超出原订单数量，更新失败时按业务约束错误中止。
                if (!repository.addShippedQuantity(line.orderItemId(), line.quantity())) {
                    // 库存数量或事件时间违反业务规则，抛出业务约束错误。
                    throw businessRule("Order item shipped quantity would exceed ordered quantity.");
                }
                // 向发货造成的库存变更列表收集封装发货时单规格库存数量前后值和新版本。
                changes.add(new FulfillmentShipmentView.InventoryChange(
                        // 在当前参数位置传入库存余额数据中的规格商品编号。
                        inventory.skuId(),
                        // 在当前参数位置传入当前商品明细中的本行商品数量。
                        line.quantity(),
                        // 在当前参数位置传入库存余额数据中的现存库存数量。
                        inventory.onHandQuantity(),
                        // 在当前参数位置传入库存余额数据中的现存库存数量减当前商品明细中的本行商品数量。
                        inventory.onHandQuantity() - line.quantity(),
                        // 在当前参数位置传入库存余额数据中的预占库存数量。
                        inventory.reservedQuantity(),
                        // 在当前参数位置传入库存余额数据中的预占库存数量减当前商品明细中的本行商品数量。
                        inventory.reservedQuantity() - line.quantity(),
                        // 在当前参数位置传入库存余额数据中的数据版本号加1 这一固定数值。
                        inventory.version() + 1));
            }

            // 准备交付承运商时间：当前 UTC 时刻。
            Instant shippedAt = Instant.now();
            // 使用“按状态和版本条件保存运单资料并标记已发货”的判断结果决定是否进入下方错误分支。
            if (!repository.markShipmentShipped(
                    // 按调用顺序传入发货单数据中的记录编号、调用方期望的数据版本号、承运商编码、承运商名称。
                    shipment.id(), expectedVersion, carrierCode, carrierName,
                    // 按调用顺序传入物流运单号、交付承运商时间。
                    trackingNo, shippedAt)) {
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Shipment state or version changed before shipping.");
            }
            // 保存物流事件及其时间来源和顾客可见性。
            repository.insertShipmentEvent(new ShipmentEvent(
                    // 生成新的业务记录编号。
                    idGenerator.nextId(),
                    // 在当前参数位置传入发货单数据中的记录编号。
                    shipment.id(),
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "SHIPPED",
                    // 在当前参数位置传入交付承运商时间。
                    shippedAt,
                    // 在当前参数位置传入空值。
                    null,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Shipment handed to " + carrierName,
                    // 在当前参数位置传入真。
                    true,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "MALL"));

            // 准备订单数据：锁定后的订单状态与版本。
            OrderActionResult order = lockedOrder;
            // 仅当整个订单已经没有未处理预占时，才将订单从拣货中推进为已发货。
            if (!repository.hasOutstandingReservations(shipment.orderId())) {
                // 准备订单数据：订单全部仓库履约完毕后按版本推进为已发货所得结果。
                order = orderLifecycleService.markShippedByStaff(
                        // 按调用顺序传入本次鉴权得到的仓库访问范围中的用户编号、发货单数据中的订单编号、锁定后的订单状态与版本中的数据版本号。
                        scope.userId(), shipment.orderId(), lockedOrder.version());
            }
            // 准备复验后的最新仓库范围：在返回或写入边界重新确认身份与实时授权。
            WarehouseAccessScope currentScope = authorization.recheck(scope);
            // 发货全部写入后复验当前仓库仍可访问，仓库授权变化时回滚本事务。
            if (!accessRepository.canAccessWarehouse(currentScope, shipment.warehouseId())) {
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(
                        // 在当前参数位置传入当前身份或权限无权访问。
                        ErrorCode.ACCESS_DENIED,
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "Shipment warehouse is outside the current account scope.");
            }
            // 组装并返回发货结果及各规格库存数量前后值的展示结果。
            return new FulfillmentShipmentView(
                    // 在当前参数位置传入发货单数据中的记录编号。
                    shipment.id(),
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "SHIPPED",
                    // 返回本次成功变更后的新版本号，下一次修改必须基于此版本。
                    expectedVersion + 1,
                    // 在当前参数位置传入发货单数据中的订单编号。
                    shipment.orderId(),
                    // 在当前参数位置传入订单数据中的当前状态。
                    order.status(),
                    // 在当前参数位置传入订单数据中的数据版本号。
                    order.version(),
                    // 在当前参数位置传入发货单数据中的仓库编号。
                    shipment.warehouseId(),
                    // 在当前参数位置传入承运商编码。
                    carrierCode,
                    // 在当前参数位置传入承运商名称。
                    carrierName,
                    // 在当前参数位置传入物流运单号。
                    trackingNo,
                    // 在当前参数位置传入交付承运商时间。
                    shippedAt,
                    // 在当前参数位置传入发货造成的库存变更列表。
                    changes);
        // 捕获数据库唯一键竞争；此处按流程重查匹配幂等记录或返回业务冲突。
        } catch (DuplicateKeyException exception) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Tracking number or shipment deduction was already used.");
        }
    }

    // 把外部编号解析为正整数并统一报告参数错误。
    private long positiveId(String value, String field) {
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
            throw new ApiException(
                    // 在当前参数位置传入参数格式或边界校验失败。
                    ErrorCode.VALIDATION_FAILED,
                    // 将具体字段名加入正整数校验错误，便于调用方定位不合格的编号。
                    field + " must be a positive integer.");
        }
    }

    // 要求非负且可安全递增的版本号。
    private int requireVersion(Integer value) {
        // 版本号必须为非负数且不能达到 int 上限，以便本次写入后安全递增。
        if (value == null || value < 0 || value == Integer.MAX_VALUE) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入参数格式或边界校验失败。
                    ErrorCode.VALIDATION_FAILED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "version must be an integer between 0 and 2147483646.");
        }
        // 返回待处理的输入值。
        return value;
    }

    // 校验必填文本并限制规范化后的长度。
    private String requireText(String value, String field, int maximum) {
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

    // 优先复用格式合格的当前链路号，否则生成新编号。
    private String currentTraceId() {
        // 返回优先复用格式合格的当前链路号，否则生成新编号所得结果。
        return TraceContext.currentTraceId()
                // 仅保留满足此处业务条件的元素。
                .filter(value -> value.length() == 26)
                // 没有当前值时按此回调生成替代值。
                .orElseGet(traceIdGenerator::next);
    }

    // 按发货单与库存记录生成扣减幂等键。
    private static String inventoryKey(long shipmentId, long inventoryId) {
        // 返回固定文本“SHIP:”加编号的无符号文本，避免前端直接接收大整数加固定文本“:”。
        return "SHIP:" + Long.toUnsignedString(shipmentId, 36) + ":"
                // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数。
                + Long.toUnsignedString(inventoryId, 36);
    }

    // 构造业务资源不存在或不属于当前访问范围的未找到错误。
    private static ApiException notFound(String message) {
        // 返回资源未找到异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    // 构造状态版本或幂等请求不一致的业务冲突错误。
    private static ApiException conflict(String message) {
        // 返回业务状态冲突异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    // 构造数量库存或时序等业务约束被违反的错误。
    private static ApiException businessRule(String message) {
        // 返回对应业务异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }
}
