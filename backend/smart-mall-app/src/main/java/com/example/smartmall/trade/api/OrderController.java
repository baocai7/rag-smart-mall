// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 引入 UserAddressService，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.auth.application.UserAddressService;
// 引入 ShipmentTimelineService，用于把订单最新发货单的顾客可见物流事件转换为展示时间线。
import com.example.smartmall.fulfillment.application.ShipmentTimelineService;
// 引入 ApiHeaders，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiHeaders;
// 引入 ApiPaths，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal，用于测试登录用户编号角色和声明权限。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，用于提供当前线程登录主体的接口。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 OrderCreateResult，用于封装下单得到的订单及幂等重放标记。
import com.example.smartmall.trade.application.OrderCreateResult;
// 引入 OrderCreateService，用于用请求摘要和数据库唯一约束实现幂等下单，在事务内保存订单并分仓预占库存。
import com.example.smartmall.trade.application.OrderCreateService;
// 引入 OrderActionResult，用于封装订单操作后的状态版本原因时间及重放标记。
import com.example.smartmall.trade.application.OrderActionResult;
// 引入 OrderLifecycleService，用于协调取消确认收货拣货发货和超时取消，维护订单状态日志与预占释放。
import com.example.smartmall.trade.application.OrderLifecycleService;
// 引入 OrderReadService，用于按本人归属分页和读取订单，在返回前复验当前顾客读取权限。
import com.example.smartmall.trade.application.OrderReadService;
// 引入 OrderAddressCiphers，用于封装订单固化的收货地址密文和摘要，以字节副本保护快照不被外部修改。
import com.example.smartmall.trade.domain.OrderAddressCiphers;
// 引入 PlacedOrder，用于汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
import com.example.smartmall.trade.domain.PlacedOrder;
// 使用 Valid 校验接口入参。
import jakarta.validation.Valid;
// 引入 CacheControl，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.CacheControl;
// 引入 HttpStatus，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.HttpStatus;
// 引入 ResponseEntity，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.ResponseEntity;
// 使用 PreAuthorize 限制接口权限或表达请求认证信息。
import org.springframework.security.access.prepost.PreAuthorize;
// 使用 GetMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.GetMapping;
// 使用 PathVariable 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.PathVariable;
// 使用 PostMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.PostMapping;
// 使用 RequestBody 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestBody;
// 使用 RequestHeader 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestHeader;
// 使用 RequestMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestMapping;
// 使用 RequestParam 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestParam;
// 使用 RestController 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RestController;

// 将公开方法作为返回 JSON 的 HTTP 接口。
@RestController
// 声明该控制器的统一请求路径。
@RequestMapping(ApiPaths.BASE + "/orders")
// 提供本人订单创建列表详情取消与收货确认接口，组合地址和物流展示信息。
public class OrderController {

    // 保存订单创建服务依赖或数据，供本类方法复用。
    private final OrderCreateService orderCreateService;
    // 保存订单状态与库存释放服务依赖或数据，供本类方法复用。
    private final OrderLifecycleService orderLifecycleService;
    // 保存顾客订单读取服务依赖或数据，供本类方法复用。
    private final OrderReadService orderReadService;
    // 保存地址快照解密和脱敏服务依赖或数据，供本类方法复用。
    private final UserAddressService userAddressService;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider currentPrincipalProvider;
    // 保存订单物流时间线读取服务依赖或数据，供本类方法复用。
    private final ShipmentTimelineService shipmentTimelineService;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public OrderController(
            // 声明订单创建服务。
            OrderCreateService orderCreateService,
            // 声明订单状态与库存释放服务。
            OrderLifecycleService orderLifecycleService,
            // 声明顾客订单读取服务。
            OrderReadService orderReadService,
            // 声明地址快照解密和脱敏服务。
            UserAddressService userAddressService,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider currentPrincipalProvider,
            // 声明订单物流时间线读取服务。
            ShipmentTimelineService shipmentTimelineService) {
        // 保存构造注入的订单创建服务，供后续业务步骤复用。
        this.orderCreateService = orderCreateService;
        // 保存构造注入的订单状态与库存释放服务，供后续业务步骤复用。
        this.orderLifecycleService = orderLifecycleService;
        // 保存构造注入的顾客订单读取服务，供后续业务步骤复用。
        this.orderReadService = orderReadService;
        // 保存构造注入的地址快照解密和脱敏服务，供后续业务步骤复用。
        this.userAddressService = userAddressService;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.currentPrincipalProvider = currentPrincipalProvider;
        // 保存构造注入的订单物流时间线读取服务，供后续业务步骤复用。
        this.shipmentTimelineService = shipmentTimelineService;
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:create')")
    // 创建本控制器对应的结算预览或订单，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<OrderResponse>> create(
            // 从请求头读取防止重复处理的幂等键。
            @RequestHeader(value = ApiHeaders.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody CreateOrderRequest request) {
        // 准备用户编号：从已认证登录主体提取用户编号所得结果。
        long userId = currentUserId();
        // 准备收货地址编号：解析非零无符号收货地址编号所得结果。
        long addressId = parseAddressId(request.addressId());
        // 准备本次处理结果：创建本控制器对应的结算预览或订单，将应用服务结果封装为标准 HTTP 响应所得结果。
        OrderCreateResult result = orderCreateService.create(
                // 在当前参数位置传入用户编号。
                userId,
                // 在当前参数位置传入防止重复处理的幂等键。
                idempotencyKey,
                // 在当前参数位置传入本次接口请求中的结算预览凭证。
                request.previewToken(),
                // 在当前参数位置传入收货地址编号。
                addressId,
                // 在当前参数位置传入本次接口请求中的用户订单备注。
                request.remark());

        // 准备订单地址密文快照：本次处理结果中的订单中的收货地址密文快照。
        OrderAddressCiphers ciphers = result.order().addressCiphers();
        // 声明解密后的订单收货地址，具体对象由下方构造表达式创建。
        UserAddressService.OwnedAddressPlaintext addressPlaintext =
                // 解密订单保存的地址快照，供有权用户查看。
                userAddressService.revealAddressSnapshot(
                        // 返回收货人密文字节副本以保护快照。
                        ciphers.receiverCipher(),
                        // 返回联系电话密文字节副本以保护快照。
                        ciphers.phoneCipher(),
                        // 返回详细地址密文字节副本以保护快照。
                        ciphers.detailCipher(),
                        // 在当前参数位置传入订单地址密文快照中的省级区划编码。
                        ciphers.provinceCode(),
                        // 在当前参数位置传入订单地址密文快照中的市级区划编码。
                        ciphers.cityCode(),
                        // 在当前参数位置传入订单地址密文快照中的区县区划编码。
                        ciphers.districtCode());

        // 准备接口响应正文：将业务对象映射为接口传输结构所得结果。
        OrderResponse body = OrderResponse.from(result.order(), addressPlaintext, null);
        // 准备HTTP 响应构建器：本次处理结果中的是否重放此前的处理结果。
        ResponseEntity.BodyBuilder builder = result.replayed()
                // 按当前表达式继续组合HTTP 200 成功响应构建器。
                ? ResponseEntity.ok()
                // 按当前表达式继续组合HTTP 201 新建响应构建器。
                : ResponseEntity.status(HttpStatus.CREATED);
        // 当本次处理结果中的是否重放此前的处理结果时处理此分支。
        if (result.replayed()) {
            // 在当前参数位置传入附带禁用缓存策略幂等标记及标准正文的 HTTP 响应。
            builder.header(ApiHeaders.IDEMPOTENT_REPLAYED, "true");
        }
        // 返回附带禁用缓存策略幂等标记及标准正文的 HTTP 响应。
        return builder.cacheControl(CacheControl.noStore()).body(ApiResponse.ok(body));
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    // 分页读取业务列表，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<OrderPageResponse>> list(
            // 从查询字符串读取当前状态。
            @RequestParam(required = false) String status,
            // 从查询字符串读取请求页码。
            @RequestParam(required = false) String page,
            // 从查询字符串读取每页条数。
            @RequestParam(required = false) String size) {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 将业务对象映射为接口传输结构。
                OrderPageResponse.from(orderReadService.listOwned(currentUserId(), status, page, size))));
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping("/{orderId}")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    // 读取指定业务详情，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<OrderResponse>> detail(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String orderId) {
        // 准备订单数据：校验归属与当前权限后读取本人业务记录所得结果。
        PlacedOrder order = orderReadService.getOwned(currentUserId(), parseOrderId(orderId));
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 将业务对象映射为接口传输结构。
                OrderResponse.from(
                        // 在当前参数位置传入订单数据。
                        order,
                        // 读取订单地址密文快照并通过地址服务解密为本人可见的地址。
                        addressSnapshot(order),
                        // 读取订单最新发货单中顾客可见的物流轨迹。
                        shipmentTimelineService.findLatestForOrder(order.id()))));
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/{orderId}/cancel")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:cancel-own')")
    // 取消本人待支付订单并释放库存预占，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<OrderActionResponse>> cancel(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String orderId,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody(required = false) CancelOrderRequest request) {
        // 准备本次处理结果：校验本人取消权限并取消待支付订单和释放预占所得结果。
        OrderActionResult result = orderLifecycleService.cancelOwned(
                // 从已认证登录主体提取用户编号。
                currentUserId(),
                // 解析非零无符号订单编号。
                parseOrderId(orderId),
                // 请求正文未提供时使用默认取消原因，提供正文时传入用户填写的原因。
                request == null ? null : request.reason());
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok()
                // 禁用此类用户业务响应的缓存存储。
                .cacheControl(CacheControl.noStore())
                // 附加幂等重放标记或本次请求需要的 HTTP 头。
                .header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.toString(result.replayed()))
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(OrderActionResponse.from(result)));
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/{orderId}/confirm")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:confirm-own')")
    // 确认本人订单收货，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<OrderActionResponse>> confirm(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String orderId) {
        // 准备本次处理结果：校验本人确认收货权限并将已发货订单置为完成所得结果。
        OrderActionResult result = orderLifecycleService.confirmOwned(
                // 按调用顺序传入从已认证登录主体提取用户编号所得结果、解析非零无符号订单编号所得结果。
                currentUserId(), parseOrderId(orderId));
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok()
                // 禁用此类用户业务响应的缓存存储。
                .cacheControl(CacheControl.noStore())
                // 附加幂等重放标记或本次请求需要的 HTTP 头。
                .header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.toString(result.replayed()))
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(OrderActionResponse.from(result)));
    }

    // 把订单动作结果转为标准响应并附上是否幂等重放的标记。
    private ResponseEntity<ApiResponse<OrderActionResponse>> actionResponse(
            // 声明本次处理结果。
            OrderActionResult result) {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok()
                // 附加幂等重放标记或本次请求需要的 HTTP 头。
                .header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.toString(result.replayed()))
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(OrderActionResponse.from(result)));
    }

    // 读取订单地址密文快照并通过地址服务解密为本人可见的地址。
    private UserAddressService.OwnedAddressPlaintext addressSnapshot(
            // 声明订单数据。
            PlacedOrder order) {
        // 准备订单地址密文快照：订单数据中的订单中的收货地址密文快照。
        OrderAddressCiphers ciphers = order.addressCiphers();
        // 返回解密订单保存的地址快照，供有权用户查看所得结果。
        return userAddressService.revealAddressSnapshot(
                // 返回收货人密文字节副本以保护快照。
                ciphers.receiverCipher(),
                // 返回联系电话密文字节副本以保护快照。
                ciphers.phoneCipher(),
                // 返回详细地址密文字节副本以保护快照。
                ciphers.detailCipher(),
                // 在当前参数位置传入订单地址密文快照中的省级区划编码。
                ciphers.provinceCode(),
                // 在当前参数位置传入订单地址密文快照中的市级区划编码。
                ciphers.cityCode(),
                // 在当前参数位置传入订单地址密文快照中的区县区划编码。
                ciphers.districtCode());
    }

    // 解析非零无符号收货地址编号。
    private long parseAddressId(String value) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备记录编号：把外部编号解析为非零无符号整数所得结果。
            long id = Long.parseUnsignedLong(value);
            // 当记录编号等于0 这一固定数值时处理此分支。
            if (id == 0) {
                // 把零值负值或超界值转入统一的参数格式错误处理。
                throw new NumberFormatException("zero");
            }
            // 返回记录编号。
            return id;
        // 捕获无法解析或越界的编号分页输入，统一转为参数校验失败。
        } catch (NumberFormatException exception) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入参数格式或边界校验失败。
                    ErrorCode.VALIDATION_FAILED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "addressId must be a positive unsigned integer.");
        }
    }

    // 解析非零无符号订单编号。
    private long parseOrderId(String value) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备记录编号：把外部编号解析为非零无符号整数所得结果。
            long id = Long.parseUnsignedLong(value);
            // 当记录编号等于0 这一固定数值时处理此分支。
            if (id == 0) {
                // 把零值负值或超界值转入统一的参数格式错误处理。
                throw new NumberFormatException("zero");
            }
            // 返回记录编号。
            return id;
        // 捕获无法解析或越界的编号分页输入，统一转为参数校验失败。
        } catch (NumberFormatException exception) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入参数格式或边界校验失败。
                    ErrorCode.VALIDATION_FAILED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "orderId must be a positive unsigned integer.");
        }
    }

    // 从已认证登录主体提取用户编号。
    private long currentUserId() {
        // 准备当前登录主体：当前请求的认证主体。
        CurrentPrincipal principal = currentPrincipalProvider.current()
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new IllegalStateException(
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "Authenticated principal is unavailable"));
        // 返回当前登录主体中的用户编号。
        return principal.userId();
    }
}
