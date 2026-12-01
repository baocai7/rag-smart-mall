// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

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
// 引入 PaymentResult，用于封装模拟支付记录及是否幂等重放的标记。
import com.example.smartmall.trade.application.PaymentResult;
// 引入 PaymentService，用于处理模拟支付尝试的幂等写入与本人支付记录读取，成功时原子推进订单已支付。
import com.example.smartmall.trade.application.PaymentService;
// 使用 Valid 校验接口入参。
import jakarta.validation.Valid;
// 引入 URI，供本文件的接口绑定与业务结果封装使用。
import java.net.URI;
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
// 使用 RestController 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RestController;

// 将公开方法作为返回 JSON 的 HTTP 接口。
@RestController
// 声明该控制器的统一请求路径。
@RequestMapping(ApiPaths.BASE)
// 提供本人订单模拟支付和最近支付记录读取接口，返回幂等标记与标准响应。
public class PaymentController {

    // 保存模拟支付服务依赖或数据，供本类方法复用。
    private final PaymentService paymentService;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public PaymentController(
            // 声明模拟支付服务。
            PaymentService paymentService,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存构造注入的模拟支付服务，供后续业务步骤复用。
        this.paymentService = paymentService;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/payments/mock-pay")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:pay-own')")
    // 提交本人订单模拟支付，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<PaymentResponse>> pay(
            // 从请求头读取防止重复处理的幂等键。
            @RequestHeader(value = ApiHeaders.IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody MockPaymentRequest request) {
        // 准备订单编号：解析非零无符号订单编号所得结果。
        long orderId = parseOrderId(request.orderId());
        // 准备本次处理结果：提交本人订单模拟支付，将应用服务结果封装为标准 HTTP 响应所得结果。
        PaymentResult result = paymentService.pay(
                // 按调用顺序传入从已认证登录主体提取用户编号所得结果、防止重复处理的幂等键、订单编号、以锁定订单当前状态和版本组装操作结果所得结果。
                currentUserId(), idempotencyKey, orderId, request.result());
        // 准备接口响应数据：ResponseEntity。
        ResponseEntity.BodyBuilder response = ResponseEntity
                // 新建结果使用 201，幂等重放使用 200，区分首次处理与重复请求。
                .status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                // 禁用此类用户业务响应的缓存存储。
                .cacheControl(CacheControl.noStore())
                // 附加幂等重放标记或本次请求需要的 HTTP 头。
                .header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.toString(result.replayed()));
        // 当不满足“本次处理结果中的是否重放此前的处理结果”时处理此分支。
        if (!result.replayed()) {
            // 在 Location 响应头中返回本次新建发货单事件或支付资源的地址。
            response.location(URI.create(ApiPaths.BASE + "/orders/"
                    // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数加固定文本“/payment”。
                    + Long.toUnsignedString(orderId) + "/payment"));
        }
        // 返回将业务对象映射为接口传输结构所得结果。
        return response.body(ApiResponse.ok(PaymentResponse.from(result.payment())));
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping("/orders/{orderId}/payment")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    // 读取本人订单最新支付记录，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<PaymentResponse>> latest(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String orderId) {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok()
                // 禁用此类用户业务响应的缓存存储。
                .cacheControl(CacheControl.noStore())
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(PaymentResponse.from(
                        // 校验实时权限后读取本人订单最近的支付记录。
                        paymentService.getLatestOwned(currentUserId(), parseOrderId(orderId)))));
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
                        "Authenticated principal was not available."));
        // 返回当前登录主体中的用户编号。
        return principal.userId();
    }
}
