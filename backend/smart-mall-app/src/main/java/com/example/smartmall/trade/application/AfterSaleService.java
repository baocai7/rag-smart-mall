// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 TraceContext，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator，用于生成符合链路追踪格式的编号。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 AfterSaleRecord，用于售后主信息退款金额商品附件与操作事件的聚合记录。
import com.example.smartmall.trade.domain.AfterSaleRecord;
// 引入 AfterSaleRepository，用于定义售后单商品附件事件读写、售后数量占用与退货补库的数据访问契约。
import com.example.smartmall.trade.domain.AfterSaleRepository;
// 引入 OrderItemDetail，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.AfterSaleRepository.OrderItemDetail;
// 引入 AfterSaleStatus，用于列出售后状态并解析外部传入的状态编码。
import com.example.smartmall.trade.domain.AfterSaleStatus;
// 引入 AfterSaleType，用于区分仅退款和退货退款两种售后处理类型。
import com.example.smartmall.trade.domain.AfterSaleType;
// 引入 OrderStatus，用于列出订单状态并将外部状态文本规范化，ALL 表示不筛选状态。
import com.example.smartmall.trade.domain.OrderStatus;
// 引入 OrderStateMachine，用于集中定义订单允许的状态迁移及终态边界，供支付履约售后流程校验。
import com.example.smartmall.trade.domain.OrderStateMachine;
// 引入 PlacedOrder，用于汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
import com.example.smartmall.trade.domain.PlacedOrder;
// 引入 TradeIdGenerator，用于为交易持久化记录提供全局编号的端口。
import com.example.smartmall.trade.domain.TradeIdGenerator;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Duration 表示或计算业务时间。
import java.time.Duration;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
// 使用 Objects 保存集合可选结果或处理编码。
import java.util.Objects;
// 使用 Collectors 保存集合可选结果或处理编码。
import java.util.stream.Collectors;
// 引入 Service，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Service;
// 引入 PlatformTransactionManager，用于测试事务管理器，用提交与回滚回调核验事务行为。
import org.springframework.transaction.PlatformTransactionManager;
// 使用 TransactionDefinition 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionDefinition;
// 引入 TransactionTemplate，用于围绕回调代码建立提交回滚边界的事务模板。
import org.springframework.transaction.support.TransactionTemplate;

// 将业务编排服务交给 Spring 容器管理。
@Service
// 处理售后申请审核及退货入库，维护售后占用数量退款金额和事件。
public class AfterSaleService {

    // 准备订单完成后允许申请售后的时间窗口：7 天。
    private static final Duration AFTER_SALE_WINDOW = Duration.ofDays(7);
    // 准备单次售后申请最多允许的附件数：5 这一固定数值。
    private static final int MAX_ATTACHMENTS = 5;

    // 保存售后数据访问接口依赖或数据，供本类方法复用。
    private final AfterSaleRepository afterSaleRepository;
    // 保存顾客订单读取服务依赖或数据，供本类方法复用。
    private final OrderReadService orderReadService;
    // 保存业务记录编号生成器依赖或数据，供本类方法复用。
    private final TradeIdGenerator idGenerator;
    // 保存链路追踪编号生成器依赖或数据，供本类方法复用。
    private final TraceIdGenerator traceIdGenerator;
    // 保存显式管理事务边界的模板依赖或数据，供本类方法复用。
    private final TransactionTemplate transactionTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public AfterSaleService(
            // 声明售后数据访问接口。
            AfterSaleRepository afterSaleRepository,
            // 声明顾客订单读取服务。
            OrderReadService orderReadService,
            // 声明业务记录编号生成器。
            TradeIdGenerator idGenerator,
            // 声明链路追踪编号生成器。
            TraceIdGenerator traceIdGenerator,
            // 声明事务管理器。
            PlatformTransactionManager transactionManager) {
        // 保存构造注入的售后数据访问接口，供后续业务步骤复用。
        this.afterSaleRepository = afterSaleRepository;
        // 保存构造注入的顾客订单读取服务，供后续业务步骤复用。
        this.orderReadService = orderReadService;
        // 保存构造注入的业务记录编号生成器，供后续业务步骤复用。
        this.idGenerator = idGenerator;
        // 保存构造注入的链路追踪编号生成器，供后续业务步骤复用。
        this.traceIdGenerator = traceIdGenerator;
        // 基于注入事务管理器创建显式事务模板，后续写操作通过它控制事务边界。
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        // 为业务写入启用独立新事务，避免复用上层可能已有的事务。
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        // 使用读已提交隔离级别，让事务内复验可以读取最新已提交的权限。
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        // 限制事务最长执行时间，避免长期持有业务行锁。
        this.transactionTemplate.setTimeout(10);
    }

    // 封装单项售后申请的订单明细编号与数量。
    public record ApplyItemCommand(long orderItemId, int quantity) {}

    // 封装售后申请的订单类型原因商品数量和附件参数。
    public record ApplyAfterSaleCommand(
            // 声明订单编号。
            long orderId,
            // 声明售后处理类型。
            AfterSaleType type,
            // 声明本次操作原因。
            String reason,
            // 声明业务补充说明。
            String description,
            // 声明商品明细集合。
            List<ApplyItemCommand> items,
            // 声明售后附件文件编号集合。
            List<Long> fileIds
    ) {}

    // 校验售后资格数量和金额，事务内保存申请明细附件及事件。
    public AfterSaleRecord apply(long userId, ApplyAfterSaleCommand command) {
        // 实时核对售后申请权限；事务末再次检查时，撤权将阻止整笔申请提交。
        if (!afterSaleRepository.canCreateOwnAfterSale(userId)) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Access denied: missing after-sale create authority.");
        }

        // 校验必需命令对象非空后再读取其字段。
        Objects.requireNonNull(command, "command must not be null");
        // 当本次写操作的业务参数中的售后处理类型等于空值时处理此分支。
        if (command.type() == null) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "After-sale type is required.");
        }
        // 当本次写操作的业务参数中的本次操作原因等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (command.reason() == null || command.reason().isBlank()) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "After-sale reason is required.");
        }
        // 当当前文本或字节数组的长度大于255 这一固定数值时处理此分支。
        if (command.reason().length() > 255) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "After-sale reason cannot exceed 255 characters.");
        }
        // 当本次写操作的业务参数中的业务补充说明不等于空值，且当前文本或字节数组的长度大于2000 这一固定数值时处理此分支。
        if (command.description() != null && command.description().length() > 2000) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Description cannot exceed 2000 characters.");
        }
        // 当本次写操作的业务参数中的商品明细集合等于空值，或当前集合或可选结果为空的判断时处理此分支。
        if (command.items() == null || command.items().isEmpty()) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "At least one order item must be specified.");
        }
        // 当本次写操作的业务参数中的售后附件文件编号集合不等于空值，且本次写操作的业务参数中的每页条数大于单次售后申请最多允许的附件数时处理此分支。
        if (command.fileIds() != null && command.fileIds().size() > MAX_ATTACHMENTS) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "At most " + MAX_ATTACHMENTS + " attachments allowed.");
        }

        // 准备订单数据：校验归属与当前权限后读取本人业务记录所得结果。
        PlacedOrder order = orderReadService.getOwned(userId, command.orderId());
        // 准备读取到的订单状态：清理外部状态编码并解析为受支持的枚举所得结果。
        OrderStatus currentStatus = OrderStatus.fromCode(order.status());

        // 待支付或已取消订单不具备售后申请资格，直接拒绝。
        if (currentStatus == OrderStatus.PENDING_PAYMENT || currentStatus == OrderStatus.CANCELLED) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.STATE_CONFLICT, "Order in " + currentStatus + " state cannot apply for after-sale.");
        }

        // 当读取到的订单状态等于业务处理已完成时处理此分支。
        if (currentStatus == OrderStatus.COMPLETED) {
            // 对已完成订单，以其更新时间加七天计算本实现允许申请售后的截止时刻。
            Instant cutoff = order.updatedAt().plus(AFTER_SALE_WINDOW);
            // 已完成订单超出售后时间窗口时拒绝再次申请。
            if (Instant.now().isAfter(cutoff)) {
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.STATE_CONFLICT, "After-sale window expired for completed order.");
            }
        }

        // 准备数据库读取的订单明细：读取订单明细及已申请售后数量所得结果。
        List<OrderItemDetail> dbItems = afterSaleRepository.findOrderItems(order.id());
        // 准备按明细编号索引的订单商品：当前业务明细的逐项处理流。
        Map<Long, OrderItemDetail> itemMap = dbItems.stream()
                // 在当前参数位置传入按声明方法逐项转换.collect(Collectors.toMap(OrderItemDetail数据。
                .collect(Collectors.toMap(OrderItemDetail::id, it -> it));

        // 准备累计申请退款金额：零金额。
        BigDecimal totalRefundAmount = BigDecimal.ZERO;
        // 逐项处理本次写操作的业务参数中的商品明细集合，每次取出一个本次售后申请的单项商品。
        for (ApplyItemCommand cmdItem : command.items()) {
            // 准备数据库中的当前订单明细：从按明细编号索引的订单商品按当前明细或编号读取的值。
            OrderItemDetail dbItem = itemMap.get(cmdItem.orderItemId());
            // 数据库中的当前订单明细未找到或未提供时进入错误或缺省处理。
            if (dbItem == null) {
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "Order item " + cmdItem.orderItemId() + " does not belong to order.");
            }
            // 从原订购数量减去已占用售后数量，计算这条明细还能申请的数量。
            int remainingQty = dbItem.quantity() - dbItem.afterSaleQty();
            // 售后申请数量必须为正且不能超过本明细尚可申请数量。
            if (cmdItem.quantity() <= 0 || cmdItem.quantity() > remainingQty) {
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "Quantity " + cmdItem.quantity() + " invalid for item " + cmdItem.orderItemId() + ". Remaining: " + remainingQty);
            }
            // 按原订单单价乘本次售后数量计算该项退款金额，保持精确十进制运算。
            BigDecimal lineAmount = dbItem.unitPrice().multiply(BigDecimal.valueOf(cmdItem.quantity()));
            // 计算累计申请退款金额，使用 BigDecimal 保持金额精度。
            totalRefundAmount = totalRefundAmount.add(lineAmount);
        }

        // 准备售后单编号：生成新的业务记录编号所得结果。
        long afterSaleId = idGenerator.nextId();
        // 准备售后业务号：固定文本“AS”加编号的无符号文本，避免前端直接接收大整数。
        String afterSaleNo = "AS" + Long.toUnsignedString(afterSaleId);
        // 准备本次操作的链路追踪编号：按声明方法逐项转换TraceContext.currentTraceId().orElseGet(traceIdGenerator数据。
        String traceId = TraceContext.currentTraceId().orElseGet(traceIdGenerator::next);
        // 准备事务内使用的退款总额：累计申请退款金额。
        final BigDecimal finalRefundAmount = totalRefundAmount;

        // 返回独立事务中完成的业务结果；异常从回调抛出时此前写入一起回滚。
        return transactionTemplate.execute(status -> {
            // 创建售后单主记录。
            afterSaleRepository.insertAfterSale(
                    // 在当前参数位置传入售后单编号。
                    afterSaleId,
                    // 在当前参数位置传入售后业务号。
                    afterSaleNo,
                    // 在当前参数位置传入订单数据中的记录编号。
                    order.id(),
                    // 在当前参数位置传入用户编号。
                    userId,
                    // 在当前参数位置传入本次写操作的业务参数中的售后处理类型。
                    command.type(),
                    // 在当前参数位置传入售后申请已提交。
                    AfterSaleStatus.SUBMITTED,
                    // 在当前参数位置传入输入文本清除首尾空白后的值。
                    command.reason().trim(),
                    // 在当前参数位置传入按“本次写操作的业务参数中的业务补充说明等于空值”选择空值或输入文本清除首尾空白后的值。
                    command.description() == null ? null : command.description().trim(),
                    // 在当前参数位置传入事务内使用的退款总额。
                    finalRefundAmount,
                    // 在当前参数位置传入0 这一固定数值。
                    0
            );

            // 逐项处理本次写操作的业务参数中的商品明细集合，每次取出一个本次售后申请的单项商品。
            for (ApplyItemCommand cmdItem : command.items()) {
                // 准备数据库中的当前订单明细：从按明细编号索引的订单商品按当前明细或编号读取的值。
                OrderItemDetail dbItem = itemMap.get(cmdItem.orderItemId());
                // 按原订单单价乘本次售后数量计算该项退款金额，保持精确十进制运算。
                BigDecimal lineAmount = dbItem.unitPrice().multiply(BigDecimal.valueOf(cmdItem.quantity()));
                // 保存本次售后涉及的订单明细数量与金额。
                afterSaleRepository.insertItem(afterSaleId, cmdItem.orderItemId(), cmdItem.quantity(), lineAmount);
                // 累加订单明细已申请售后的数量。
                afterSaleRepository.updateOrderItemAfterSaleQty(cmdItem.orderItemId(), cmdItem.quantity());
            }

            // 当本次写操作的业务参数中的售后附件文件编号集合不等于空值时处理此分支。
            if (command.fileIds() != null) {
                // 准备附件排序序号：0 这一固定数值。
                int sort = 0;
                // 逐项处理本次写操作的业务参数中的售后附件文件编号集合，每次取出一个附件文件编号。
                for (Long fileId : command.fileIds()) {
                    // 当附件文件编号不等于空值，且附件文件编号大于0 这一固定数值时处理此分支。
                    if (fileId != null && fileId > 0) {
                        // 保存售后附件关联及显示顺序。
                        afterSaleRepository.insertAttachment(idGenerator.nextId(), afterSaleId, fileId, sort++);
                    }
                }
            }

            // 保存售后状态变更事件。
            afterSaleRepository.insertEvent(
                    // 生成新的业务记录编号。
                    idGenerator.nextId(),
                    // 在当前参数位置传入售后单编号。
                    afterSaleId,
                    // 在当前参数位置传入空值。
                    null,
                    // 在当前参数位置传入售后申请已提交。
                    AfterSaleStatus.SUBMITTED,
                    // 在当前参数位置传入用户编号。
                    userId,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Customer submitted after-sale request.",
                    // 在当前参数位置传入本次操作的链路追踪编号。
                    traceId
            );

            // 当前订单状态不允许此目标迁移时进入状态冲突分支。
            if (OrderStateMachine.canTransition(currentStatus, OrderStatus.AFTER_SALE)) {
                // 更新售后关联订单的状态。
                afterSaleRepository.updateOrderStatus(order.id(), OrderStatus.AFTER_SALE);
            }

            // 实时核对售后申请权限；事务末再次检查时，撤权将阻止整笔申请提交。
            if (!afterSaleRepository.canCreateOwnAfterSale(userId)) {
                // 显式标记事务回滚，阻止权限撤销后的业务写入提交。
                status.setRollbackOnly();
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.ACCESS_DENIED, "Access revoked during transaction commit.");
            }

            // 返回读取指定编号的售后单并装配关联数据所得结果。
            return afterSaleRepository.findById(afterSaleId)
                    // 缺少所需数据时抛出对应业务异常，停止继续处理。
                    .orElseThrow(() -> new IllegalStateException("Failed to load newly created after-sale."));
        });
    }

    // 校验归属与当前权限后读取本人业务记录。
    public AfterSaleRecord getOwned(long userId, long afterSaleId) {
        // 当检查账号当前是否具有读取本人订单的权限所得结果时处理此分支。
        if (!afterSaleRepository.canReadOwnOrder(userId)) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Access denied: missing order read authority.");
        }
        // 返回按编号读取当前用户拥有的业务记录所得结果。
        return afterSaleRepository.findOwnedById(userId, afterSaleId)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "After-sale request not found."));
    }

    // 按编号读取管理端售后申请详情。
    public AfterSaleRecord getById(long afterSaleId) {
        // 返回读取指定编号的售后单并装配关联数据所得结果。
        return afterSaleRepository.findById(afterSaleId)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "After-sale request not found."));
    }

    // 先校验订单归属，再读取该订单售后单。
    public List<AfterSaleRecord> listByOrder(long userId, long orderId) {
        // 校验归属与当前权限后读取本人业务记录。
        orderReadService.getOwned(userId, orderId);
        // 返回读取订单关联的售后单所得结果。
        return afterSaleRepository.findByOrderId(orderId);
    }

    // 在当前权限下分页读取本人业务记录。
    public List<AfterSaleRecord> listOwned(long userId, int page, int size) {
        // 当检查账号当前是否具有读取本人订单的权限所得结果时处理此分支。
        if (!afterSaleRepository.canReadOwnOrder(userId)) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Access denied: missing order read authority.");
        }
        // 返回分页读取当前用户自己的售后单所得结果。
        return afterSaleRepository.findOwnedList(userId, page, size);
    }

    // 封装售后审核动作同意金额及说明。
    public record ReviewAfterSaleCommand(String action, BigDecimal approvedAmount, String resultText) {}

    // 审核售后申请，拒绝时退回售后数量占用，批准时推进对应状态。
    public AfterSaleRecord review(long reviewerId, long afterSaleId, ReviewAfterSaleCommand command) {
        // 校验必需命令对象非空后再读取其字段。
        Objects.requireNonNull(command, "command must not be null");
        // 当本次写操作的业务参数中的售后审核动作等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (command.action() == null || command.action().isBlank()) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Review action is required (APPROVE or REJECT).");
        }
        // 准备售后审核动作：去除大小写差异后的大写业务编码。
        String action = command.action().trim().toUpperCase();
        // 当比较记录各业务字段，字节数组按内容比较所得结果时处理此分支。
        if (!"APPROVE".equals(action) && !"REJECT".equals(action)) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Review action must be APPROVE or REJECT.");
        }

        // 准备本次操作的链路追踪编号：按声明方法逐项转换TraceContext.currentTraceId().orElseGet(traceIdGenerator数据。
        String traceId = TraceContext.currentTraceId().orElseGet(traceIdGenerator::next);

        // 返回独立事务中完成的业务结果；异常从回调抛出时此前写入一起回滚。
        return transactionTemplate.execute(status -> {
            // 准备此前已存在的记录或结果：读取指定编号的售后单并装配关联数据所得结果。
            AfterSaleRecord existing = afterSaleRepository.findById(afterSaleId)
                    // 缺少所需数据时抛出对应业务异常，停止继续处理。
                    .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "After-sale request not found."));

            // 当此前已存在的记录或结果中的当前状态不等于售后申请已提交，且此前已存在的记录或结果中的当前状态不等于售后正在审核时处理此分支。
            if (existing.status() != AfterSaleStatus.SUBMITTED && existing.status() != AfterSaleStatus.REVIEWING) {
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "After-sale request in " + existing.status() + " cannot be reviewed.");
            }

            // 声明本次要流转到的状态。
            AfterSaleStatus nextStatus;
            // 声明审核同意退款金额。
            BigDecimal approvedAmount;
            // 审核拒绝时退还售后数量占用，将同意退款金额设为零并记录拒绝状态。
            if ("REJECT".equals(action)) {
                // 准备本次要流转到的状态：售后审核被拒绝。
                nextStatus = AfterSaleStatus.REJECTED;
                // 准备审核同意退款金额：零金额。
                approvedAmount = BigDecimal.ZERO;
                // 逐项处理此前已存在的记录或结果中的商品明细集合，每次取出一个当前商品明细。
                for (AfterSaleRecord.AfterSaleItemRecord item : existing.items()) {
                    // 审核拒绝后释放订单明细占用的售后数量。
                    afterSaleRepository.revertOrderItemAfterSaleQty(item.orderItemId(), item.quantity());
                }
            // 前一条件未满足时处理对应的另一种业务情况。
            } else {
                // 准备审核同意退款金额：本次写操作的业务参数中的审核同意退款金额不等于空值。
                approvedAmount = command.approvedAmount() != null
                        // 按当前表达式继续组合本次写操作的业务参数中的审核同意退款金额。
                        ? command.approvedAmount()
                        // 按当前表达式继续组合此前已存在的记录或结果中的申请退款金额。
                        : existing.requestedAmount();
                // 仅退款审核通过后直接完成；退货退款仍需后续收货入库步骤。
                if (existing.type() == AfterSaleType.REFUND_ONLY) {
                    // 本分支直接将售后推进为完成；这里记录业务状态，不执行外部支付退款。
                    nextStatus = AfterSaleStatus.COMPLETED;
                // 前一条件未满足时处理对应的另一种业务情况。
                } else {
                    // 退货退款审核通过后进入已批准状态，等待商品退回仓库。
                    nextStatus = AfterSaleStatus.APPROVED;
                }
            }

            // 按期望版本保存售后审核结果，布尔值表示本次条件更新是否成功。
            boolean updated = afterSaleRepository.updateReview(
                    // 按调用顺序传入售后单编号、本次要流转到的状态、审核同意退款金额、审核人员编号。
                    afterSaleId, nextStatus, approvedAmount, reviewerId,
                    // 在当前参数位置传入按“本次写操作的业务参数中的售后审核说明等于空值”选择空值或输入文本清除首尾空白后的值。
                    command.resultText() == null ? null : command.resultText().trim(),
                    // 在此参数位置读取此前已存在的记录或结果中的数据版本号。
                    existing.version()
            );
            // 条件更新未命中预期版本时报告并发冲突，防止覆盖已被其他请求修改的售后单。
            if (!updated) {
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.STATE_CONFLICT, "Concurrent modification on after-sale request.");
            }

            // 保存售后状态变更事件。
            afterSaleRepository.insertEvent(
                    // 生成新的业务记录编号。
                    idGenerator.nextId(),
                    // 在当前参数位置传入售后单编号。
                    afterSaleId,
                    // 在当前参数位置传入此前已存在的记录或结果中的当前状态。
                    existing.status(),
                    // 在当前参数位置传入本次要流转到的状态。
                    nextStatus,
                    // 在当前参数位置传入审核人员编号。
                    reviewerId,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Review result: " + action + (command.resultText() != null ? " - " + command.resultText().trim() : ""),
                    // 在当前参数位置传入本次操作的链路追踪编号。
                    traceId
            );

            // 返回读取指定编号的售后单并装配关联数据所得结果。
            return afterSaleRepository.findById(afterSaleId)
                    // 缺少所需数据时抛出对应业务异常，停止继续处理。
                    .orElseThrow(() -> new IllegalStateException("Failed to load reviewed after-sale."));
        });
    }

    // 确认退货到仓，补充库存并将售后单推进为完成。
    public AfterSaleRecord receiveReturn(long actorId, long afterSaleId, long warehouseId) {
        // 准备本次操作的链路追踪编号：按声明方法逐项转换TraceContext.currentTraceId().orElseGet(traceIdGenerator数据。
        String traceId = TraceContext.currentTraceId().orElseGet(traceIdGenerator::next);

        // 返回独立事务中完成的业务结果；异常从回调抛出时此前写入一起回滚。
        return transactionTemplate.execute(status -> {
            // 准备此前已存在的记录或结果：读取指定编号的售后单并装配关联数据所得结果。
            AfterSaleRecord existing = afterSaleRepository.findById(afterSaleId)
                    // 缺少所需数据时抛出对应业务异常，停止继续处理。
                    .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "After-sale request not found."));

            // 当此前已存在的记录或结果中的售后处理类型不等于退货并退款时处理此分支。
            if (existing.type() != AfterSaleType.RETURN_REFUND) {
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.STATE_CONFLICT, "Only RETURN_REFUND after-sales can be received in warehouse.");
            }
            // 当此前已存在的记录或结果中的当前状态不等于售后已审核通过，且此前已存在的记录或结果中的当前状态不等于用户正在退回商品时处理此分支。
            if (existing.status() != AfterSaleStatus.APPROVED && existing.status() != AfterSaleStatus.RETURNING) {
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.STATE_CONFLICT,
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "After-sale request in " + existing.status() + " cannot be received.");
            }

            // 准备订单原始商品明细：读取订单明细及已申请售后数量所得结果。
            List<OrderItemDetail> orderItems = afterSaleRepository.findOrderItems(existing.orderId());
            // 准备按明细编号索引的订单商品：当前业务明细的逐项处理流。
            Map<Long, OrderItemDetail> orderItemMap = orderItems.stream()
                    // 在当前参数位置传入按声明方法逐项转换.collect(Collectors.toMap(OrderItemDetail数据。
                    .collect(Collectors.toMap(OrderItemDetail::id, it -> it));

            // 逐项处理此前已存在的记录或结果中的商品明细集合，每次取出一个售后单关联商品。
            for (AfterSaleRecord.AfterSaleItemRecord asItem : existing.items()) {
                // 准备订单原始商品明细：从按明细编号索引的订单商品按当前明细或编号读取的值。
                OrderItemDetail oi = orderItemMap.get(asItem.orderItemId());
                // 订单原始商品明细已提供时才应用该可选值。
                if (oi != null) {
                    // 将收到的退货补入仓库现存量并记录退货入库流水。
                    afterSaleRepository.replenishInventory(
                            // 生成新的业务记录编号。
                            idGenerator.nextId(),
                            // 在当前参数位置传入仓库编号。
                            warehouseId,
                            // 在当前参数位置传入订单原始商品明细中的规格商品编号。
                            oi.skuId(),
                            // 在当前参数位置传入售后单关联商品中的本行商品数量。
                            asItem.quantity(),
                            // 在当前参数位置传入售后单编号。
                            afterSaleId,
                            // 在当前参数位置传入售后单关联商品中的订单明细编号。
                            asItem.orderItemId(),
                            // 在当前参数位置传入此前已存在的记录或结果中的订单编号。
                            existing.orderId(),
                            // 在当前参数位置传入操作账号编号。
                            actorId,
                            // 在当前参数位置传入此前已存在的记录或结果中的售后业务号。
                            existing.afterSaleNo(),
                            // 在当前参数位置传入本次操作的链路追踪编号。
                            traceId
                    );
                }
            }

            // 准备本次要流转到的状态：业务处理已完成。
            AfterSaleStatus nextStatus = AfterSaleStatus.COMPLETED;
            // 按期望版本更新售后状态，布尔值表示本次条件更新是否成功。
            boolean updated = afterSaleRepository.updateStatus(afterSaleId, nextStatus, existing.version());
            // 条件更新未命中预期版本时报告并发冲突，防止覆盖已被其他请求修改的售后单。
            if (!updated) {
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.STATE_CONFLICT, "Concurrent modification on after-sale request.");
            }

            // 保存售后状态变更事件。
            afterSaleRepository.insertEvent(
                    // 生成新的业务记录编号。
                    idGenerator.nextId(),
                    // 在当前参数位置传入售后单编号。
                    afterSaleId,
                    // 在当前参数位置传入此前已存在的记录或结果中的当前状态。
                    existing.status(),
                    // 在当前参数位置传入本次要流转到的状态。
                    nextStatus,
                    // 在当前参数位置传入操作账号编号。
                    actorId,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Warehouse " + warehouseId + " confirmed return receipt. Inventory replenished (RETURN_IN).",
                    // 在当前参数位置传入本次操作的链路追踪编号。
                    traceId
            );

            // 返回读取指定编号的售后单并装配关联数据所得结果。
            return afterSaleRepository.findById(afterSaleId)
                    // 缺少所需数据时抛出对应业务异常，停止继续处理。
                    .orElseThrow(() -> new IllegalStateException("Failed to load after-sale after receiving."));
        });
    }

    // 按筛选条件分页读取管理端售后申请。
    public List<AfterSaleRecord> listAdmin(AfterSaleStatus status, int page, int size) {
        // 返回按状态分页查询管理端售后单所得结果。
        return afterSaleRepository.findAdminList(status, page, size);
    }

    // 统计管理端售后申请数量。
    public long countAdmin(AfterSaleStatus status) {
        // 返回统计管理端售后筛选结果总数所得结果。
        return afterSaleRepository.countAdminList(status);
    }
}
