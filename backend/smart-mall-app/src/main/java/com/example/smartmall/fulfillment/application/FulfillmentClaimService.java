// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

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
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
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
// 在实时仓库授权下认领订单预占分组，生成发货单并推进订单拣货状态。
public class FulfillmentClaimService {

    // 保存本模块持久化访问接口依赖或数据，供本类方法复用。
    private final FulfillmentClaimRepository repository;
    // 保存业务记录编号生成器依赖或数据，供本类方法复用。
    private final FulfillmentIdGenerator idGenerator;
    // 保存当前权限与仓库范围复验服务依赖或数据，供本类方法复用。
    private final FulfillmentManagementAuthorization authorization;
    // 保存订单状态与库存释放服务依赖或数据，供本类方法复用。
    private final OrderLifecycleService orderLifecycleService;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public FulfillmentClaimService(
            // 声明本模块持久化访问接口。
            FulfillmentClaimRepository repository,
            // 声明业务记录编号生成器。
            FulfillmentIdGenerator idGenerator,
            // 声明当前权限与仓库范围复验服务。
            FulfillmentManagementAuthorization authorization,
            // 声明订单状态与库存释放服务。
            OrderLifecycleService orderLifecycleService) {
        // 保存构造注入的本模块持久化访问接口，供后续业务步骤复用。
        this.repository = repository;
        // 保存构造注入的业务记录编号生成器，供后续业务步骤复用。
        this.idGenerator = idGenerator;
        // 保存构造注入的当前权限与仓库范围复验服务，供后续业务步骤复用。
        this.authorization = authorization;
        // 保存构造注入的订单状态与库存释放服务，供后续业务步骤复用。
        this.orderLifecycleService = orderLifecycleService;
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 校验仓库授权并认领订单预占分组，建立拣货发货单。
    public FulfillmentClaimView claim(String orderIdValue, String warehouseIdValue) {
        // 准备订单编号：把外部编号解析为正整数并统一报告参数错误所得结果。
        long orderId = positiveId(orderIdValue, "orderId");
        // 准备仓库编号：把外部编号解析为正整数并统一报告参数错误所得结果。
        long warehouseId = positiveId(warehouseIdValue, "warehouseId");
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
        // 当前数据库授权检查未通过时拒绝操作，不能仅依赖令牌中的旧权限声明。
        if (!repository.canAccessWarehouse(scope, warehouseId)) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入当前身份或权限无权访问。
                    ErrorCode.ACCESS_DENIED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Warehouse is outside the current account scope.");
        }

        // 声明订单数据。
        OrderActionResult order;
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备订单数据：锁定已支付订单并进入仓库拣货状态所得结果。
            order = orderLifecycleService.startPickingByStaff(scope.userId(), orderId);
        // 捕获 ApiException exception，按该业务入口的失败语义处理。
        } catch (ApiException exception) {
            // 订单未找到时先复验当前授权，避免已撤权账号获得资源存在性信息。
            if (exception.errorCode() == ErrorCode.RESOURCE_NOT_FOUND) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                authorization.recheck(scope);
            }
            // 以“捕获的底层异常”终止当前流程，保留对应业务错误语义。
            throw exception;
        }
        // 当锁定并查询订单与仓库分组是否已被认领所得结果时处理此分支。
        if (repository.findExistingClaim(orderId, warehouseId).isPresent()) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("This order and warehouse group is already claimed.");
        }
        // 准备商品明细集合：按订单仓库分组汇总仍待发货的预占商品明细所得结果。
        List<FulfillmentClaim.Line> lines = repository.findOutstandingLines(
                // 按调用顺序传入订单编号、仓库编号。
                orderId, warehouseId);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (lines.isEmpty()) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入违反数量库存或时序业务约束。
                    ErrorCode.BUSINESS_RULE_VIOLATION,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "No outstanding reserved inventory exists for this fulfillment group.");
        }

        // 准备发货单编号：生成新的业务记录编号所得结果。
        long shipmentId = idGenerator.nextId();
        // 准备仓库认领时间：当前 UTC 时刻。
        Instant claimedAt = Instant.now();
        // 创建仓库认领生成的发货单：封装仓库认领得到的发货单及其待履约商品明细。
        FulfillmentClaim claim = new FulfillmentClaim(
                // 在当前参数位置传入发货单编号。
                shipmentId,
                // 按发货单编号生成可读业务号。
                shipmentNo(shipmentId),
                // 在当前参数位置传入订单编号。
                orderId,
                // 在当前参数位置传入仓库编号。
                warehouseId,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "PICKING",
                // 在当前参数位置传入仓库认领时间。
                claimedAt,
                // 在当前参数位置传入商品明细集合。
                lines);
        // 保存认领发货单及其商品明细。
        repository.insertClaim(claim);
        // 准备当前读取或复验得到的值：在返回或写入边界重新确认身份与实时授权。
        WarehouseAccessScope current = authorization.recheck(scope);
        // 当前数据库授权检查未通过时拒绝操作，不能仅依赖令牌中的旧权限声明。
        if (!repository.canAccessWarehouse(current, warehouseId)) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入当前身份或权限无权访问。
                    ErrorCode.ACCESS_DENIED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Warehouse is outside the current account scope.");
        }
        // 组装并返回认领后发货单订单状态版本仓库和商品明细的展示结果。
        return new FulfillmentClaimView(
                // 在当前参数位置传入仓库认领生成的发货单中的发货单编号。
                claim.shipmentId(),
                // 按发货单编号生成可读业务号。
                claim.shipmentNo(),
                // 在当前参数位置传入仓库认领生成的发货单中的当前状态。
                claim.status(),
                // 在当前参数位置传入仓库认领生成的发货单中的订单编号。
                claim.orderId(),
                // 在当前参数位置传入订单数据中的当前状态。
                order.status(),
                // 在当前参数位置传入订单数据中的数据版本号。
                order.version(),
                // 在当前参数位置传入仓库认领生成的发货单中的仓库编号。
                claim.warehouseId(),
                // 在当前参数位置传入仓库认领生成的发货单中的仓库认领时间。
                claim.claimedAt(),
                // 逐条把领域商品明细映射为返回视图，保持订单明细编号和数量对应。
                claim.lines().stream().map(line -> new FulfillmentClaimView.Line(
                        // 按调用顺序传入当前商品明细中的订单明细编号、当前商品明细中的本行商品数量。
                        line.orderItemId(), line.quantity())).toList());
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

    // 按发货单编号生成可读业务号。
    private static String shipmentNo(long shipmentId) {
        // 返回固定文本“SHP-”加编号的无符号文本，避免前端直接接收大整数。
        return "SHP-" + Long.toUnsignedString(shipmentId, 36).toUpperCase(java.util.Locale.ROOT);
    }

    // 构造状态版本或幂等请求不一致的业务冲突错误。
    private static ApiException conflict(String message) {
        // 返回业务状态冲突异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
