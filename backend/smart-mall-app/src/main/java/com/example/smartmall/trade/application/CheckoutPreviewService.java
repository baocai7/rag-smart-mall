// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider，用于提供当前线程登录主体的接口。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 CartLine，用于保存购物车行的商品展示数据购买数量实时价格库存与有效性。
import com.example.smartmall.trade.domain.CartLine;
// 引入 CartRepository，用于定义有效购物车和条目写入、实时商品库存查询以及顾客权限校验的数据访问契约。
import com.example.smartmall.trade.domain.CartRepository;
// 引入 CartSnapshot，用于保存购物车商品行及重新汇总后的数量金额和勾选状态。
import com.example.smartmall.trade.domain.CartSnapshot;
// 引入 CheckoutAddressRevision，用于封装结算地址版本与密文，供下单发现预览后发生的地址变化。
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
// 引入 CheckoutPreviewSnapshot，用于保存预览时用户地址版本商品价格数量金额及有效期，作为后续下单的比对依据。
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
// 引入 CheckoutPreviewStore，用于结算预览快照的限时保存查找与失效端口。
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
// 引入 CheckoutPreviewTokenGenerator，用于生成随机结算预览凭证的端口。
import com.example.smartmall.trade.domain.CheckoutPreviewTokenGenerator;
// 引入 CheckoutRepository，用于定义本人收货地址版本与当前下单权限查询的数据访问契约。
import com.example.smartmall.trade.domain.CheckoutRepository;
// 引入 CheckoutPreviewProperties，用于绑定结算预览的有效期配置并拒绝超出支持范围的时长。
import com.example.smartmall.trade.infrastructure.CheckoutPreviewProperties;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Clock 表示或计算业务时间。
import java.time.Clock;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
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
// 从勾选购物车生成有时效的结算快照，供下单复验金额商品和地址版本。
public class CheckoutPreviewService {

    // 准备保留两位小数的零金额：零金额（保留两位小数）。
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    // 保存购物车数据访问接口依赖或数据，供本类方法复用。
    private final CartRepository cartRepository;
    // 保存结算地址和权限访问接口依赖或数据，供本类方法复用。
    private final CheckoutRepository checkoutRepository;
    // 保存结算预览快照存储依赖或数据，供本类方法复用。
    private final CheckoutPreviewStore previewStore;
    // 保存随机结算预览凭证生成器依赖或数据，供本类方法复用。
    private final CheckoutPreviewTokenGenerator tokenGenerator;
    // 保存当前模块配置参数依赖或数据，供本类方法复用。
    private final CheckoutPreviewProperties properties;
    // 保存可注入的时间来源依赖或数据，供本类方法复用。
    private final Clock clock;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public CheckoutPreviewService(
            // 声明购物车数据访问接口。
            CartRepository cartRepository,
            // 声明结算地址和权限访问接口。
            CheckoutRepository checkoutRepository,
            // 声明结算预览快照存储。
            CheckoutPreviewStore previewStore,
            // 声明随机结算预览凭证生成器。
            CheckoutPreviewTokenGenerator tokenGenerator,
            // 声明当前模块配置参数。
            CheckoutPreviewProperties properties,
            // 声明可注入的时间来源。
            Clock clock,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider principals) {
        // 保存构造注入的购物车数据访问接口，供后续业务步骤复用。
        this.cartRepository = cartRepository;
        // 保存构造注入的结算地址和权限访问接口，供后续业务步骤复用。
        this.checkoutRepository = checkoutRepository;
        // 保存构造注入的结算预览快照存储，供后续业务步骤复用。
        this.previewStore = previewStore;
        // 保存构造注入的随机结算预览凭证生成器，供后续业务步骤复用。
        this.tokenGenerator = tokenGenerator;
        // 保存构造注入的当前模块配置参数，供后续业务步骤复用。
        this.properties = properties;
        // 保存构造注入的可注入的时间来源，供后续业务步骤复用。
        this.clock = clock;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.principals = principals;
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取本人地址和勾选商品，复验当前权限后生成结算预览。
    public CheckoutPreviewResult create(long userId, long addressId) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorize();
            // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
            if (actor != userId) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw denied();
            }
            // 准备收货地址数据：结算地址和权限访问接口。
            CheckoutAddressRevision address = checkoutRepository
                    // 查询属于该用户且未删除的地址版本与密文。
                    .findOwnedAddressRevision(actor, addressId)
                    // 不存在可选结果时使用声明的缺省值。
                    .orElse(null);
            // 收货地址数据未找到或未提供时进入错误或缺省处理。
            if (address == null) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Address was not found.");
            }
            // 准备当前用户的有效购物车：读取有效购物车并重新计算商品有效性和金额所得结果。
            CartSnapshot cart = cartRepository.findActiveCart(actor);
            // 准备本次勾选的结算商品：当前业务明细的逐项处理流。
            List<CartLine> selectedItems = cart.items().stream()
                    // 仅保留满足此处业务条件的元素。
                    .filter(CartLine::selected)
                    // 将前面的逐项处理结果收集为列表。
                    .toList();
            // 当当前集合或可选结果为空的判断时处理此分支。
            if (selectedItems.isEmpty()) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(
                        // 按调用顺序传入状态版本或幂等内容冲突、固定文本“No cart items are selected for checkout.”。
                        ErrorCode.STATE_CONFLICT, "No cart items are selected for checkout.");
            }
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(actor);
            // 返回计算结算金额和失效商品，合格时签发并保存限时快照所得结果。
            return completePreview(actor, addressId, address, selectedItems);
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw unavailable();
        }
    }

    // 计算结算金额和失效商品，合格时签发并保存限时快照。
    private CheckoutPreviewResult completePreview(
            // 声明本次通过鉴权的操作者。
            long actor,
            // 声明收货地址编号。
            long addressId,
            // 声明收货地址数据。
            CheckoutAddressRevision address,
            // 声明本次勾选的结算商品。
            List<CartLine> selectedItems) {

        // 准备失效的结算商品及原因：当前业务明细的逐项处理流。
        List<CheckoutPreviewResult.InvalidLine> invalidLines = selectedItems.stream()
                // 仅保留满足此处业务条件的元素。
                .filter(line -> !line.valid())
                // 逐项映射为把失效购物车条目的枚举原因转换成结算冲突编号和提示的映射回调。
                .map(this::toInvalidLine)
                // 将前面的逐项处理结果收集为列表。
                .toList();
        // 准备商品金额合计：当前业务明细的逐项处理流。
        BigDecimal goodsAmount = selectedItems.stream()
                // 仅保留满足此处业务条件的元素。
                .filter(CartLine::valid)
                // 把上游每项数据转换为当前需要的字段或业务对象。
                .map(line -> line.currentPrice().multiply(BigDecimal.valueOf(line.quantity())))
                // 把每项金额累计为本次商品总金额。
                .reduce(ZERO, BigDecimal::add);

        // 当不满足“当前集合或可选结果为空的判断”时处理此分支。
        if (!invalidLines.isEmpty()) {
            // 组装并返回是否可以下单预览凭证有效期金额商品行及失效原因。
            return new CheckoutPreviewResult(
                    // 按调用顺序传入假、空值、空值、收货地址编号、商品金额合计、保留两位小数的零金额、商品金额合计。
                    false, null, null, addressId, goodsAmount, ZERO, goodsAmount,
                    // 按调用顺序传入本次勾选的结算商品、失效的结算商品及原因。
                    selectedItems, invalidLines);
        }

        // 准备预览凭证签发时间：将可空数据库时间戳转换为 UTC 时刻所得结果。
        Instant issuedAt = clock.instant();
        // 准备预览凭证失效时间：预览签发时刻加配置的有效期后得到的失效时刻。
        Instant expiresAt = issuedAt.plus(properties.ttl());
        // 准备结算凭证或测试令牌：以安全随机字节生成 URL 安全的结算预览凭证所得结果。
        String token = tokenGenerator.nextToken();
        // 创建结算预览快照：保存预览时用户地址版本商品价格数量金额及有效期，作为后续下单的比对依据。
        CheckoutPreviewSnapshot snapshot = new CheckoutPreviewSnapshot(
                // 在当前参数位置传入本次通过鉴权的操作者。
                actor,
                // 在当前参数位置传入收货地址编号。
                addressId,
                // 在当前参数位置传入收货地址数据中的最近更新时间。
                address.updatedAt(),
                // 在当前参数位置传入按声明方法逐项转换selectedItems.stream().map(CheckoutPreviewSnapshot.Item数据。
                selectedItems.stream().map(CheckoutPreviewSnapshot.Item::from).toList(),
                // 在当前参数位置传入商品金额合计。
                goodsAmount,
                // 在当前参数位置传入保留两位小数的零金额。
                ZERO,
                // 在当前参数位置传入商品金额合计。
                goodsAmount,
                // 在当前参数位置传入预览凭证签发时间。
                issuedAt,
                // 在当前参数位置传入预览凭证失效时间。
                expiresAt);
        // 将结算预览快照序列化并设置限时存储。
        previewStore.save(token, snapshot, properties.ttl());
        // 组装并返回是否可以下单预览凭证有效期金额商品行及失效原因。
        return new CheckoutPreviewResult(
                // 按调用顺序传入真、结算凭证或测试令牌、预览凭证失效时间、收货地址编号、商品金额合计、保留两位小数的零金额、商品金额合计。
                true, token, expiresAt, addressId, goodsAmount, ZERO, goodsAmount,
                // 按调用顺序传入本次勾选的结算商品、构造当前测试声明的值或参数组合所得结果。
                selectedItems, List.of());
    }

    // 校验预览凭证存在属于当前用户且尚未到期。
    public CheckoutPreviewSnapshot requireValid(long userId, String token) {
        // 当结算凭证或测试令牌等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (token == null || token.isBlank()) {
            // 预览缺失过期或归属不符，要求重新生成预览。
            throw previewExpired();
        }
        // 准备结算预览快照：读取并反序列化结算预览快照所得结果。
        CheckoutPreviewSnapshot snapshot = previewStore.find(token)
                // 仅保留满足此处业务条件的元素。
                .filter(value -> value.userId() == userId)
                // 仅保留满足此处业务条件的元素。
                .filter(value -> value.expiresAt().isAfter(clock.instant()))
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(this::previewExpired);
        // 返回结算预览快照。
        return snapshot;
    }

    // 把失效购物车条目的枚举原因转换成结算冲突编号和提示。
    private CheckoutPreviewResult.InvalidLine toInvalidLine(CartLine line) {
        // 准备对外返回的错误说明：按商品规格与库存状态确定购物车行失效原因所得结果。
        String message = switch (line.validity()) {
            // 对商品已下架或其分类不可售选择对应结果或错误说明。
            case PRODUCT_OFF_SALE -> "Product is no longer on sale.";
            // 对规格未启用或已删除选择对应结果或错误说明。
            case SKU_DISABLED -> "SKU is no longer available.";
            // 对可用库存为零选择对应结果或错误说明。
            case OUT_OF_STOCK -> "SKU is out of stock.";
            // 对购买数量超过可用库存选择对应结果或错误说明。
            case INSUFFICIENT_STOCK -> "Selected quantity exceeds available stock.";
            // 对商品行可正常结算选择对应结果或错误说明。
            case VALID -> throw new IllegalArgumentException("A valid line is not a conflict");
        };
        // 组装并返回不能参与本次下单的规格编号和失效原因。
        return new CheckoutPreviewResult.InvalidLine(
                // 按调用顺序传入当前商品明细中的规格商品编号、按商品规格与库存状态确定购物车行失效原因所得结果、对外返回的错误说明。
                line.skuId(), line.validity().name(), message);
    }

    // 构造预览凭证缺失过期或不属于当前用户的冲突错误。
    private ApiException previewExpired() {
        // 返回对应业务异常对象，交由调用方抛出。
        return new ApiException(
                // 在当前参数位置传入状态版本或幂等内容冲突。
                ErrorCode.STATE_CONFLICT,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Checkout preview is missing, expired, or does not belong to the current user.");
    }

    // 按本次业务操作所需的数据库权限确认当前操作者。
    private long authorize() {
        // 从当前认证主体读取有效的正数用户 ID；缺少有效身份时由后续分支拒绝请求。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已确认存在且用户编号有效的认证主体提取用户 ID。
                .userId();
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 当检查账号当前是否具有顾客下单权限所得结果时处理此分支。
            if (!checkoutRepository.canCreateOwnOrder(actor)) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw denied();
            }
            // 返回本次通过鉴权的操作者。
            return actor;
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw unavailable();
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
    private ApiException unavailable() {
        // 返回依赖不可用异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Checkout preview is currently unavailable.");
    }
}
