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
// 引入 OrderStateMachine，用于集中定义订单允许的状态迁移及终态边界，供支付履约售后流程校验。
import com.example.smartmall.trade.domain.OrderStateMachine;
// 引入 OrderStatus，用于列出订单状态并将外部状态文本规范化，ALL 表示不筛选状态。
import com.example.smartmall.trade.domain.OrderStatus;
// 引入 PaymentOutcome，用于列出模拟支付的成功失败和取消结果并提供编码解析。
import com.example.smartmall.trade.domain.PaymentOutcome;
// 引入 PaymentRecord，用于保存模拟支付结果及请求摘要，供支付详情读取和幂等重放。
import com.example.smartmall.trade.domain.PaymentRecord;
// 引入 PaymentRepository，用于定义模拟支付记录、本人订单校验与已支付状态更新的数据访问契约。
import com.example.smartmall.trade.domain.PaymentRepository;
// 引入 NewPayment，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.PaymentRepository.NewPayment;
// 引入 PayableOrder，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.PaymentRepository.PayableOrder;
// 引入 PaymentStatusLog，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.PaymentRepository.PaymentStatusLog;
// 引入 TradeIdGenerator，用于为交易持久化记录提供全局编号的端口。
import com.example.smartmall.trade.domain.TradeIdGenerator;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
// 使用 MessageDigest 生成安全随机凭证或计算请求摘要。
import java.security.MessageDigest;
// 使用 NoSuchAlgorithmException 生成安全随机凭证或计算请求摘要。
import java.security.NoSuchAlgorithmException;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 Arrays 保存集合可选结果或处理编码。
import java.util.Arrays;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 TreeMap 保存集合可选结果或处理编码。
import java.util.TreeMap;
// 使用 LongPredicate 传递查询鉴权或错误构造回调。
import java.util.function.LongPredicate;
// 使用 Supplier 传递查询鉴权或错误构造回调。
import java.util.function.Supplier;
// 使用 DataAccessException 识别数据库故障或唯一键竞争。
import org.springframework.dao.DataAccessException;
// 引入 DuplicateKeyException，用于数据库唯一键冲突异常，模拟并发写入或重复扣减。
import org.springframework.dao.DuplicateKeyException;
// 引入 Service，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Service;
// 引入 PlatformTransactionManager，用于测试事务管理器，用提交与回滚回调核验事务行为。
import org.springframework.transaction.PlatformTransactionManager;
// 使用 TransactionDefinition 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionDefinition;
// 使用 TransactionException 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionException;
// 使用 Isolation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Isolation;
// 使用 Propagation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Propagation;
// 使用 Transactional 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Transactional;
// 引入 TransactionTemplate，用于围绕回调代码建立提交回滚边界的事务模板。
import org.springframework.transaction.support.TransactionTemplate;

// 将业务编排服务交给 Spring 容器管理。
@Service
// 处理模拟支付尝试的幂等写入与本人支付记录读取，成功时原子推进订单已支付。
public class PaymentService {

    // 保存支付数据访问接口依赖或数据，供本类方法复用。
    private final PaymentRepository paymentRepository;
    // 保存业务记录编号生成器依赖或数据，供本类方法复用。
    private final TradeIdGenerator idGenerator;
    // 保存链路追踪编号生成器依赖或数据，供本类方法复用。
    private final TraceIdGenerator traceIdGenerator;
    // 保存JSON 序列化与反序列化工具依赖或数据，供本类方法复用。
    private final ObjectMapper objectMapper;
    // 保存显式管理事务边界的模板依赖或数据，供本类方法复用。
    private final TransactionTemplate transactionTemplate;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public PaymentService(
            // 声明支付数据访问接口。
            PaymentRepository paymentRepository,
            // 声明业务记录编号生成器。
            TradeIdGenerator idGenerator,
            // 声明链路追踪编号生成器。
            TraceIdGenerator traceIdGenerator,
            // 声明JSON 序列化与反序列化工具。
            ObjectMapper objectMapper,
            // 声明事务管理器。
            PlatformTransactionManager transactionManager,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider principals) {
        // 保存构造注入的支付数据访问接口，供后续业务步骤复用。
        this.paymentRepository = paymentRepository;
        // 保存构造注入的业务记录编号生成器，供后续业务步骤复用。
        this.idGenerator = idGenerator;
        // 保存构造注入的链路追踪编号生成器，供后续业务步骤复用。
        this.traceIdGenerator = traceIdGenerator;
        // 保存构造注入的JSON 序列化与反序列化工具，供后续业务步骤复用。
        this.objectMapper = objectMapper;
        // 基于注入事务管理器创建显式事务模板，后续写操作通过它控制事务边界。
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        // 为业务写入启用独立新事务，避免复用上层可能已有的事务。
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        // 使用读已提交隔离级别，让事务内复验可以读取最新已提交的权限。
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        // 限制事务最长执行时间，避免长期持有业务行锁。
        this.transactionTemplate.setTimeout(10);
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.principals = principals;
    }

    // 校验当前支付授权和请求摘要，处理新支付尝试与并发幂等重放。
    public PaymentResult pay(
            // 声明用户编号。
            long userId,
            // 声明防止重复处理的幂等键。
            String idempotencyKey,
            // 声明订单编号。
            long orderId,
            // 声明本次处理结果。
            String result) {
        // 准备清理首尾空白后的幂等键：要求提供长度合格的幂等键并清理首尾空白所得结果。
        String normalizedKey = requireIdempotencyKey(idempotencyKey);
        // 准备模拟支付结果：把请求中的模拟支付结果解析为受支持的枚举所得结果。
        PaymentOutcome outcome = parseOutcome(result);
        // 准备用于比较幂等请求的摘要：按固定字段顺序序列化请求并计算 SHA-256 幂等摘要所得结果。
        byte[] requestHash = requestHash(orderId, outcome);
        // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
        long actor = authorizePay();
        // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
        if (actor != userId) {
            // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
            throw payDenied();
        }

        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备此前已存在的记录或结果：查询该幂等键对应的历史处理记录所得结果。
            Optional<PaymentRecord> existing = paymentRepository.findByIdempotencyKey(normalizedKey);
            // 已存在同一幂等业务记录时进入重放或冲突判断，避免重复写入。
            if (existing.isPresent()) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckPay(actor);
                // 校验幂等内容后返回原有结果，内容不同时报告冲突所得结果。
                return replayOrConflict(existing.get(), actor, requestHash);
            }

            // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
            try {
                // 在独立事务内记录支付尝试，成功支付与订单状态变更保持原子性。
                PaymentResult created = transactionTemplate.execute(status -> createAttempt(
                        // 按调用顺序传入本次通过鉴权的操作者、清理首尾空白后的幂等键、订单编号、模拟支付结果、用于比较幂等请求的摘要。
                        actor, normalizedKey, orderId, outcome, requestHash));
                // 事务模板没有返回业务结果时视为内部异常，不能向客户端返回虚假的成功。
                if (created == null) {
                    // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
                    throw new IllegalStateException("Payment transaction returned no result.");
                }
                // 返回事务中新创建的业务结果。
                return created;
            // 捕获数据库唯一键竞争；此处按流程重查匹配幂等记录或返回业务冲突。
            } catch (DuplicateKeyException exception) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckPay(actor);
                // 准备并发请求先写入的幂等记录：查询该幂等键对应的历史处理记录所得结果。
                PaymentRecord raced = paymentRepository.findByIdempotencyKey(normalizedKey)
                        // 缺少所需数据时抛出对应业务异常，停止继续处理。
                        .orElseThrow(() -> conflict("Order already has a successful payment."));
                // 校验幂等内容后返回原有结果，内容不同时报告冲突所得结果。
                return replayOrConflict(raced, actor, requestHash);
            }
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw writeUnavailable();
        }
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 校验实时权限后读取本人订单最近的支付记录。
    public PaymentRecord getLatestOwned(long userId, long orderId) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorizeRead();
            // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
            if (actor != userId) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw readDenied();
            }
            // 当检查订单编号是否属于该用户所得结果时处理此分支。
            if (!paymentRepository.ownedOrderExists(actor, orderId)) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckRead(actor);
                // 当前范围内未找到资源，抛出未找到错误。
                throw notFound("Order was not found.");
            }
            // 准备支付记录：读取本人订单最近一次模拟支付记录所得结果。
            PaymentRecord payment = paymentRepository.findLatestOwnedByOrder(actor, orderId).orElse(null);
            // 支付记录未找到或未提供时进入错误或缺省处理。
            if (payment == null) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckRead(actor);
                // 当前范围内未找到资源，抛出未找到错误。
                throw notFound("Payment was not found.");
            }
            // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
            recheckRead(actor);
            // 返回支付记录。
            return payment;
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw readUnavailable();
        }
    }

    // 锁定本人订单并原子记录模拟支付与成功状态流转。
    private PaymentResult createAttempt(
            // 声明用户编号。
            long userId,
            // 声明防止重复处理的幂等键。
            String idempotencyKey,
            // 声明订单编号。
            long orderId,
            // 声明模拟支付结果。
            PaymentOutcome outcome,
            // 声明用于比较幂等请求的摘要。
            byte[] requestHash) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorizePay();
            // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
            if (actor != userId) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw payDenied();
            }
            // 准备订单数据：锁定属于当前用户的订单并读取状态和版本所得结果。
            PayableOrder order = paymentRepository.lockOwnedOrder(actor, orderId).orElse(null);
            // 订单数据未找到或未提供时进入错误或缺省处理。
            if (order == null) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckPay(actor);
                // 当前范围内未找到资源，抛出未找到错误。
                throw notFound("Order was not found.");
            }

            // 准备此前已存在的记录或结果：查询该幂等键对应的历史处理记录所得结果。
            Optional<PaymentRecord> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
            // 已存在同一幂等业务记录时进入重放或冲突判断，避免重复写入。
            if (existing.isPresent()) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckPay(actor);
                // 校验幂等内容后返回原有结果，内容不同时报告冲突所得结果。
                return replayOrConflict(existing.get(), actor, requestHash);
            }

            // 准备读取到的订单状态：把已规范化的状态文本或数值转换为对应业务类型所得结果。
            OrderStatus currentStatus = OrderStatus.valueOf(order.status());
            // 只有当前仍待支付的订单才能新增支付尝试，其他状态拒绝。
            if (currentStatus != OrderStatus.PENDING_PAYMENT) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckPay(actor);
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Only PENDING_PAYMENT orders can be paid.");
            }
            // 当模拟支付结果等于SUCCES时处理此分支。
            if (outcome == PaymentOutcome.SUCCESS
                    // 同时要求该起始状态到目标状态的迁移已在订单状态机中定义。
                    && !OrderStateMachine.canTransition(currentStatus, OrderStatus.PAID)) {
                // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                recheckPay(actor);
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Order cannot transition to PAID.");
            }

            // 准备支付记录编号：生成新的业务记录编号所得结果。
            long paymentId = idGenerator.nextId();
            // 准备支付业务号：固定文本“P”加编号的无符号文本，避免前端直接接收大整数。
            String paymentNo = "P" + Long.toUnsignedString(paymentId);
            // 仅模拟支付成功时记录支付时间，失败或取消保持空值。
            Instant paidAt = outcome == PaymentOutcome.SUCCESS ? Instant.now() : null;
            // 仅成功支付生成模拟渠道交易编号，失败或取消不冒充渠道成功交易。
            String externalTxnNo = outcome == PaymentOutcome.SUCCESS ? "MOCK-" + paymentNo : null;
            // 保存本次模拟支付尝试及请求摘要。
            paymentRepository.insertPayment(new NewPayment(
                    // 在当前参数位置传入支付记录编号。
                    paymentId,
                    // 在当前参数位置传入支付业务号。
                    paymentNo,
                    // 在当前参数位置传入订单数据中的记录编号。
                    order.id(),
                    // 在当前参数位置传入模拟支付结果中的名称的文本值。
                    outcome.name(),
                    // 在当前参数位置传入订单数据中的应付金额。
                    order.payableAmount(),
                    // 在当前参数位置传入防止重复处理的幂等键。
                    idempotencyKey,
                    // 在当前参数位置传入模拟渠道交易编号。
                    externalTxnNo,
                    // 在当前参数位置传入用于比较幂等请求的摘要。
                    requestHash,
                    // 将模拟支付结果映射为接口响应码。
                    responseCode(outcome),
                    // 在当前参数位置传入支付成功时间。
                    paidAt));

            // 成功支付才推进订单已支付状态并记录状态日志，失败与取消只保存支付尝试。
            if (outcome == PaymentOutcome.SUCCESS) {
                // 按预期版本推进待支付订单，状态或版本已变时拒绝并回滚本次支付尝试。
                if (!paymentRepository.markOrderPaid(order.id(), order.version(), paidAt)) {
                    // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
                    recheckPay(actor);
                    // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                    throw conflict("Order state changed before payment completed.");
                }
            }
            // 在当前参数位置传入在返回或写入边界重新确认身份与实时授权。
            recheckPay(actor);
            // 成功支付才推进订单已支付状态并记录状态日志，失败与取消只保存支付尝试。
            if (outcome == PaymentOutcome.SUCCESS) {
                // 保存订单状态变更的审计日志。
                paymentRepository.insertStatusLog(new PaymentStatusLog(
                        // 生成新的业务记录编号。
                        idGenerator.nextId(),
                        // 在当前参数位置传入订单数据中的记录编号。
                        order.id(),
                        // 在当前参数位置传入本次通过鉴权的操作者。
                        actor,
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "Mock payment succeeded",
                        // 优先复用格式合格的当前链路号，否则生成新编号。
                        currentTraceId()));
            }

            // 准备事务中新创建的业务结果：查询该幂等键对应的历史处理记录所得结果。
            PaymentRecord created = paymentRepository.findByIdempotencyKey(idempotencyKey)
                    // 缺少所需数据时抛出对应业务异常，停止继续处理。
                    .orElseThrow(() -> new IllegalStateException("Created payment could not be reloaded."));
            // 返回模拟支付记录及重放标记，供接口区分首次处理与重复请求。
            return new PaymentResult(created, false);
        // 捕获数据库唯一键竞争；此处按流程重查匹配幂等记录或返回业务冲突。
        } catch (DuplicateKeyException exception) {
            // 以“捕获的底层异常”终止当前流程，保留对应业务错误语义。
            throw exception;
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw writeUnavailable();
        }
    }

    // 校验原请求主体与摘要，决定重放原结果或报告幂等冲突。
    private PaymentResult replayOrConflict(
            // 声明此前已存在的记录或结果。
            PaymentRecord existing,
            // 声明用户编号。
            long userId,
            // 声明用于比较幂等请求的摘要。
            byte[] requestHash) {
        // 原支付记录不属于当前用户或请求摘要不同，则拒绝用同一键重放别人的支付结果。
        if (existing.userId() != userId || !Arrays.equals(existing.requestHash(), requestHash)) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Idempotency-Key was reused with a different payment request.");
        }
        // 返回模拟支付记录及重放标记，供接口区分首次处理与重复请求。
        return new PaymentResult(existing, true);
    }

    // 把请求中的模拟支付结果解析为受支持的枚举。
    private PaymentOutcome parseOutcome(String value) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 返回清理外部状态编码并解析为受支持的枚举所得结果。
            return PaymentOutcome.fromCode(value);
        // 捕获 IllegalArgumentException exception，按该业务入口的失败语义处理。
        } catch (IllegalArgumentException exception) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入参数格式或边界校验失败。
                    ErrorCode.VALIDATION_FAILED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "result must be SUCCESS, FAILED, or CANCELLED.");
        }
    }

    // 按固定字段顺序序列化请求并计算 SHA-256 幂等摘要。
    private byte[] requestHash(long orderId, PaymentOutcome outcome) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 初始化字段有序的摘要输入映射，用于按字段名稳定排序后计算摘要。
            Map<String, String> canonical = new TreeMap<>();
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("orderId", Long.toUnsignedString(orderId));
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("result", outcome.name());
            // 返回计算用于稳定比较请求内容的 SHA-256 摘要所得结果。
            return sha256(objectMapper.writeValueAsBytes(canonical));
        // 捕获 Exception exception，按该业务入口的失败语义处理。
        } catch (Exception exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Unable to hash mock-payment request.", exception);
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

    // 将模拟支付结果映射为接口响应码。
    private static String responseCode(PaymentOutcome outcome) {
        // 根据枚举值选择下方对应的业务响应码。
        return switch (outcome) {
            // 对模拟支付成功选择对应结果或错误说明。
            case SUCCESS -> "MOCK_SUCCESS";
            // 对模拟支付失败选择对应结果或错误说明。
            case FAILED -> "MOCK_FAILED";
            // 对订单或支付已取消选择对应结果或错误说明。
            case CANCELLED -> "MOCK_CANCELLED";
        };
    }

    // 要求提供长度合格的幂等键并清理首尾空白。
    private static String requireIdempotencyKey(String value) {
        // 待处理的输入值未找到或未提供时进入错误或缺省处理。
        if (value == null) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Idempotency-Key is required.");
        }
        // 准备去掉首尾空白的输入值：输入文本清除首尾空白后的值。
        String trimmed = value.trim();
        // 当当前集合或可选结果为空的判断，或当前文本或字节数组的长度大于64 这一固定数值时处理此分支。
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入参数格式或边界校验失败。
                    ErrorCode.VALIDATION_FAILED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Idempotency-Key must be between 1 and 64 characters.");
        }
        // 返回去掉首尾空白的输入值。
        return trimmed;
    }

    // 计算用于稳定比较请求内容的 SHA-256 摘要。
    private static byte[] sha256(byte[] value) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 对规范化请求字节执行 SHA-256 并返回摘要。
            return MessageDigest.getInstance("SHA-256").digest(value);
        // 捕获 NoSuchAlgorithmException exception，按该业务入口的失败语义处理。
        } catch (NoSuchAlgorithmException exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    // 按本次支付操作所需的数据库权限确认当前操作者。
    private long authorizePay() {
        // 返回按声明方法逐项转换authorize(paymentRepository数据。
        return authorize(paymentRepository::canPayOwnOrder, this::payDenied, this::writeUnavailable);
    }

    // 按本次读取操作所需的数据库权限确认当前操作者。
    private long authorizeRead() {
        // 返回按声明方法逐项转换authorize(paymentRepository数据。
        return authorize(paymentRepository::canReadOwnOrder, this::readDenied, this::readUnavailable);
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
    private void recheckPay(long actor) {
        // 最终复验身份与入口操作者不一致时拒绝，避免处理中切换账号。
        if (authorizePay() != actor) {
            // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
            throw payDenied();
        }
    }

    // 在本次操作边界重新校验当前身份和对应权限，身份变化或撤权时抛错。
    private void recheckRead(long actor) {
        // 最终复验身份与入口操作者不一致时拒绝，避免处理中切换账号。
        if (authorizeRead() != actor) {
            // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
            throw readDenied();
        }
    }

    // 构造固定业务说明的拒绝访问异常，避免继续处理未获授权的操作。
    private ApiException payDenied() {
        // 返回拒绝访问异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order pay permission is required.");
    }

    // 构造固定业务说明的拒绝访问异常，避免继续处理未获授权的操作。
    private ApiException readDenied() {
        // 返回拒绝访问异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order read permission is required.");
    }

    // 将依赖或事务故障表示为依赖不可用错误，保留该接口的固定错误说明。
    private ApiException writeUnavailable() {
        // 返回依赖不可用异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order pay is currently unavailable.");
    }

    // 将依赖或事务故障表示为依赖不可用错误，保留该接口的固定错误说明。
    private ApiException readUnavailable() {
        // 返回依赖不可用异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order payment is currently unavailable.");
    }

    // 构造业务资源不存在或不属于当前访问范围的未找到错误。
    private ApiException notFound(String message) {
        // 返回资源未找到异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    // 构造状态版本或幂等请求不一致的业务冲突错误。
    private ApiException conflict(String message) {
        // 返回业务状态冲突异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
