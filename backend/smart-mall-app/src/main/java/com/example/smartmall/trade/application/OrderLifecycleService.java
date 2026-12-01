// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider，用于提供当前线程登录主体的接口。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceContext，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator，用于生成符合链路追踪格式的编号。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 OrderLifecycleRepository，用于定义订单状态锁定与版本更新、超时扫描、库存预占释放和状态日志的数据访问契约。
import com.example.smartmall.trade.domain.OrderLifecycleRepository;
// 引入 InventoryBalance，用于封装库存余额以及仓库商品规格的展示信息。
import com.example.smartmall.trade.domain.OrderLifecycleRepository.InventoryBalance;
// 引入 InventoryRelease，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderLifecycleRepository.InventoryRelease;
// 引入 LockedOrder，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderLifecycleRepository.LockedOrder;
// 引入 ReservationAllocation，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderLifecycleRepository.ReservationAllocation;
// 引入 StatusTransition，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderLifecycleRepository.StatusTransition;
// 引入 OrderStateMachine，用于集中定义订单允许的状态迁移及终态边界，供支付履约售后流程校验。
import com.example.smartmall.trade.domain.OrderStateMachine;
// 引入 OrderStatus，用于列出订单状态并将外部状态文本规范化，ALL 表示不筛选状态。
import com.example.smartmall.trade.domain.OrderStatus;
// 引入 TradeIdGenerator，用于为交易持久化记录提供全局编号的端口。
import com.example.smartmall.trade.domain.TradeIdGenerator;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 LongPredicate 传递查询鉴权或错误构造回调。
import java.util.function.LongPredicate;
// 使用 Supplier 传递查询鉴权或错误构造回调。
import java.util.function.Supplier;
// 使用 DataAccessException 识别数据库故障或唯一键竞争。
import org.springframework.dao.DataAccessException;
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
// 协调取消确认收货拣货发货和超时取消，维护订单状态日志与预占释放。
public class OrderLifecycleService {

    // 准备用户未填写时的默认取消原因：固定文本“Cancelled by customer”。
    private static final String DEFAULT_CANCEL_REASON = "Cancelled by customer";
    // 准备系统超时取消订单的原因：固定文本“Payment timeout”。
    private static final String TIMEOUT_CANCEL_REASON = "Payment timeout";

    // 保存本模块持久化访问接口依赖或数据，供本类方法复用。
    private final OrderLifecycleRepository repository;
    // 保存业务记录编号生成器依赖或数据，供本类方法复用。
    private final TradeIdGenerator idGenerator;
    // 保存链路追踪编号生成器依赖或数据，供本类方法复用。
    private final TraceIdGenerator traceIdGenerator;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public OrderLifecycleService(
            // 声明本模块持久化访问接口。
            OrderLifecycleRepository repository,
            // 声明业务记录编号生成器。
            TradeIdGenerator idGenerator,
            // 声明链路追踪编号生成器。
            TraceIdGenerator traceIdGenerator,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider principals) {
        // 保存构造注入的本模块持久化访问接口，供后续业务步骤复用。
        this.repository = repository;
        // 保存构造注入的业务记录编号生成器，供后续业务步骤复用。
        this.idGenerator = idGenerator;
        // 保存构造注入的链路追踪编号生成器，供后续业务步骤复用。
        this.traceIdGenerator = traceIdGenerator;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.principals = principals;
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验本人取消权限并取消待支付订单和释放预占。
    public OrderActionResult cancelOwned(long userId, long orderId, String reason) {
        // 准备清理后或补充默认值的取消原因：为缺省取消原因补默认值并限制文本长度所得结果。
        String normalizedReason = normalizeCancelReason(reason);
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorizeCancel();
            // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
            if (actor != userId) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw cancelDenied();
            }
            // 准备订单数据：锁定属于当前用户的订单并读取状态和版本所得结果。
            LockedOrder order = repository.lockOwnedOrder(actor, orderId).orElse(null);
            // 订单数据未找到或未提供时进入错误或缺省处理。
            if (order == null) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckCancel(actor);
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Order was not found.");
            }
            // 准备当前读取或复验得到的值：解析持久化订单状态，非法值视为内部数据异常所得结果。
            OrderStatus current = orderStatus(order.status());
            // 订单已取消时返回当前结果作为幂等重放，不重复释放库存。
            if (current == OrderStatus.CANCELLED) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckCancel(actor);
                // 返回以锁定订单当前状态和版本组装操作结果所得结果。
                return result(order, true);
            }
            // 当前订单状态不允许此目标迁移时进入状态冲突分支。
            if (!OrderStateMachine.canTransition(current, OrderStatus.CANCELLED)
                    // 同时纳入“当前读取或复验得到的值不等于等待用户支付”这一字段比较条件。
                    || current != OrderStatus.PENDING_PAYMENT) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckCancel(actor);
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Only PENDING_PAYMENT orders can be cancelled.");
            }

            // 准备本次操作的链路追踪编号：优先复用格式合格的当前链路号，否则生成新编号所得结果。
            String traceId = currentTraceId();
            // 按仓库规格释放该订单尚存的预占，并写入释放流水。
            releaseReservations(order, actor, normalizedReason, traceId);
            // 仅在锁定订单的状态和版本仍一致时取消，条件更新失败则回滚库存释放。
            if (!repository.cancelOrder(order.id(), order.version(), normalizedReason)) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckCancel(actor);
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Order state changed before cancellation completed.");
            }
            // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
            recheckCancel(actor);
            // 记录订单状态迁移前后状态和操作主体。
            repository.insertStatusTransition(new StatusTransition(
                    // 生成新的业务记录编号。
                    idGenerator.nextId(),
                    // 在当前参数位置传入订单数据中的记录编号。
                    order.id(),
                    // 在当前参数位置传入当前读取或复验得到的值中的名称的文本值。
                    current.name(),
                    // 在当前参数位置传入订单或支付已取消。
                    OrderStatus.CANCELLED.name(),
                    // 在当前参数位置传入本次通过鉴权的操作者。
                    actor,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "USER",
                    // 在当前参数位置传入清理后或补充默认值的取消原因。
                    normalizedReason,
                    // 在当前参数位置传入本次操作的链路追踪编号。
                    traceId));
            // 组装并返回订单操作后的状态版本原因时间及重放标记。
            return new OrderActionResult(
                    // 在当前参数位置传入订单数据中的记录编号。
                    order.id(),
                    // 在当前参数位置传入订单或支付已取消。
                    OrderStatus.CANCELLED.name(),
                    // 返回本次成功变更后的新版本号，下一次修改必须基于此版本。
                    order.version() + 1,
                    // 在当前参数位置传入清理后或补充默认值的取消原因。
                    normalizedReason,
                    // 在当前参数位置传入空值。
                    null,
                    // 在当前参数位置传入假。
                    false);
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw cancelUnavailable();
        }
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验本人确认收货权限并将已发货订单置为完成。
    public OrderActionResult confirmOwned(long userId, long orderId) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorizeConfirm();
            // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
            if (actor != userId) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw confirmDenied();
            }
            // 准备订单数据：锁定属于当前用户的订单并读取状态和版本所得结果。
            LockedOrder order = repository.lockOwnedOrder(actor, orderId).orElse(null);
            // 订单数据未找到或未提供时进入错误或缺省处理。
            if (order == null) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckConfirm(actor);
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Order was not found.");
            }
            // 准备当前读取或复验得到的值：解析持久化订单状态，非法值视为内部数据异常所得结果。
            OrderStatus current = orderStatus(order.status());
            // 订单已完成时返回现有结果，不重复追加完成状态日志。
            if (current == OrderStatus.COMPLETED) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckConfirm(actor);
                // 返回以锁定订单当前状态和版本组装操作结果所得结果。
                return result(order, true);
            }
            // 当前订单状态不允许此目标迁移时进入状态冲突分支。
            if (!OrderStateMachine.canTransition(current, OrderStatus.COMPLETED)
                    // 同时纳入“当前读取或复验得到的值不等于商品已交付承运商”这一字段比较条件。
                    || current != OrderStatus.SHIPPED) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckConfirm(actor);
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Only SHIPPED orders can be confirmed as received.");
            }

            // 以当前时刻记录顾客确认收货完成时间。
            Instant completedAt = Instant.now();
            // 准备本次操作的链路追踪编号：优先复用格式合格的当前链路号，否则生成新编号所得结果。
            String traceId = currentTraceId();
            // 按订单状态和版本完成确认收货，未命中时报告并发状态冲突。
            if (!repository.completeOrder(order.id(), order.version(), completedAt)) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckConfirm(actor);
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Order state changed before confirmation completed.");
            }
            // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
            recheckConfirm(actor);
            // 记录订单状态迁移前后状态和操作主体。
            repository.insertStatusTransition(new StatusTransition(
                    // 生成新的业务记录编号。
                    idGenerator.nextId(),
                    // 在当前参数位置传入订单数据中的记录编号。
                    order.id(),
                    // 在当前参数位置传入当前读取或复验得到的值中的名称的文本值。
                    current.name(),
                    // 在当前参数位置传入业务处理已完成。
                    OrderStatus.COMPLETED.name(),
                    // 在当前参数位置传入本次通过鉴权的操作者。
                    actor,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "USER",
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Receipt confirmed by customer",
                    // 在当前参数位置传入本次操作的链路追踪编号。
                    traceId));
            // 组装并返回订单操作后的状态版本原因时间及重放标记。
            return new OrderActionResult(
                    // 在当前参数位置传入订单数据中的记录编号。
                    order.id(),
                    // 在当前参数位置传入业务处理已完成。
                    OrderStatus.COMPLETED.name(),
                    // 返回本次成功变更后的新版本号，下一次修改必须基于此版本。
                    order.version() + 1,
                    // 在当前参数位置传入订单数据中的订单取消原因。
                    order.cancelReason(),
                    // 在当前参数位置传入确认收货时间。
                    completedAt,
                    // 在当前参数位置传入假。
                    false);
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw confirmUnavailable();
        }
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional
    // 锁定已支付订单并进入仓库拣货状态。
    public OrderActionResult startPickingByStaff(long actorUserId, long orderId) {
        // 准备订单数据：锁定指定订单以串行处理状态迁移所得结果。
        LockedOrder order = repository.lockOrder(orderId)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(
                        // 按调用顺序传入授权范围内未找到资源、固定文本“Order was not found.”。
                        ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
        // 准备当前读取或复验得到的值：解析持久化订单状态，非法值视为内部数据异常所得结果。
        OrderStatus current = orderStatus(order.status());
        // 当当前读取或复验得到的值等于仓库已认领并正在拣货时处理此分支。
        if (current == OrderStatus.PICKING) {
            // 返回以锁定订单当前状态和版本组装操作结果所得结果。
            return result(order, true);
        }
        // 当当前读取或复验得到的值不等于PAI时处理此分支。
        if (current != OrderStatus.PAID
                // 同时要求该起始状态到目标状态的迁移已在订单状态机中定义。
                || !OrderStateMachine.canTransition(current, OrderStatus.PICKING)) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Only PAID orders can enter picking.");
        }

        // 准备本次操作的链路追踪编号：优先复用格式合格的当前链路号，否则生成新编号所得结果。
        String traceId = currentTraceId();
        // 按预期版本推进已支付订单到拣货状态，未成功时报告状态冲突。
        if (!repository.startPicking(order.id(), order.version())) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Order state changed before picking started.");
        }
        // 记录订单状态迁移前后状态和操作主体。
        repository.insertStatusTransition(new StatusTransition(
                // 生成新的业务记录编号。
                idGenerator.nextId(),
                // 在当前参数位置传入订单数据中的记录编号。
                order.id(),
                // 在当前参数位置传入当前读取或复验得到的值中的名称的文本值。
                current.name(),
                // 在当前参数位置传入仓库已认领并正在拣货。
                OrderStatus.PICKING.name(),
                // 在当前参数位置传入操作账号编号。
                actorUserId,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "STAFF",
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Fulfillment group claimed for picking",
                // 在当前参数位置传入本次操作的链路追踪编号。
                traceId));
        // 组装并返回订单操作后的状态版本原因时间及重放标记。
        return new OrderActionResult(
                // 在当前参数位置传入订单数据中的记录编号。
                order.id(),
                // 在当前参数位置传入仓库已认领并正在拣货。
                OrderStatus.PICKING.name(),
                // 返回本次成功变更后的新版本号，下一次修改必须基于此版本。
                order.version() + 1,
                // 在当前参数位置传入订单数据中的订单取消原因。
                order.cancelReason(),
                // 在当前参数位置传入订单数据中的确认收货时间。
                order.completedAt(),
                // 在当前参数位置传入假。
                false);
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional
    // 锁定拣货中订单以协调仓库发货。
    public OrderActionResult lockForShippingByStaff(long orderId) {
        // 准备订单数据：锁定指定订单以串行处理状态迁移所得结果。
        LockedOrder order = repository.lockOrder(orderId)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(
                        // 按调用顺序传入授权范围内未找到资源、固定文本“Order was not found.”。
                        ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
        // 当解析持久化订单状态，非法值视为内部数据异常所得结果时处理此分支。
        if (orderStatus(order.status()) != OrderStatus.PICKING) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Only PICKING orders can be shipped.");
        }
        // 返回以锁定订单当前状态和版本组装操作结果所得结果。
        return result(order, false);
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional
    // 订单全部仓库履约完毕后按版本推进为已发货。
    public OrderActionResult markShippedByStaff(
            // 按调用顺序传入操作账号编号、订单编号、调用方期望的数据版本号。
            long actorUserId, long orderId, int expectedVersion) {
        // 准备订单数据：锁定指定订单以串行处理状态迁移所得结果。
        LockedOrder order = repository.lockOrder(orderId)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(
                        // 按调用顺序传入授权范围内未找到资源、固定文本“Order was not found.”。
                        ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
        // 准备当前读取或复验得到的值：解析持久化订单状态，非法值视为内部数据异常所得结果。
        OrderStatus current = orderStatus(order.status());
        // 当当前读取或复验得到的值不等于仓库已认领并正在拣货，或由订单数据、数据版本号组成的当前调用数据时处理此分支。
        if (current != OrderStatus.PICKING || order.version() != expectedVersion
                // 同时要求该起始状态到目标状态的迁移已在订单状态机中定义。
                || !OrderStateMachine.canTransition(current, OrderStatus.SHIPPED)) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Order state changed before shipment completed.");
        }
        // 准备本次操作的链路追踪编号：优先复用格式合格的当前链路号，否则生成新编号所得结果。
        String traceId = currentTraceId();
        // 按预期版本将拣货订单置为已发货，未成功时报告状态冲突。
        if (!repository.shipOrder(order.id(), expectedVersion)) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Order state changed before shipment completed.");
        }
        // 记录订单状态迁移前后状态和操作主体。
        repository.insertStatusTransition(new StatusTransition(
                // 生成新的业务记录编号。
                idGenerator.nextId(),
                // 在当前参数位置传入订单数据中的记录编号。
                order.id(),
                // 在当前参数位置传入当前读取或复验得到的值中的名称的文本值。
                current.name(),
                // 在当前参数位置传入商品已交付承运商。
                OrderStatus.SHIPPED.name(),
                // 在当前参数位置传入操作账号编号。
                actorUserId,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "STAFF",
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "All fulfillment groups shipped",
                // 在当前参数位置传入本次操作的链路追踪编号。
                traceId));
        // 组装并返回订单操作后的状态版本原因时间及重放标记。
        return new OrderActionResult(
                // 在当前参数位置传入订单数据中的记录编号。
                order.id(),
                // 在当前参数位置传入商品已交付承运商。
                OrderStatus.SHIPPED.name(),
                // 返回本次成功变更后的新版本号，下一次修改必须基于此版本。
                expectedVersion + 1,
                // 在当前参数位置传入订单数据中的订单取消原因。
                order.cancelReason(),
                // 在当前参数位置传入订单数据中的确认收货时间。
                order.completedAt(),
                // 在当前参数位置传入假。
                false);
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional
    // 复验超时待支付订单并取消，释放对应库存预占。
    public boolean expirePending(long orderId, Instant cutoff) {
        // 准备订单数据：锁定指定订单以串行处理状态迁移所得结果。
        LockedOrder order = repository.lockOrder(orderId).orElse(null);
        // 当订单数据等于nul时处理此分支。
        if (order == null
                // 同时纳入“比较记录各业务字段，字节数组按内容比较所得结果”这一字段比较条件。
                || !OrderStatus.PENDING_PAYMENT.name().equals(order.status())
                // 同时纳入“比较当前时刻是否晚于允许的截止时刻所得结果”这一字段比较条件。
                || order.createdAt().isAfter(cutoff)) {
            // 本次条件未满足或未完成变更，返回假。
            return false;
        }

        // 准备本次操作的链路追踪编号：优先复用格式合格的当前链路号，否则生成新编号所得结果。
        String traceId = currentTraceId();
        // 按仓库规格释放该订单尚存的预占，并写入释放流水。
        releaseReservations(order, null, TIMEOUT_CANCEL_REASON, traceId);
        // 仅在锁定订单的状态和版本仍一致时取消，条件更新失败则回滚库存释放。
        if (!repository.cancelOrder(order.id(), order.version(), TIMEOUT_CANCEL_REASON)) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Expired order state changed while locked.");
        }
        // 记录订单状态迁移前后状态和操作主体。
        repository.insertStatusTransition(new StatusTransition(
                // 生成新的业务记录编号。
                idGenerator.nextId(),
                // 在当前参数位置传入订单数据中的记录编号。
                order.id(),
                // 在当前参数位置传入等待用户支付。
                OrderStatus.PENDING_PAYMENT.name(),
                // 在当前参数位置传入订单或支付已取消。
                OrderStatus.CANCELLED.name(),
                // 在当前参数位置传入空值。
                null,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "SYSTEM",
                // 在当前参数位置传入系统超时取消订单的原因。
                TIMEOUT_CANCEL_REASON,
                // 在当前参数位置传入本次操作的链路追踪编号。
                traceId));
        // 本次检查或变更成功，返回真。
        return true;
    }

    // 按仓库规格释放该订单尚存的预占，并写入释放流水。
    private void releaseReservations(
            // 声明订单数据。
            LockedOrder order,
            // 声明操作账号编号。
            Long actorUserId,
            // 声明本次操作原因。
            String reason,
            // 声明本次操作的链路追踪编号。
            String traceId) {
        // 从库存流水汇总该订单仍未释放或扣减的各仓规格预占数量。
        List<ReservationAllocation> allocations = repository.findOutstandingReservations(order.id());
        // 逐项处理订单尚未释放的预占分配，每次取出一个allocation。
        for (ReservationAllocation allocation : allocations) {
            // 准备库存余额数据：锁定指定仓库和规格的库存余额所得结果。
            InventoryBalance inventory = repository.lockInventory(
                            // 按调用顺序传入allocation中的仓库编号、allocation中的规格商品编号。
                            allocation.warehouseId(), allocation.skuId())
                    // 缺少所需数据时抛出对应业务异常，停止继续处理。
                    .orElseThrow(() -> new IllegalStateException(
                            // 传入本分支使用的固定文本说明或测试载荷片段。
                            "Reserved inventory row is missing for order " + order.orderNo()));
            // 锁定余额中的预占不足以覆盖订单分配时视为一致性异常，停止释放并回滚。
            if (inventory.reservedQuantity() < allocation.quantity()) {
                // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
                throw new IllegalStateException(
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "Reserved inventory is smaller than the order allocation for "
                                // 按当前表达式继续组合订单数据中的订单业务号。
                                + order.orderNo());
            }
            // 减少库存预占量并推进版本，不减少现存量。
            repository.releaseInventory(inventory.inventoryId(), allocation.quantity());
            // 保存取消订单释放预占的库存流水。
            repository.insertInventoryRelease(new InventoryRelease(
                    // 生成新的业务记录编号。
                    idGenerator.nextId(),
                    // 在当前参数位置传入库存余额数据中的仓库编号。
                    inventory.warehouseId(),
                    // 在当前参数位置传入库存余额数据中的规格商品编号。
                    inventory.skuId(),
                    // 在当前参数位置传入订单数据中的记录编号。
                    order.id(),
                    // 按订单仓库规格生成库存释放幂等键。
                    releaseIdempotencyKey(order.id(), inventory.warehouseId(), inventory.skuId()),
                    // 在当前参数位置传入allocation中的本行商品数量。
                    allocation.quantity(),
                    // 在当前参数位置传入库存余额数据中的现存库存数量。
                    inventory.onHandQuantity(),
                    // 在当前参数位置传入库存余额数据中的预占库存数量。
                    inventory.reservedQuantity(),
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Release reservation for cancelled order " + order.orderNo() + ": " + reason,
                    // 在当前参数位置传入操作账号编号。
                    actorUserId,
                    // 在当前参数位置传入本次操作的链路追踪编号。
                    traceId));
        }
    }

    // 锁定本人订单，不存在时报告资源未找到。
    private LockedOrder requireOwnedOrder(long userId, long orderId) {
        // 返回锁定属于当前用户的订单并读取状态和版本所得结果。
        return repository.lockOwnedOrder(userId, orderId)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(
                        // 按调用顺序传入授权范围内未找到资源、固定文本“Order was not found.”。
                        ErrorCode.RESOURCE_NOT_FOUND, "Order was not found."));
    }

    // 以锁定订单当前状态和版本组装操作结果。
    private OrderActionResult result(LockedOrder order, boolean replayed) {
        // 组装并返回订单操作后的状态版本原因时间及重放标记。
        return new OrderActionResult(
                // 在当前参数位置传入订单数据中的记录编号。
                order.id(),
                // 在当前参数位置传入订单数据中的当前状态。
                order.status(),
                // 在当前参数位置传入订单数据中的数据版本号。
                order.version(),
                // 在当前参数位置传入订单数据中的订单取消原因。
                order.cancelReason(),
                // 在当前参数位置传入订单数据中的确认收货时间。
                order.completedAt(),
                // 在当前参数位置传入是否重放此前的处理结果。
                replayed);
    }

    // 解析持久化订单状态，非法值视为内部数据异常。
    private OrderStatus orderStatus(String value) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 把已规范化或已持久化的状态编码转成对应枚举，非法值由后续异常分支处理。
            return OrderStatus.valueOf(value);
        // 捕获 IllegalArgumentException exception，按该业务入口的失败语义处理。
        } catch (IllegalArgumentException exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Stored order status is invalid: " + value, exception);
        }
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

    // 为缺省取消原因补默认值并限制文本长度。
    private static String normalizeCancelReason(String value) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 返回用户未填写时的默认取消原因。
            return DEFAULT_CANCEL_REASON;
        }
        // 准备规范化后的输入值：输入文本清除首尾空白后的值。
        String normalized = value.trim();
        // 当当前文本或字节数组的长度大于255 这一固定数值时处理此分支。
        if (normalized.length() > 255) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入参数格式或边界校验失败。
                    ErrorCode.VALIDATION_FAILED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "reason must not exceed 255 characters.");
        }
        // 返回规范化后的输入值。
        return normalized;
    }

    // 按订单仓库规格生成库存释放幂等键。
    private static String releaseIdempotencyKey(long orderId, long warehouseId, long skuId) {
        // 返回固定文本“REL:”。
        return "REL:"
                // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数加固定文本“:”。
                + Long.toUnsignedString(orderId, 36) + ":"
                // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数加固定文本“:”。
                + Long.toUnsignedString(warehouseId, 36) + ":"
                // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数。
                + Long.toUnsignedString(skuId, 36);
    }

    // 按本次取消订单操作所需的数据库权限确认当前操作者。
    private long authorizeCancel() {
        // 返回按声明方法逐项转换authorize(repository数据。
        return authorize(repository::canCancelOwnOrder, this::cancelDenied, this::cancelUnavailable);
    }

    // 按本次确认收货操作所需的数据库权限确认当前操作者。
    private long authorizeConfirm() {
        // 返回按声明方法逐项转换authorize(repository数据。
        return authorize(repository::canConfirmOwnOrder, this::confirmDenied, this::confirmUnavailable);
    }

    // 按本次业务操作所需的数据库权限确认当前操作者。
    private long authorize(
            // 声明实时权限判断回调。
            LongPredicate granted,
            // 声明拒绝访问异常构造回调。
            Supplier<ApiException> denied,
            // 声明预设的依赖不可用异常。
            Supplier<ApiException> unavailable) {
        // 从当前认证主体读取有效的正数用户 ID；缺少有效身份时由后续分支拒绝请求。
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已确认存在且用户编号有效的认证主体提取用户 ID。
                .userId();
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 本操作对应的实时数据库权限未通过时拒绝，避免信任缓存声明。
            if (!granted.test(actor)) {
                // 以“测试任务结果或当前键对应的业务值”终止当前流程，保留对应业务错误语义。
                throw denied.get();
            }
            // 返回本次通过鉴权的操作者。
            return actor;
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException exception) {
            // 以“测试任务结果或当前键对应的业务值”终止当前流程，保留对应业务错误语义。
            throw unavailable.get();
        }
    }

    // 在本次操作边界重新校验当前身份和对应权限，身份变化或撤权时抛错。
    private void recheckCancel(long actor) {
        // 最终复验身份与入口操作者不一致时拒绝，避免处理中切换账号。
        if (authorizeCancel() != actor) {
            // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
            throw cancelDenied();
        }
    }

    // 在本次操作边界重新校验当前身份和对应权限，身份变化或撤权时抛错。
    private void recheckConfirm(long actor) {
        // 最终复验身份与入口操作者不一致时拒绝，避免处理中切换账号。
        if (authorizeConfirm() != actor) {
            // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
            throw confirmDenied();
        }
    }

    // 构造固定业务说明的拒绝访问异常，避免继续处理未获授权的操作。
    private ApiException cancelDenied() {
        // 返回拒绝访问异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order cancel permission is required.");
    }

    // 构造固定业务说明的拒绝访问异常，避免继续处理未获授权的操作。
    private ApiException confirmDenied() {
        // 返回拒绝访问异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order confirm permission is required.");
    }

    // 将依赖或事务故障表示为依赖不可用错误，保留该接口的固定错误说明。
    private ApiException cancelUnavailable() {
        // 返回依赖不可用异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order cancel is currently unavailable.");
    }

    // 将依赖或事务故障表示为依赖不可用错误，保留该接口的固定错误说明。
    private ApiException confirmUnavailable() {
        // 返回依赖不可用异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order confirm is currently unavailable.");
    }

    // 构造状态版本或幂等请求不一致的业务冲突错误。
    private static ApiException conflict(String message) {
        // 返回业务状态冲突异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
