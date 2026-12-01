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
// 引入 CheckoutAddressRevision，用于封装结算地址版本与密文，供下单发现预览后发生的地址变化。
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
// 引入 CheckoutPreviewSnapshot，用于保存预览时用户地址版本商品价格数量金额及有效期，作为后续下单的比对依据。
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
// 引入 CheckoutPreviewStore，用于结算预览快照的限时保存查找与失效端口。
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
// 引入 OrderRepository，用于定义本人订单读写、下单地址商品复验、库存预占及订单事务消息的数据访问契约。
import com.example.smartmall.trade.domain.OrderRepository;
// 引入 InventoryReserveLog，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderRepository.InventoryReserveLog;
// 引入 InventoryRow，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderRepository.InventoryRow;
// 引入 NewOrder，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderRepository.NewOrder;
// 引入 NewOrderAddress，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderRepository.NewOrderAddress;
// 引入 NewOrderItem，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderRepository.NewOrderItem;
// 引入 NewOrderStatusLog，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderRepository.NewOrderStatusLog;
// 引入 OrderCreatedEvent，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderRepository.OrderCreatedEvent;
// 引入 SkuSellableFacts，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderRepository.SkuSellableFacts;
// 引入 PlacedOrder，用于汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
import com.example.smartmall.trade.domain.PlacedOrder;
// 引入 TradeIdGenerator，用于为交易持久化记录提供全局编号的端口。
import com.example.smartmall.trade.domain.TradeIdGenerator;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 引入 StandardCharsets，供本文件的业务数据访问或测试协作使用。
import java.nio.charset.StandardCharsets;
// 使用 MessageDigest 生成安全随机凭证或计算请求摘要。
import java.security.MessageDigest;
// 使用 NoSuchAlgorithmException 生成安全随机凭证或计算请求摘要。
import java.security.NoSuchAlgorithmException;
// 使用 Duration 表示或计算业务时间。
import java.time.Duration;
// 使用 Arrays 保存集合可选结果或处理编码。
import java.util.Arrays;
// 使用 HexFormat 保存集合可选结果或处理编码。
import java.util.HexFormat;
// 使用 LinkedHashMap 保存集合可选结果或处理编码。
import java.util.LinkedHashMap;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 TreeMap 保存集合可选结果或处理编码。
import java.util.TreeMap;
// 使用 Logger 记录业务运行和异常日志。
import org.slf4j.Logger;
// 使用 LoggerFactory 记录业务运行和异常日志。
import org.slf4j.LoggerFactory;
// 使用 DataAccessException 识别数据库故障或唯一键竞争。
import org.springframework.dao.DataAccessException;
// 引入 DuplicateKeyException，用于数据库唯一键冲突异常，模拟并发写入或重复扣减。
import org.springframework.dao.DuplicateKeyException;
// 使用 StringRedisTemplate 存储预览快照或协调下单锁。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Service，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Service;
// 引入 PlatformTransactionManager，用于测试事务管理器，用提交与回滚回调核验事务行为。
import org.springframework.transaction.PlatformTransactionManager;
// 使用 TransactionDefinition 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionDefinition;
// 使用 TransactionException 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionException;
// 使用 TransactionSynchronization 声明或控制数据库事务边界。
import org.springframework.transaction.support.TransactionSynchronization;
// 使用 TransactionSynchronizationManager 声明或控制数据库事务边界。
import org.springframework.transaction.support.TransactionSynchronizationManager;
// 引入 TransactionTemplate，用于围绕回调代码建立提交回滚边界的事务模板。
import org.springframework.transaction.support.TransactionTemplate;

// 将业务编排服务交给 Spring 容器管理。
@Service
// 用请求摘要和数据库唯一约束实现幂等下单，在事务内保存订单并分仓预占库存。
public class OrderCreateService {

    // 为当前类创建日志记录器，用于记录扫描结果或依赖异常。
    private static final Logger LOG = LoggerFactory.getLogger(OrderCreateService.class);
    // 准备下单互斥锁的 Redis 键前缀：固定文本“smart-mall:order-create:v1:”。
    private static final String LOCK_PREFIX = "smart-mall:order-create:v1:";
    // 准备下单互斥锁的自动失效时长：60 秒。
    private static final Duration LOCK_TTL = Duration.ofSeconds(60);
    // 准备订单初始待支付状态码：等待用户支付。
    private static final String PENDING_PAYMENT = "PENDING_PAYMENT";

    // 保存结算预览校验服务依赖或数据，供本类方法复用。
    private final CheckoutPreviewService previewService;
    // 保存结算预览快照存储依赖或数据，供本类方法复用。
    private final CheckoutPreviewStore previewStore;
    // 保存订单数据访问接口依赖或数据，供本类方法复用。
    private final OrderRepository orderRepository;
    // 保存业务记录编号生成器依赖或数据，供本类方法复用。
    private final TradeIdGenerator idGenerator;
    // 保存链路追踪编号生成器依赖或数据，供本类方法复用。
    private final TraceIdGenerator traceIdGenerator;
    // 保存Redis 字符串操作入口依赖或数据，供本类方法复用。
    private final StringRedisTemplate redisTemplate;
    // 保存JSON 序列化与反序列化工具依赖或数据，供本类方法复用。
    private final ObjectMapper objectMapper;
    // 保存显式管理事务边界的模板依赖或数据，供本类方法复用。
    private final TransactionTemplate transactionTemplate;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public OrderCreateService(
            // 声明结算预览校验服务。
            CheckoutPreviewService previewService,
            // 声明结算预览快照存储。
            CheckoutPreviewStore previewStore,
            // 声明订单数据访问接口。
            OrderRepository orderRepository,
            // 声明业务记录编号生成器。
            TradeIdGenerator idGenerator,
            // 声明链路追踪编号生成器。
            TraceIdGenerator traceIdGenerator,
            // 声明Redis 字符串操作入口。
            StringRedisTemplate redisTemplate,
            // 声明JSON 序列化与反序列化工具。
            ObjectMapper objectMapper,
            // 声明事务管理器。
            PlatformTransactionManager transactionManager,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider principals) {
        // 保存构造注入的结算预览校验服务，供后续业务步骤复用。
        this.previewService = previewService;
        // 保存构造注入的结算预览快照存储，供后续业务步骤复用。
        this.previewStore = previewStore;
        // 保存构造注入的订单数据访问接口，供后续业务步骤复用。
        this.orderRepository = orderRepository;
        // 保存构造注入的业务记录编号生成器，供后续业务步骤复用。
        this.idGenerator = idGenerator;
        // 保存构造注入的链路追踪编号生成器，供后续业务步骤复用。
        this.traceIdGenerator = traceIdGenerator;
        // 保存构造注入的Redis 字符串操作入口，供后续业务步骤复用。
        this.redisTemplate = redisTemplate;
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

    // 规范化请求并查找幂等订单，使用可用的 Redis 锁及独立事务完成下单。
    public OrderCreateResult create(
            // 声明用户编号。
            long userId,
            // 声明防止重复处理的幂等键。
            String idempotencyKey,
            // 声明结算预览凭证。
            String previewToken,
            // 声明收货地址编号。
            long addressId,
            // 声明用户订单备注。
            String remark) {
        // 准备清理首尾空白后的幂等键：要求提供长度合格的幂等键并清理首尾空白所得结果。
        String normalizedKey = requireIdempotencyKey(idempotencyKey);
        // 准备清理空白并校验长度后的备注：将空白备注转为空值，其余备注校验最大长度所得结果。
        String normalizedRemark = normalizeRemark(remark);
        // 准备用于比较幂等请求的摘要：按固定字段顺序序列化请求并计算 SHA-256 幂等摘要所得结果。
        byte[] requestHash = requestHash(addressId, previewToken, normalizedRemark);
        // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
        long actor = authorize();
        // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
        if (actor != userId) {
            // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
            throw denied();
        }

        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备此前已存在的记录或结果：按用户与幂等键查找已创建订单所得结果。
            Optional<PlacedOrder> existing = orderRepository.findByUserAndIdempotencyKey(
                    // 按调用顺序传入本次通过鉴权的操作者、清理首尾空白后的幂等键。
                    actor, normalizedKey);
            // 已存在同一幂等业务记录时进入重放或冲突判断，避免重复写入。
            if (existing.isPresent()) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 校验幂等内容后返回原有结果，内容不同时报告冲突所得结果。
                return replayOrConflict(existing.get(), requestHash);
            }

            // 以用户编号和幂等键区分下单锁，协调同一请求的并发进入。
            String lockKey = LOCK_PREFIX + Long.toUnsignedString(actor) + ":" + normalizedKey;
            // 记录 Redis 锁是否取得；未取得时仍靠数据库唯一约束处理幂等竞争。
            boolean locked = tryLock(lockKey);
            // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
            try {
                // 准备此前已存在的记录或结果：按用户与幂等键查找已创建订单所得结果。
                existing = orderRepository.findByUserAndIdempotencyKey(actor, normalizedKey);
                // 已存在同一幂等业务记录时进入重放或冲突判断，避免重复写入。
                if (existing.isPresent()) {
                    // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                    recheck(actor);
                    // 校验幂等内容后返回原有结果，内容不同时报告冲突所得结果。
                    return replayOrConflict(existing.get(), requestHash);
                }
                // 准备结算预览快照：校验预览凭证存在属于当前用户且尚未到期所得结果。
                CheckoutPreviewSnapshot snapshot = previewService.requireValid(actor, previewToken);
                // 请求地址与预览绑定地址不一致时拒绝，避免使用另一个地址绕过预览校验。
                if (snapshot.addressId() != addressId) {
                    // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                    recheck(actor);
                    // 未找到符合本次预览要求的本人地址。
                    throw addressNotFound();
                }
                // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
                try {
                    // 进入独立事务完成订单创建，事务回滚时库存预占和订单快照一并回滚。
                    PlacedOrder created = transactionTemplate.execute(status -> placeOrder(
                            // 按调用顺序传入本次通过鉴权的操作者、清理首尾空白后的幂等键、结算预览凭证、收货地址编号、清理空白并校验长度后的备注。
                            actor, normalizedKey, previewToken, addressId, normalizedRemark,
                            // 按调用顺序传入结算预览快照、用于比较幂等请求的摘要。
                            snapshot, requestHash));
                    // 返回已创建订单及重放标记，供接口区分首次下单与重复请求。
                    return new OrderCreateResult(created, false);
                // 捕获数据库唯一键竞争；此处按流程重查匹配幂等记录或返回业务冲突。
                } catch (DuplicateKeyException exception) {
                    // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                    recheck(actor);
                    // 准备并发请求先写入的幂等记录：按用户与幂等键查找已创建订单所得结果。
                    PlacedOrder raced = orderRepository.findByUserAndIdempotencyKey(actor, normalizedKey)
                            // 缺少所需数据时抛出对应业务异常，停止继续处理。
                            .orElseThrow(() -> exception);
                    // 校验幂等内容后返回原有结果，内容不同时报告冲突所得结果。
                    return replayOrConflict(raced, requestHash);
                }
            // 无论本次处理是否成功，都执行下方的资源或锁释放逻辑。
            } finally {
                // 只有本次确实设置了 Redis 锁时才尝试释放。
                if (locked) {
                    // 释放已取得的 Redis 下单锁并记录失败日志。
                    releaseLock(lockKey);
                }
            }
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw writeUnavailable();
        }
    }

    // 在事务中委托订单写入并保留唯一键竞争异常。
    private PlacedOrder placeOrder(
            // 声明用户编号。
            long userId,
            // 声明防止重复处理的幂等键。
            String idempotencyKey,
            // 声明结算预览凭证。
            String previewToken,
            // 声明收货地址编号。
            long addressId,
            // 声明用户订单备注。
            String remark,
            // 声明结算预览快照。
            CheckoutPreviewSnapshot snapshot,
            // 声明用于比较幂等请求的摘要。
            byte[] requestHash) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 返回复验地址商品价格与库存，原子保存订单预占快照和事务消息所得结果。
            return writeOrder(
                    // 按调用顺序传入用户编号、防止重复处理的幂等键、结算预览凭证、收货地址编号、用户订单备注、结算预览快照、用于比较幂等请求的摘要。
                    userId, idempotencyKey, previewToken, addressId, remark, snapshot, requestHash);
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

    // 复验地址商品价格与库存，原子保存订单预占快照和事务消息。
    private PlacedOrder writeOrder(
            // 声明用户编号。
            long userId,
            // 声明防止重复处理的幂等键。
            String idempotencyKey,
            // 声明结算预览凭证。
            String previewToken,
            // 声明收货地址编号。
            long addressId,
            // 声明用户订单备注。
            String remark,
            // 声明结算预览快照。
            CheckoutPreviewSnapshot snapshot,
            // 声明用于比较幂等请求的摘要。
            byte[] requestHash) {
        // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
        long actor = authorize();
        // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
        if (actor != userId) {
            // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
            throw denied();
        }
        // 锁定用户时发现账号无效或不存在，先复验权限再按接口规则处理。
        if (!orderRepository.lockActiveUser(actor)) {
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(actor);
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User account was not found.");
        }

        // 准备收货地址数据：锁定本人收货地址并读取其版本及密文快照所得结果。
        CheckoutAddressRevision address = orderRepository.lockOwnedAddress(actor, addressId)
                // 不存在可选结果时使用声明的缺省值。
                .orElse(null);
        // 收货地址数据未找到或未提供时进入错误或缺省处理。
        if (address == null) {
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(actor);
            // 未找到符合本次预览要求的本人地址。
            throw addressNotFound();
        }
        // 地址在预览之后被修改时要求重新预览，防止沿用旧地址版本下单。
        if (!address.updatedAt().equals(snapshot.addressUpdatedAt())) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Shipping address changed after checkout preview.");
        }

        // 准备涉及的规格编号集合：当前业务明细的逐项处理流。
        List<Long> skuIds = snapshot.items().stream()
                // 逐项映射为规格商品编号字段的逐项提取。
                .map(CheckoutPreviewSnapshot.Item::skuId)
                // 在此参数位置读取按编号排序以保持查询和后续加锁次序稳定。
                .sorted()
                // 在此参数位置读取去掉重复规格编号，避免重复查询或预占。
                .distinct()
                // 将前面的逐项处理结果收集为列表。
                .toList();
        // 初始化按规格编号索引的当前可售事实，用于按写入顺序保存业务数据。
        Map<Long, SkuSellableFacts> factsBySku = new LinkedHashMap<>();
        // 逐项处理批量读取规格商品价格可售状态与可用库存所得结果，每次取出一个规格当前可售事实。
        for (SkuSellableFacts facts : orderRepository.findSkuSellableFacts(skuIds)) {
            // 把本项字段或分组写入按规格编号索引的当前可售事实，供后续查找或摘要计算。
            factsBySku.put(facts.skuId(), facts);
        }
        // 逐项处理结算预览快照中的商品明细集合，每次取出一个当前商品明细。
        for (CheckoutPreviewSnapshot.Item item : snapshot.items()) {
            // 准备规格当前可售事实：从按规格编号索引的当前可售事实按当前明细或编号读取的值。
            SkuSellableFacts facts = factsBySku.get(item.skuId());
            // 规格当前可售事实未找到或未提供时进入错误或缺省处理。
            if (facts == null) {
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("SKU is no longer available for order creation.");
            }
            // 规格所属商品在预览后改变时拒绝下单，保护明细快照的一致性。
            if (facts.productId() != item.productId()) {
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("SKU product binding changed after checkout preview.");
            }
            // 商品或规格已不可售时拒绝下单，预览成功不替代下单时的当前状态检查。
            if (!facts.productOnSale() || !facts.skuEnabled()) {
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Product or SKU is no longer sellable.");
            }
            // 当前价格与预览单价不一致时拒绝，要求用户确认最新价格。
            if (facts.salePrice().compareTo(item.unitPrice()) != 0) {
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("SKU price changed after checkout preview.");
            }
            // 当前全仓可用库存不足以满足该预览商品数量时拒绝下单。
            if (facts.availableQuantity() < item.quantity()) {
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Requested quantity exceeds currently available stock.");
            }
        }

        // 准备订单编号：生成新的业务记录编号所得结果。
        long orderId = idGenerator.nextId();
        // 准备订单业务号：固定文本“O”加编号的无符号文本，避免前端直接接收大整数。
        String orderNo = "O" + Long.toUnsignedString(orderId);
        // 准备本次操作的链路追踪编号：优先复用格式合格的当前链路号，否则生成新编号所得结果。
        String traceId = currentTraceId();
        // 写入待支付订单主记录及幂等请求摘要。
        orderRepository.insertOrder(new NewOrder(
                // 在当前参数位置传入订单编号。
                orderId,
                // 在当前参数位置传入订单业务号。
                orderNo,
                // 在当前参数位置传入本次通过鉴权的操作者。
                actor,
                // 在当前参数位置传入结算预览快照中的商品金额合计。
                snapshot.goodsAmount(),
                // 在当前参数位置传入结算预览快照中的运费金额。
                snapshot.freightAmount(),
                // 在当前参数位置传入结算预览快照中的应付金额。
                snapshot.payAmount(),
                // 在当前参数位置传入防止重复处理的幂等键。
                idempotencyKey,
                // 在当前参数位置传入用于比较幂等请求的摘要。
                requestHash,
                // 计算用于稳定比较请求内容的 SHA-256 摘要。
                sha256(previewToken.getBytes(StandardCharsets.US_ASCII)),
                // 在当前参数位置传入用户订单备注。
                remark));
        // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
        recheck(actor);

        // 按仓库和规格的固定次序锁定库存行，准备在事务内分仓预占。
        List<InventoryRow> lockedRows = orderRepository.lockInventoryRows(skuIds);

        // 初始化各规格尚待分配的预占数量，用于按写入顺序保存业务数据。
        Map<Long, Integer> remainingBySku = new LinkedHashMap<>();
        // 逐项处理结算预览快照中的商品明细集合，每次取出一个当前商品明细。
        for (CheckoutPreviewSnapshot.Item item : snapshot.items()) {
            // 按规格累加本订单还需预占的数量，为分仓分配做准备。
            remainingBySku.merge(item.skuId(), item.quantity(), Integer::sum);
        }

        // 逐项处理锁定后的各仓库库存余额，每次取出一个当前数据库记录。
        for (InventoryRow row : lockedRows) {
            // 读取当前规格尚未分配的购买数量，以便继续从这个仓库分配。
            Integer remaining = remainingBySku.get(row.skuId());
            // 当前规格已分配完成或没有待分配需求时跳过该仓库存。
            if (remaining == null || remaining <= 0) {
                // 当前项无需处理，跳到下一项继续分配或校验。
                continue;
            }
            // 本仓最多分配剩余需求与本仓可用库存中的较小值，避免超额预占。
            int allocate = Math.min(remaining, row.availableQty());
            // 本仓没有可分配的可用数量时继续检查后续仓库。
            if (allocate <= 0) {
                // 当前项无需处理，跳到下一项继续分配或校验。
                continue;
            }
            // 增加库存预占量并推进库存版本。
            orderRepository.reserveInventory(row.inventoryId(), allocate);
            // 写入下单预占库存的审计流水。
            orderRepository.insertInventoryLog(new InventoryReserveLog(
                    // 生成新的业务记录编号。
                    idGenerator.nextId(),
                    // 在当前参数位置传入当前数据库记录中的仓库编号。
                    row.warehouseId(),
                    // 在当前参数位置传入当前数据库记录中的规格商品编号。
                    row.skuId(),
                    // 在当前参数位置传入订单编号。
                    orderId,
                    // 按订单仓库规格生成库存预占幂等键，必要时压缩为摘要。
                    reserveIdempotencyKey(orderId, row.warehouseId(), row.skuId()),
                    // 在当前参数位置传入当前仓库本次分配的预占数量。
                    allocate,
                    // 在当前参数位置传入当前数据库记录中的现存库存数量。
                    row.onHandQty(),
                    // 在当前参数位置传入当前数据库记录中的现存库存数量。
                    row.onHandQty(),
                    // 在当前参数位置传入当前数据库记录中的预占库存数量。
                    row.reservedQty(),
                    // 记录本次预占后的数量：原预占量加本仓新分配数量。
                    row.reservedQty() + allocate,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Reserve stock for order " + orderNo,
                    // 在当前参数位置传入本次通过鉴权的操作者。
                    actor,
                    // 在当前参数位置传入本次操作的链路追踪编号。
                    traceId));
            // 从该规格尚待分配数量中扣除本仓已成功预占的数量。
            remainingBySku.put(row.skuId(), remaining - allocate);
        }
        // 逐项处理逐个取得映射中的业务键与对应数量所得结果，每次取出一个当前键值条目。
        for (Map.Entry<Long, Integer> entry : remainingBySku.entrySet()) {
            // 遍历全部已锁库存后仍有未满足需求时抛冲突，使此前所有预占和订单写入回滚。
            if (entry.getValue() > 0) {
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Requested quantity exceeds currently available stock.");
            }
        }

        // 逐项处理结算预览快照中的商品明细集合，每次取出一个当前商品明细。
        for (CheckoutPreviewSnapshot.Item item : snapshot.items()) {
            // 准备规格当前可售事实：从按规格编号索引的当前可售事实按当前明细或编号读取的值。
            SkuSellableFacts facts = factsBySku.get(item.skuId());
            // 计算明细金额，使用 BigDecimal 保持金额精度。
            BigDecimal lineAmount = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
            // 保存商品价格规格等下单时的明细快照。
            orderRepository.insertOrderItem(new NewOrderItem(
                    // 生成新的业务记录编号。
                    idGenerator.nextId(),
                    // 在当前参数位置传入订单编号。
                    orderId,
                    // 在当前参数位置传入当前商品明细中的商品编号。
                    item.productId(),
                    // 在当前参数位置传入当前商品明细中的规格商品编号。
                    item.skuId(),
                    // 在当前参数位置传入规格当前可售事实中的商品业务号。
                    facts.productNo(),
                    // 在当前参数位置传入规格当前可售事实中的规格编码。
                    facts.skuCode(),
                    // 在当前参数位置传入规格当前可售事实中的商品标题。
                    facts.title(),
                    // 在当前参数位置传入按“规格当前可售事实中的商品规格 JSON等于空值”选择固定文本“{}”或规格当前可售事实中的商品规格 JSON。
                    facts.specJson() == null ? "{}" : facts.specJson(),
                    // 在当前参数位置传入规格当前可售事实中的商品图片对象键。
                    facts.imageObjectKey(),
                    // 在当前参数位置传入当前商品明细中的下单单价。
                    item.unitPrice(),
                    // 在当前参数位置传入当前商品明细中的本行商品数量。
                    item.quantity(),
                    // 在当前参数位置传入明细金额。
                    lineAmount));
        }

        // 准备地址快照摘要：对地址各密文和区划编码构造稳定摘要所得结果。
        byte[] snapshotHash = addressSnapshotHash(address);
        // 保存本次下单收货地址的密文快照。
        orderRepository.insertOrderAddress(new NewOrderAddress(
                // 生成新的业务记录编号。
                idGenerator.nextId(),
                // 在当前参数位置传入订单编号。
                orderId,
                // 返回收货人密文字节副本以保护快照。
                address.receiverCipher(),
                // 返回联系电话密文字节副本以保护快照。
                address.phoneCipher(),
                // 返回联系电话摘要副本以保护快照。
                address.phoneHash(),
                // 在当前参数位置传入收货地址数据中的省级区划编码。
                address.provinceCode(),
                // 在当前参数位置传入收货地址数据中的市级区划编码。
                address.cityCode(),
                // 在当前参数位置传入收货地址数据中的区县区划编码。
                address.districtCode(),
                // 返回详细地址密文字节副本以保护快照。
                address.detailCipher(),
                // 在当前参数位置传入地址快照摘要。
                snapshotHash));

        // 保存订单状态变更的审计日志。
        orderRepository.insertStatusLog(new NewOrderStatusLog(
                // 生成新的业务记录编号。
                idGenerator.nextId(),
                // 在当前参数位置传入订单编号。
                orderId,
                // 在当前参数位置传入订单初始待支付状态码。
                PENDING_PAYMENT,
                // 在当前参数位置传入本次通过鉴权的操作者。
                actor,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "USER",
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Order created",
                // 在当前参数位置传入本次操作的链路追踪编号。
                traceId));
        // 将订单创建事件写入事务消息表。
        orderRepository.insertOrderCreatedEvent(new OrderCreatedEvent(
                // 生成新的业务记录编号。
                idGenerator.nextId(),
                // 在当前参数位置传入链路追踪编号生成器中的允许流转的后续状态集合。
                traceIdGenerator.next(),
                // 在当前参数位置传入订单编号。
                orderId,
                // 序列化订单创建事件所需的业务字段。
                orderCreatedPayload(orderId, orderNo, snapshot.payAmount())));

        // 移除本次成功下单的勾选购物车条目。
        orderRepository.deleteSelectedCartLines(actor, skuIds);
        // 注册提交后失效预览，事务失败时保留凭证供正确重试。
        deletePreviewAfterCommit(previewToken);

        // 返回按用户与幂等键查找已创建订单所得结果。
        return orderRepository.findByUserAndIdempotencyKey(actor, idempotencyKey)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new IllegalStateException("Created order could not be reloaded"));
    }

    // 事务成功提交后移除结算预览，避免回滚时提前失效。
    private void deletePreviewAfterCommit(String previewToken) {
        // 没有事务同步上下文时直接删除预览；正常事务路径在提交回调中删除。
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            // 按凭证删除已消费的结算预览快照。
            previewStore.delete(previewToken);
            // 本分支已经处理完毕，提前返回以避免再走后续逻辑。
            return;
        }
        // 注册数据库事务同步回调，让 Redis 预览仅在订单成功提交后失效。
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            // 实现父接口契约或替换记录的默认方法。
            @Override
            // 提交成功后删除预览，清理失败仅记录日志。
            public void afterCommit() {
                // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
                try {
                    // 按凭证删除已消费的结算预览快照。
                    previewStore.delete(previewToken);
                // 捕获 RuntimeException exception，按该业务入口的失败语义处理。
                } catch (RuntimeException exception) {
                    // 记录本次业务结果或依赖失败的必要上下文，便于定位问题。
                    LOG.warn("checkout_preview_post_commit_delete_failed exceptionType={}",
                            // 仅取异常类型名作为日志信息，避免输出底层敏感连接详情。
                            exception.getClass().getSimpleName());
                }
            }
        });
    }

    // 校验原请求主体与摘要，决定重放原结果或报告幂等冲突。
    private OrderCreateResult replayOrConflict(PlacedOrder existing, byte[] requestHash) {
        // 同一幂等键对应的原请求摘要与本次不同，报告键复用冲突而不重放旧订单。
        if (!Arrays.equals(existing.requestHash(), requestHash)) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Idempotency-Key was reused with a different request payload.");
        }
        // 返回已创建订单及重放标记，供接口区分首次下单与重复请求。
        return new OrderCreateResult(existing, true);
    }

    // 尝试设置带过期时间的 Redis 下单锁，Redis 故障时返回未取得锁。
    private boolean tryLock(String lockKey) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备Redis 是否成功设置下单锁：取得 Redis 字符串值操作入口所得结果。
            Boolean acquired = redisTemplate.opsForValue()
                    // 只有锁键不存在时写入带过期时间的标记，尝试取得下单锁。
                    .setIfAbsent(lockKey, "1", LOCK_TTL);
            // 返回比较记录各业务字段，字节数组按内容比较所得结果。
            return Boolean.TRUE.equals(acquired);
        // 捕获 RuntimeException exception，按该业务入口的失败语义处理。
        } catch (RuntimeException exception) {
            // 记录本次业务结果或依赖失败的必要上下文，便于定位问题。
            LOG.warn("order_create_lock_failed exceptionType={}", exception.getClass().getSimpleName());
            // 本次条件未满足或未完成变更，返回假。
            return false;
        }
    }

    // 释放已取得的 Redis 下单锁并记录失败日志。
    private void releaseLock(String lockKey) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 按凭证删除已消费的结算预览快照。
            redisTemplate.delete(lockKey);
        // 捕获 RuntimeException exception，按该业务入口的失败语义处理。
        } catch (RuntimeException exception) {
            // 记录本次业务结果或依赖失败的必要上下文，便于定位问题。
            LOG.warn("order_create_lock_release_failed exceptionType={}", exception.getClass().getSimpleName());
        }
    }

    // 按固定字段顺序序列化请求并计算 SHA-256 幂等摘要。
    private byte[] requestHash(long addressId, String previewToken, String remark) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 初始化字段有序的摘要输入映射，用于按字段名稳定排序后计算摘要。
            Map<String, String> canonical = new TreeMap<>();
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("addressId", Long.toUnsignedString(addressId));
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("previewToken", previewToken);
            // 用户订单备注已提供时才应用该可选值。
            if (remark != null) {
                // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
                canonical.put("remark", remark);
            }
            // 返回计算用于稳定比较请求内容的 SHA-256 摘要所得结果。
            return sha256(objectMapper.writeValueAsBytes(canonical));
        // 捕获 Exception exception，按该业务入口的失败语义处理。
        } catch (Exception exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Unable to hash order create request", exception);
        }
    }

    // 对地址各密文和区划编码构造稳定摘要。
    private byte[] addressSnapshotHash(CheckoutAddressRevision address) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 初始化字段有序的摘要输入映射，用于按字段名稳定排序后计算摘要。
            Map<String, String> canonical = new TreeMap<>();
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("cityCode", address.cityCode());
            // 构造当前测试声明的值或参数组合。
            canonical.put("detailCipher", HexFormat.of().formatHex(address.detailCipher()));
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("districtCode", address.districtCode());
            // 构造当前测试声明的值或参数组合。
            canonical.put("phoneCipher", HexFormat.of().formatHex(address.phoneCipher()));
            // 构造当前测试声明的值或参数组合。
            canonical.put("phoneHash", HexFormat.of().formatHex(address.phoneHash()));
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("provinceCode", address.provinceCode());
            // 构造当前测试声明的值或参数组合。
            canonical.put("receiverCipher", HexFormat.of().formatHex(address.receiverCipher()));
            // 返回计算用于稳定比较请求内容的 SHA-256 摘要所得结果。
            return sha256(objectMapper.writeValueAsBytes(canonical));
        // 捕获 Exception exception，按该业务入口的失败语义处理。
        } catch (Exception exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Unable to hash order address snapshot", exception);
        }
    }

    // 序列化订单创建事件所需的业务字段。
    private String orderCreatedPayload(long orderId, String orderNo, BigDecimal payAmount) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 返回将业务字段序列化为 JSON 文本供快照或事件保存所得结果。
            return objectMapper.writeValueAsString(Map.of(
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "orderId", Long.toUnsignedString(orderId),
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "orderNo", orderNo,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "status", PENDING_PAYMENT,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "payAmount", payAmount.toPlainString()));
        // 捕获 Exception exception，按该业务入口的失败语义处理。
        } catch (Exception exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Unable to serialize order created event", exception);
        }
    }

    // 按订单仓库规格生成库存预占幂等键，必要时压缩为摘要。
    private static String reserveIdempotencyKey(long orderId, long warehouseId, long skuId) {
        // 准备待处理的输入值：固定文本“OR:”。
        String value = "OR:"
                // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数加固定文本“:”。
                + Long.toUnsignedString(orderId) + ":"
                // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数加固定文本“:”。
                + Long.toUnsignedString(warehouseId) + ":"
                // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数。
                + Long.toUnsignedString(skuId);
        // 当当前文本或字节数组的长度不超过64 这一固定数值时处理此分支。
        if (value.length() <= 64) {
            // 返回待处理的输入值。
            return value;
        }
        // 返回构造当前测试声明的值或参数组合所得结果。
        return "OR:" + HexFormat.of().formatHex(sha256(value.getBytes(StandardCharsets.UTF_8)));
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

    // 将空白备注转为空值，其余备注校验最大长度。
    private static String normalizeRemark(String remark) {
        // 当用户订单备注等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (remark == null || remark.isBlank()) {
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        }
        // 准备去掉首尾空白的输入值：输入文本清除首尾空白后的值。
        String trimmed = remark.trim();
        // 当当前文本或字节数组的长度大于100 这一固定数值时处理此分支。
        if (trimmed.length() > 100) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 按调用顺序传入参数格式或边界校验失败、固定文本“remark must be at most 100 characters.”。
                    ErrorCode.VALIDATION_FAILED, "remark must be at most 100 characters.");
        }
        // 返回去掉首尾空白的输入值。
        return trimmed;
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

    // 计算用于稳定比较请求内容的 SHA-256 摘要。
    private static byte[] sha256(byte[] input) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 对规范化请求字节执行 SHA-256 并返回摘要。
            return MessageDigest.getInstance("SHA-256").digest(input);
        // 捕获 NoSuchAlgorithmException exception，按该业务入口的失败语义处理。
        } catch (NoSuchAlgorithmException exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    // 按本次业务操作所需的数据库权限确认当前操作者。
    private long authorize() {
        // 从当前认证主体读取有效的正数用户 ID；缺少有效身份时由后续分支拒绝请求。
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已确认存在且用户编号有效的认证主体提取用户 ID。
                .userId();
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 当前数据库授权检查未通过时拒绝操作，不能仅依赖令牌中的旧权限声明。
            if (!orderRepository.canCreateOwnOrder(actor)) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw denied();
            }
            // 返回本次通过鉴权的操作者。
            return actor;
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw writeUnavailable();
        }
    }

    // 在本次操作边界重新校验当前身份和对应权限，身份变化或撤权时抛错。
    private void recheck(long actor) {
        // 最终复验身份与入口操作者不一致时拒绝，避免处理中切换账号。
        if (authorize() != actor) {
            // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
            throw denied();
        }
    }

    // 构造固定业务说明的拒绝访问异常，避免继续处理未获授权的操作。
    private ApiException denied() {
        // 返回拒绝访问异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order permission is required.");
    }

    // 将依赖或事务故障表示为依赖不可用错误，保留该接口的固定错误说明。
    private ApiException writeUnavailable() {
        // 返回依赖不可用异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order write is currently unavailable.");
    }

    // 构造本人收货地址未找到错误。
    private ApiException addressNotFound() {
        // 返回资源未找到异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Address was not found.");
    }

    // 构造状态版本或幂等请求不一致的业务冲突错误。
    private ApiException conflict(String message) {
        // 返回业务状态冲突异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
