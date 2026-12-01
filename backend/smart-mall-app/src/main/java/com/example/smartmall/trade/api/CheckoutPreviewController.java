// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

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
// 引入 CheckoutPreviewService，用于从勾选购物车生成有时效的结算快照，供下单复验金额商品和地址版本。
import com.example.smartmall.trade.application.CheckoutPreviewService;
// 使用 Valid 校验接口入参。
import jakarta.validation.Valid;
// 引入 CacheControl，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.ResponseEntity;
// 使用 PreAuthorize 限制接口权限或表达请求认证信息。
import org.springframework.security.access.prepost.PreAuthorize;
// 使用 PostMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.PostMapping;
// 使用 RequestBody 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestBody;
// 使用 RequestMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestMapping;
// 使用 RestController 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RestController;

// 将公开方法作为返回 JSON 的 HTTP 接口。
@RestController
// 声明该控制器的统一请求路径。
@RequestMapping(ApiPaths.BASE + "/checkout-previews")
// 在进入接口前按表达式检查角色与权限。
@PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:create')")
// 提供结算预览创建接口，解析本人地址并返回预览商品冲突和金额。
public class CheckoutPreviewController {

    // 保存当前被测业务服务依赖或数据，供本类方法复用。
    private final CheckoutPreviewService service;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public CheckoutPreviewController(
            // 声明当前被测业务服务。
            CheckoutPreviewService service,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存构造注入的当前被测业务服务，供后续业务步骤复用。
        this.service = service;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping
    // 创建本控制器对应的结算预览或订单，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<CheckoutPreviewResponse>> create(
            // 触发请求对象中的字段校验。
            @Valid @RequestBody CreateCheckoutPreviewRequest request) {
        // 准备收货地址编号：校验接口传入的非零编号所得结果。
        long addressId = parseId(request.addressId());
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 将业务对象映射为接口传输结构。
                CheckoutPreviewResponse.from(service.create(currentUserId(), addressId))));
    }

    // 校验接口传入的非零编号。
    private long parseId(String value) {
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
