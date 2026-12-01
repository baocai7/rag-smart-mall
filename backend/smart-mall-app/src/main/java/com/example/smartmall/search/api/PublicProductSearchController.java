// 搜索模块HTTP接口与响应模型所在包。
package com.example.smartmall.search.api;

// 引入PublicProductSearchCriteria，用于保存公开搜索HTTP参数的原始字符串。
import com.example.smartmall.search.application.PublicProductSearchCriteria;
// 引入PublicProductSearchService，用于公开商品搜索入口：验证参数、按客户端限流、选择BM25或混合检索，再从目录补齐当前商品卡片并记录脱敏搜索遥测。
import com.example.smartmall.search.application.PublicProductSearchService;
// 引入ProductSearchUnavailableException，用于商品搜索不可用的固定异常，公开接口据此返回503而非假装零结果。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入ApiPaths，提供当前搜索实现需要的ApiPaths类型契约。
import com.example.smartmall.shared.api.ApiPaths;
// 引入ApiResponse，提供当前搜索实现需要的ApiResponse类型契约。
import com.example.smartmall.shared.api.ApiResponse;
// 引入ApiErrorResponse，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.ApiErrorResponse;
// 引入ErrorCode，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.ErrorCode;
// 引入RateLimitException，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.RateLimitException;
// 引入HttpHeaders，构造HTTP状态、响应封装及缓存策略。
import org.springframework.http.HttpHeaders;
// 引入HttpStatus，构造HTTP状态、响应封装及缓存策略。
import org.springframework.http.HttpStatus;
// 引入ResponseEntity，构造HTTP状态、响应封装及缓存策略。
import org.springframework.http.ResponseEntity;
// 引入ExceptionHandler，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.ExceptionHandler;
// 引入GetMapping，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.GetMapping;
// 引入RequestMapping，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入RequestParam，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.RequestParam;
// 引入RestController，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.RestController;
// 引入HttpServletRequest，提供当前搜索实现需要的HttpServletRequest类型契约。
import jakarta.servlet.http.HttpServletRequest;

// 注册JSON HTTP控制器，返回值由Spring序列化为响应体。
@RestController
// 限定本控制器的HTTP资源路径。
@RequestMapping(ApiPaths.BASE + "/search/products")
// 匿名商品搜索HTTP入口，限制可用查询参数，明确映射搜索不可用和限流响应。
public class PublicProductSearchController {
    // 保存当前HTTP用例应用服务，由当前对象后续步骤读取。
    private final PublicProductSearchService service;

    // 注入PublicProductSearchController所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public PublicProductSearchController(PublicProductSearchService service) { this.service = service; }

    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping
    // 接收公开商品搜索条件与容器remoteAddr，调用应用服务并返回禁止缓存的公开搜索响应。
    public ResponseEntity<ApiResponse<PublicProductSearchResponse>> search(
            // 接收可选HTTP查询参数原始搜索文本，由应用层按固定规则解析。
            @RequestParam(required = false) String q,
            // 接收可选HTTP查询参数类目标识，由应用层按固定规则解析。
            @RequestParam(required = false) String categoryId,
            // 接收可选HTTP查询参数品牌名称筛选，由应用层按固定规则解析。
            @RequestParam(required = false) String brand,
            // 接收可选HTTP查询参数价格下界，由应用层按固定规则解析。
            @RequestParam(required = false) String minPrice,
            // 接收可选HTTP查询参数价格上界，由应用层按固定规则解析。
            @RequestParam(required = false) String maxPrice,
            // 接收可选HTTP查询参数公开搜索只看上架的确认条件，由应用层按固定规则解析。
            @RequestParam(required = false) String onSaleOnly,
            // 接收可选HTTP查询参数仅有库存条件，由应用层按固定规则解析。
            @RequestParam(required = false) String onlyInStock,
            // 接收可选HTTP查询参数服务端排序策略，由应用层按固定规则解析。
            @RequestParam(required = false) String sort,
            // 接收可选HTTP查询参数页码或单路结果页，由应用层按固定规则解析。
            @RequestParam(required = false) String page,
            // 接收可选HTTP查询参数每页条数，由应用层按固定规则解析。
            @RequestParam(required = false) String size,
            // 接收可选HTTP查询参数实际检索模式，由应用层按固定规则解析。
            @RequestParam(required = false) String mode,
            // 接收容器提供的请求对象，使用remoteAddr作为客户端限流地址依据。
            HttpServletRequest request) {
        // 以HTTP 200返回统一成功封装，同时按当前入口禁止缓存结果。
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store")
                // 将应用结果转换成公开响应并放入统一成功结构。
                .body(ApiResponse.ok(PublicProductSearchResponse.from(service.search(
                        // 构造此步骤需要的不可变输入或输出，后续字段沿用已校验的业务值。
                        new PublicProductSearchCriteria(q, categoryId, brand, minPrice, maxPrice, onSaleOnly,
                                onlyInStock, sort, page, size, mode), request.getRemoteAddr()))));
    }

    // 将指定业务异常映射为稳定HTTP错误响应。
    @ExceptionHandler(ProductSearchUnavailableException.class)
    // 将搜索不可用映射为HTTP 503，Retry-After为5秒，响应禁止缓存并提供固定用户提示。
    public ResponseEntity<ApiErrorResponse> unavailable() {
        // 把允许重试前的等待秒数写入Retry-After，便于客户端按限流或故障约定退避。
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header(HttpHeaders.RETRY_AFTER, "5")
                // 设置Cache-Control: no-store，避免搜索状态或管理观察结果被缓存。
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                // 返回固定业务错误码和安全用户提示，不暴露ES、SQL或模型错误详情。
                .body(ApiErrorResponse.of(ErrorCode.DEPENDENCY_UNAVAILABLE,
                        "搜索暂不可用，请稍后重试或通过分类浏览商品。"));
    }

    // 将指定业务异常映射为稳定HTTP错误响应。
    @ExceptionHandler(RateLimitException.class)
    // 把限流异常映射为429响应，并设置Retry-After等待秒数。
    public ResponseEntity<ApiErrorResponse> rateLimited(RateLimitException exception) {
        // 返回本步骤结果：把限流异常映射为429响应，并设置Retry-After等待秒数。
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                // 把允许重试前的等待秒数写入Retry-After，便于客户端按限流或故障约定退避。
                .header(HttpHeaders.RETRY_AFTER, Long.toString(exception.retryAfterSeconds()))
                // 设置Cache-Control: no-store，避免搜索状态或管理观察结果被缓存。
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                // 返回固定业务错误码和安全用户提示，不暴露ES、SQL或模型错误详情。
                .body(ApiErrorResponse.of(ErrorCode.RATE_LIMITED, "搜索请求过于频繁，请稍后重试。"));
    }
}
