// 声明 com.example.smartmall.bootstrap.security 包，归属安全配置与认证适配。
package com.example.smartmall.bootstrap.security;

// 引入 AuthCookieManager，用于项目内模块类型。
import com.example.smartmall.auth.api.AuthCookieManager;
// 引入 ApiErrorWriter，用于项目内模块类型。
import com.example.smartmall.bootstrap.web.ApiErrorWriter;
// 引入 ApiHeaders，用于项目内模块类型。
import com.example.smartmall.shared.api.ApiHeaders;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 FilterChain，用于HTTP 过滤器与响应接口。
import jakarta.servlet.FilterChain;
// 引入 ServletException，用于HTTP 过滤器与响应接口。
import jakarta.servlet.ServletException;
// 引入 HttpServletRequest，用于HTTP 过滤器与响应接口。
import jakarta.servlet.http.HttpServletRequest;
// 引入 HttpServletResponse，用于HTTP 过滤器与响应接口。
import jakarta.servlet.http.HttpServletResponse;
// 引入 IOException，用于输入输出及异常处理。
import java.io.IOException;
// 引入 URI，用于URI 或 HTTP 通信。
import java.net.URI;
// 引入 StandardCharsets，用于字节编码与文件路径处理。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest，用于密码学随机数及密钥处理。
import java.security.MessageDigest;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 HttpHeaders，用于Spring 框架组件与集成接口。
import org.springframework.http.HttpHeaders;
// 引入 Component，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Component;
// 引入 OncePerRequestFilter，用于Spring 框架组件与集成接口。
import org.springframework.web.filter.OncePerRequestFilter;

// 将当前类型注册为 Spring 管理的组件。
@Component
// 对刷新令牌和退出登录的 POST 请求校验可信来源，以及请求头和 Cookie 中一致的 CSRF 令牌。
public class CookieEndpointCsrfFilter extends OncePerRequestFilter {

    // 定义 PROTECTED_PATHS 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final Set<String> PROTECTED_PATHS = Set.of(
            // 列出当前路由规则适用的具体请求路径模式。
            "/api/v1/auth/refresh", "/api/v1/auth/logout");

    // 保存跨域来源配置（CorsProperties）；由构造器或依赖注入提供。
    private final CorsProperties corsProperties;
    // 保存认证Cookie管理器（AuthCookieManager）；由构造器或依赖注入提供。
    private final AuthCookieManager cookieManager;
    // 保存统一错误响应写入器（ApiErrorWriter）；由构造器或依赖注入提供。
    private final ApiErrorWriter errorWriter;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public CookieEndpointCsrfFilter(
            // 接收跨域来源配置参数（CorsProperties），供当前方法处理。
            CorsProperties corsProperties,
            // 接收认证Cookie管理器参数（AuthCookieManager），供当前方法处理。
            AuthCookieManager cookieManager,
            // 接收统一错误响应写入器参数（ApiErrorWriter），供当前方法处理。
            ApiErrorWriter errorWriter) {
        // 保存跨域来源配置，供当前对象后续方法使用。
        this.corsProperties = corsProperties;
        // 保存认证Cookie管理器，供当前对象后续方法使用。
        this.cookieManager = cookieManager;
        // 保存统一错误响应写入器，供当前对象后续方法使用。
        this.errorWriter = errorWriter;
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 决定是否跳过本过滤器；只有指定 Cookie 端点的 POST 请求需要保护。
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // 请求不是 POST 时跳过 CSRF 过滤。
        return !"POST".equals(request.getMethod())
                // 请求路径不是 refresh 或 logout 时，同样跳过此专用过滤器。
                || !PROTECTED_PATHS.contains(request.getRequestURI());
    }

    // 实现或覆盖父类型约定的方法，签名由编译器检查。
    @Override
    // 对受保护请求同时检查可信来源和 CSRF 双提交令牌；失败写入拒绝响应，通过后才继续过滤器链。
    protected void doFilterInternal(
            // 接收HTTP请求参数（HttpServletRequest），供当前方法处理。
            HttpServletRequest request,
            // 接收HTTP响应参数（HttpServletResponse），供当前方法处理。
            HttpServletResponse response,
            // 接收过滤器链参数（FilterChain），供当前方法处理。
            FilterChain filterChain) throws ServletException, IOException {
        // 可信来源和双提交令牌必须同时通过；任一失败都拒绝请求。
        if (!trustedRequestOrigin(request) || !validCsrfToken(request)) {
            // 输出统一的 CSRF 校验失败响应，随后停止过滤器链。
            errorWriter.write(response, ErrorCode.ACCESS_DENIED, "CSRF validation failed.");
            // 当前分支已处理完毕，结束本次方法调用。
            return;
        }
        // 将通过当前检查的请求交给后续过滤器或控制器处理。
        filterChain.doFilter(request, response);
    }

    // 优先读取 Origin，缺失时提取 Referer 的来源，随后与允许来源列表精确匹配。
    private boolean trustedRequestOrigin(HttpServletRequest request) {
        // 从 HTTP 请求头读取请求来源。
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        // Origin 缺失或空白时，尝试从 Referer 提取来源。
        if (origin == null || origin.isBlank()) {
            // 把 `originFromReferer(request.getHeader(HttpHeaders.REFERER))` 保存到请求来源。
            origin = originFromReferer(request.getHeader(HttpHeaders.REFERER));
        }
        // 要求成功解析来源，并与允许来源列表中的值精确匹配。
        return origin != null && corsProperties.allowedOrigins().contains(origin);
    }

    // 要求请求头与 Cookie 中均存在 CSRF 令牌，并对 UTF-8 字节进行常量时间比较。
    private boolean validCsrfToken(HttpServletRequest request) {
        // 从 HTTP 请求头读取请求头令牌。
        String header = request.getHeader(ApiHeaders.CSRF_TOKEN);
        // 计算Cookie令牌（String）：`cookieManager.csrfToken(request).orElse(null)`。
        String cookie = cookieManager.csrfToken(request).orElse(null);
        // 首先要求请求头中携带 CSRF 令牌。
        return header != null
                // 同时要求 Cookie 中也有对应 CSRF 令牌。
                && cookie != null
                // 使用常量时间字节比较，核对两个令牌完全一致。
                && MessageDigest.isEqual(
                        // 把请求头令牌转为 UTF-8 字节，作为比较左值。
                        header.getBytes(StandardCharsets.UTF_8),
                        // 把 Cookie 令牌转为相同编码的字节，作为比较右值。
                        cookie.getBytes(StandardCharsets.UTF_8));
    }

    // 从 Referer 提取协议、主机和端口；格式错误或存在用户信息时返回空值。
    private String originFromReferer(String referer) {
        // 根据 referer == null || referer是空白文本 决定是否执行此分支。
        if (referer == null || referer.isBlank()) {
            // 返回 空值，作为当前方法的处理结果。
            return null;
        }
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算URI对象（URI）：`URI.create(referer)`。
            URI uri = URI.create(referer);
            // 来源必须带协议和主机，且不能嵌入用户名或密码等用户信息。
            if (uri.getScheme() == null || uri.getHost() == null || uri.getUserInfo() != null) {
                // 返回 空值，作为当前方法的处理结果。
                return null;
            }
            // 只有 Referer 显式指定端口时才拼接端口文本。
            String port = uri.getPort() < 0 ? "" : ":" + uri.getPort();
            // 仅返回协议、主机和端口，排除页面路径、查询参数及片段。
            return uri.getScheme() + "://" + uri.getHost() + port;
        // 捕获 IllegalArgumentException exception，进入下方统一转换或资源处理逻辑。
        } catch (IllegalArgumentException exception) {
            // 返回 空值，作为当前方法的处理结果。
            return null;
        }
    }
}
