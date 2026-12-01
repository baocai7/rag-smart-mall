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
// 引入 CartAddResult，用于封装加入购物车后的完整快照及是否创建新条目的标记。
import com.example.smartmall.trade.application.CartAddResult;
// 引入 CartService，用于协调本人购物车读写，复验实时顾客权限与商品库存，返回重新计算的购物车。
import com.example.smartmall.trade.application.CartService;
// 使用 Valid 校验接口入参。
import jakarta.validation.Valid;
// 引入 URI，供本文件的接口绑定与业务结果封装使用。
import java.net.URI;
// 引入 CacheControl，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.ResponseEntity;
// 使用 PreAuthorize 限制接口权限或表达请求认证信息。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 Validated，供本文件的接口绑定与业务结果封装使用。
import org.springframework.validation.annotation.Validated;
// 使用 DeleteMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.DeleteMapping;
// 使用 GetMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.GetMapping;
// 使用 PatchMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.PatchMapping;
// 使用 PathVariable 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.PathVariable;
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
// 按 Validated 声明本字段或方法的框架约束。
@Validated
// 声明该控制器的统一请求路径。
@RequestMapping(ApiPaths.BASE + "/cart")
// 在进入接口前按表达式检查角色与权限。
@PreAuthorize("hasRole('CUSTOMER') and hasAuthority('cart:manage-own')")
// 提供本人购物车读取新增修改删除接口，提取登录用户并转换标准响应。
public class CartController {

    // 保存购物车读写服务依赖或数据，供本类方法复用。
    private final CartService cartService;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public CartController(
            // 声明购物车读写服务。
            CartService cartService,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存构造注入的购物车读写服务，供后续业务步骤复用。
        this.cartService = cartService;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping
    // 读取本人购物车，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<CartResponse>> get() {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 将业务对象映射为接口传输结构。
                CartResponse.from(cartService.get())));
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/items")
    // 加入购物车并按新建或合并结果设置响应，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<CartResponse>> add(
            // 触发请求对象中的字段校验。
            @Valid @RequestBody AddCartItemRequest request) {
        // 计算本次处理结果，使用 BigDecimal 保持金额精度。
        CartAddResult result = cartService.add(
                // 按调用顺序传入从已认证登录主体提取用户编号所得结果、本次接口请求中的规格商品编号、本次接口请求中的本行商品数量。
                currentUserId(), request.skuId(), request.quantity());
        // 准备接口响应数据：将业务对象映射为接口传输结构所得结果。
        ApiResponse<CartResponse> response = ApiResponse.ok(CartResponse.from(result.cart()));
        // 当不满足“本次处理结果中的事务中新创建的业务结果”时处理此分支。
        if (!result.created()) {
            // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
        }
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.created(URI.create(ApiPaths.BASE + "/cart/items/"
                // 按当前表达式继续组合编号的无符号文本，避免前端直接接收大整数。
                + Long.toUnsignedString(request.skuId())))
                // 禁用此类用户业务响应的缓存存储。
                .cacheControl(CacheControl.noStore())
                // 将业务结果包装到标准接口响应正文。
                .body(response);
    }

    // 将下方方法映射为 HTTP PATCH 局部更新接口。
    @PatchMapping("/items/{skuId}")
    // 修改购物车条目数量或勾选，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<CartResponse>> update(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String skuId,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody UpdateCartItemRequest request) {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 将业务对象映射为接口传输结构。
                CartResponse.from(cartService.update(
                        // 按调用顺序传入从已认证登录主体提取用户编号所得结果、解析非零无符号规格商品编号所得结果、本次接口请求中的本行商品数量、本次接口请求中的是否勾选结算。
                        currentUserId(), parseSkuId(skuId), request.quantity(), request.selected()))));
    }

    // 将下方方法映射为 HTTP DELETE 删除接口。
    @DeleteMapping("/items/{skuId}")
    // 按凭证删除已消费的结算预览快照。
    public ResponseEntity<ApiResponse<CartResponse>> delete(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String skuId) {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 将业务对象映射为接口传输结构。
                CartResponse.from(cartService.delete(currentUserId(), parseSkuId(skuId)))));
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

    // 解析非零无符号规格商品编号。
    private long parseSkuId(String value) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备记录编号：把外部编号解析为非零无符号整数所得结果。
            long id = Long.parseUnsignedLong(value.trim());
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
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "skuId must be a positive integer within the supported ID range.");
        }
    }
}
