// 声明AuthCookieManager所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 IssuedAuthSession：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.IssuedAuthSession;
// 引入 AuthTokenProperties：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.AuthTokenProperties;
// 引入 Cookie：读取原始 HTTP 请求或写入响应。
import jakarta.servlet.http.Cookie;
// 引入 HttpServletRequest：读取原始 HTTP 请求或写入响应。
import jakarta.servlet.http.HttpServletRequest;
// 引入 HttpServletResponse：读取原始 HTTP 请求或写入响应。
import jakarta.servlet.http.HttpServletResponse;
// 引入 Clock：处理业务时间、时区及有效期。
import java.time.Clock;
// 引入 Duration：处理业务时间、时区及有效期。
import java.time.Duration;
// 引入 Arrays：使用集合、可选值、编码及文本工具。
import java.util.Arrays;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 HttpHeaders：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.HttpHeaders;
// 引入 ResponseCookie：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseCookie;
// 引入 Component：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Component;

// 注册可注入的基础设施或后台任务组件。
@Component
// 认证 Cookie 管理：刷新令牌设置 HttpOnly，CSRF Cookie 供前端读取；统一处理 Secure、Strict SameSite、路径及过期清理。
public class AuthCookieManager {

    // 约定 COOKIE_PATH：AuthCookieManager使用的固定参数，集中约束 COOKIE_PATH 的取值。
    public static final String COOKIE_PATH = "/api/v1/auth";

    // 声明认证令牌参数绑定配置依赖，由构造器注入后供业务使用。
    private final AuthTokenProperties properties;
    // 声明可注入时钟依赖，由构造器注入后供业务使用。
    private final Clock clock;

    // 通过构造器接收AuthCookieManager所需依赖，并保存供后续业务调用。
    public AuthCookieManager(AuthTokenProperties properties, Clock clock) {
        // 保存认证令牌参数绑定配置依赖或配置，供实例方法复用。
        this.properties = properties;
        // 保存可注入时钟依赖或配置，供实例方法复用。
        this.clock = clock;
    }

    // 写入刷新令牌与 CSRF Cookie。
    public void write(HttpServletResponse response, IssuedAuthSession session) {
        // 取得Duration经 between 处理得到的业务值，保存为Cookie 剩余有效期供后续使用。
        Duration maxAge = Duration.between(clock.instant(), session.refreshTokenExpiresAt());
        // 传入清除旧路径上的 CSRF Cookie，避免浏览器同时携带冲突值的结果，对应上方调用或结果构造中的参数。
        clearLegacyCsrfCookie(response);
        // 追加 Set-Cookie 响应头，使浏览器写入或清除相应认证 Cookie。
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(
                // 传入认证令牌参数绑定配置中的刷新令牌 Cookie 名称、认证会话中的刷新令牌原文、Cookie 剩余有效期、当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
                properties.refreshCookieName(), session.refreshToken(), maxAge, true).toString());
        // 追加 Set-Cookie 响应头，使浏览器写入或清除相应认证 Cookie。
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(
                // 传入认证令牌参数绑定配置中的CSRF Cookie 名称、认证会话中的CSRF 校验值、Cookie 剩余有效期、当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
                properties.csrfCookieName(), session.csrfToken(), maxAge, false).toString());
    }

    // 清除刷新令牌与 CSRF Cookie。
    public void clear(HttpServletResponse response) {
        // 传入清除旧路径上的 CSRF Cookie，避免浏览器同时携带冲突值的结果，对应上方调用或结果构造中的参数。
        clearLegacyCsrfCookie(response);
        // 追加 Set-Cookie 响应头，使浏览器写入或清除相应认证 Cookie。
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(
                // 传入认证令牌参数绑定配置中的刷新令牌 Cookie 名称、约定的文本或状态常量、当前表达式确定的业务值、当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
                properties.refreshCookieName(), "", Duration.ZERO, true).toString());
        // 追加 Set-Cookie 响应头，使浏览器写入或清除相应认证 Cookie。
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(
                // 传入认证令牌参数绑定配置中的CSRF Cookie 名称、约定的文本或状态常量、当前表达式确定的业务值、当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
                properties.csrfCookieName(), "", Duration.ZERO, false).toString());
    }

    // 读取请求中的刷新令牌 Cookie。
    public Optional<String> refreshToken(HttpServletRequest request) {
        // 返回按名称查找请求 Cookie 并返回可选值的结果。
        return cookieValue(request, properties.refreshCookieName());
    }

    // 读取请求中的 CSRF Cookie。
    public Optional<String> csrfToken(HttpServletRequest request) {
        // 返回按名称查找请求 Cookie 并返回可选值的结果。
        return cookieValue(request, properties.csrfCookieName());
    }

    // 清除旧路径上的 CSRF Cookie，避免浏览器同时携带冲突值。
    private void clearLegacyCsrfCookie(HttpServletResponse response) {
        // 追加 Set-Cookie 响应头，使浏览器写入或清除相应认证 Cookie。
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(properties.csrfCookieName(), "")
                // 按配置决定 Cookie 是否仅允许 HTTPS 传输。
                .secure(properties.secureCookies()).sameSite("Strict").path(COOKIE_PATH)
                // 按剩余有效期设置 Cookie 寿命，负值或清除操作使用零。
                .maxAge(Duration.ZERO).build().toString());
    }

    // 构造具有指定安全属性和有效期的 Cookie。
    private ResponseCookie cookie(
            // 接收字段名，供本方法或记录组件使用。
            String name,
            // 接收当前待校验值，供本方法或记录组件使用。
            String value,
            // 接收Cookie 剩余有效期，供本方法或记录组件使用。
            Duration maxAge,
            // 接收是否禁止 JavaScript 读取 Cookie，供本方法或记录组件使用。
            boolean httpOnly) {
        // 返回ResponseCookie经 from 处理得到的业务值。
        return ResponseCookie.from(name, value)
                // 决定此 Cookie 是否禁止 JavaScript 读取；刷新令牌开启，CSRF 值允许前端读取。
                .httpOnly(httpOnly)
                // 按配置决定 Cookie 是否仅允许 HTTPS 传输。
                .secure(properties.secureCookies())
                // 把 Cookie 限制为 Strict SameSite，减少跨站携带。
                .sameSite("Strict")
                // The SPA must read the double-submit token after a full page reload.
                // Only the HttpOnly refresh credential is restricted to the auth path.
                // 限制 Cookie 适用路径：刷新令牌使用认证路径，CSRF 值使用根路径。
                .path(httpOnly ? COOKIE_PATH : "/")
                // 按剩余有效期设置 Cookie 寿命，负值或清除操作使用零。
                .maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge)
                // 完成当前构造器并生成不可变对象。
                .build();
    }

    // 按名称查找请求 Cookie 并返回可选值。
    private Optional<String> cookieValue(HttpServletRequest request, String name) {
        // 取得原始 HTTP 请求中的getCookies，保存为请求中的 Cookie 数组供后续使用。
        Cookie[] cookies = request.getCookies();
        // 若请求中的 Cookie 数组为空，进入此分支处理。
        if (cookies == null) {
            // 将查询命中或缺失转换为显式可选结果返回。
            return Optional.empty();
        }
        // 返回Arrays经 stream 处理得到的业务值。
        return Arrays.stream(cookies)
                // 仅保留满足此业务条件的元素。
                .filter(cookie -> name.equals(cookie.getName()))
                // 把当前元素转换为响应、业务值或视图。
                .map(Cookie::getValue)
                // 仅保留满足此业务条件的元素。
                .filter(value -> value != null && !value.isBlank())
                // 取首个符合条件的记录。
                .findFirst();
    }
}
